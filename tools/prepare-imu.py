#!/usr/bin/env python3
"""Échantillons de banc pour les données publiques TUM RGB-D de Freiburg 1.

Seules les heures des photos, les rotations du système de référence et les
mesures d'accélération sont lues. L'étalonnage du capteur du banc est obtenu
sur la rotation freiburg1_rpy. Il ne fait jamais partie de l'APK.
"""
import argparse
import io
import struct
import tarfile
from pathlib import Path

import numpy as np


def metadata(archive):
    columns = {"rgb.txt": (0,), "accelerometer.txt": (0, 1, 2, 3),
               "groundtruth.txt": (0, 4, 5, 6, 7)}
    result = {}
    with tarfile.open(archive, "r|gz", bufsize=512 * 1024) as files:
        for entry in files:
            name = Path(entry.name).name
            if name not in columns or name in result or not entry.isreg():
                continue
            if not 0 < entry.size <= 8_000_000:
                raise ValueError(f"Taille de {name}")
            data = files.extractfile(entry).read()
            series = np.loadtxt(io.BytesIO(data), usecols=columns[name], ndmin=2)
            if (not 10 <= len(series) <= 150_000 or not np.isfinite(series).all()
                    or np.any(np.diff(series[:, 0]) <= 0)):
                raise ValueError(f"Enregistrements invalides dans {name}")
            result[name] = series
            if result.keys() == columns.keys():
                break
    if result.keys() != columns.keys():
        raise ValueError("Mesures ou rotations absentes")
    return result["rgb.txt"][:, 0], result["accelerometer.txt"], result["groundtruth.txt"]


def bases(quaternions):
    norm = np.linalg.norm(quaternions, axis=1, keepdims=True)
    if np.min(norm) < .9:
        raise ValueError("Rotation invalide")
    x, y, z, w = (quaternions / norm).T
    rotation = np.array([
        [1-2*(y*y+z*z), 2*(x*y-z*w), 2*(x*z+y*w)],
        [2*(x*y+z*w), 1-2*(x*x+z*z), 2*(y*z-x*w)],
        [2*(x*z-y*w), 2*(y*z+x*w), 1-2*(x*x+y*y)]]).transpose(2, 0, 1)
    return np.array([[1., 0, 0], [0, 0, 1], [0, -1., 0]]) @ rotation @ np.diag([1., -1., -1.])


def readings(rows):
    rgb, accel, rotation = rows
    # Same time origin as tools/prepare-rgbd.py. A gap must remain a gap.
    span = rgb[-1] - rgb[0]
    if not .25 < span <= 180:
        raise ValueError("Durée non prise en charge")
    clock = np.arange(.80, 1 + span + .09, .01)
    accel[:, 0] += 1 - rgb[0]
    rotation[:, 0] += 1 - rgb[0]
    for series, gap in ((accel, .055), (rotation, .036)):
        i = np.searchsorted(series[:, 0], clock)
        valid = (i > 0) & (i < len(series))
        i = i.clip(1, len(series)-1)
        clock = clock[valid & (series[i, 0] - series[i-1, 0] < gap)]
    if len(clock) < 120:
        raise ValueError("Trop peu de mesures communes")
    # q and -q denote the same orientation. Interpolate on the short arc.
    q = rotation[:, 1:]
    flips = np.sum(q[1:] * q[:-1], axis=1) < 0
    q[1:] *= np.cumprod(np.where(flips, -1, 1))[:, None]

    def interpolated(series):
        return np.stack([np.interp(clock, series[:, 0], r) for r in series[:, 1:].T], axis=-1)

    return clock, interpolated(accel), bases(interpolated(rotation))


def calibration(rows):
    # Estimate sensor axes and bias, using a separate rotation sequence.
    # No reference distance, velocity or acceleration derived from positions.
    _, raw, basis = readings(rows)
    t = np.arange(-51, 52)
    kernel = np.exp(-.5 * (t / 17.)**2)
    kernel /= kernel.sum()

    def smooth(data):
        return np.stack([np.convolve(np.pad(r, 51, mode="edge"), kernel, mode="valid")
                         for r in data.T], axis=-1)

    design = np.c_[smooth(raw), np.ones(len(raw))]
    matrix, _, rank, _ = np.linalg.lstsq(design, smooth(9.80665*basis[:, 1, :]), rcond=None)
    if rank != 4 or not np.isfinite(matrix).all():
        raise ValueError("Étalonnage indéterminé")
    return matrix


def emit(rows, matrix, out):
    clock, raw, basis = readings(rows)
    body = np.c_[raw, np.ones(len(raw))] @ matrix
    world = (basis @ body[..., None])[..., 0]
    for stamp, axes in zip(clock, world):
        out.write(struct.pack(">q3d", round(stamp*1e9), *axes))
    return len(clock)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--calibration", type=Path, required=True, help="Archive de rotation freiburg1_rpy")
    parser.add_argument("--directory", type=Path, required=True)
    parser.add_argument("archives", type=Path, nargs="+")
    args = parser.parse_args()
    args.directory.mkdir(parents=True, exist_ok=True)
    matrix = calibration(metadata(args.calibration))
    for src in args.archives:
        name = src.stem.removeprefix("rgbd_dataset_")
        rows = metadata(src)
        with (args.directory / (name + ".imu")).open("xb") as dest:
            count = emit(rows, matrix, dest)
        print(f"{name} · {count} mesures à 100 Hz")


if __name__ == "__main__":
    main()
