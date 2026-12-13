"""Prépare le banc TUM RGB-D de Lite à partir d'une archive locale officielle.

N'extrait aucun chemin du tar. Le flux de sortie contient des pixels publics
et des poses de test. L'envoyer directement au banc ou dans un fichier
temporaire hors du dépôt. Dépendances facultatives : NumPy et Pillow.
https://cvg.cit.tum.de/data/datasets/rgbd-dataset/file_formats
"""
import argparse
import bisect
import io
import math
import re
import struct
import sys
import tarfile
from pathlib import Path

import numpy as np
from PIL import Image

W, H = 128, 192


def read(archive, pixels, chroma):
    rgb, depth, track = {}, {}, []
    # Centred digital crop, bottom-left origin and 2x2 luma average like
    # PlaneSampler. Use the same native centre for the reference range.
    x = np.rint(320 + ((np.arange(W) + .5) / W - .5) * pixels).astype(int) - 1
    y = np.rint(240 - ((np.arange(H) + .5) / H - .5) * 480).astype(int) - 1
    with tarfile.open(archive, mode="r|gz", bufsize=512 * 1024) as files:
        for entry in files:
            if not entry.isreg() or entry.size > 4_000_000:
                continue
            if entry.name.endswith("/groundtruth.txt"):
                for line in files.extractfile(entry):
                    if line.strip() and not line.startswith(b"#"):
                        pos = list(map(float, line.split()))
                        if len(pos) == 8 and all(map(math.isfinite, pos)):
                            track.append(pos)
                continue
            part = re.search(r"/(rgb|depth)/([0-9]+\.[0-9]+)\.png$", entry.name)
            if not part:
                continue
            t = float(part[2])
            with Image.open(io.BytesIO(files.extractfile(entry).read())) as image:
                if image.size != (640, 480):
                    raise ValueError("Format TUM 640 × 480 attendu")
                if part[1] == "rgb":
                    plane = np.asarray(image.convert("L"), dtype=np.uint16)
                    sampled = sum(plane[(y + j)[:, None], (x + i)[None, :]] for j in (0, 1) for i in (0, 1))
                    rgb[t] = ((sampled + 2) // 4).astype("u1").tobytes()
                    if chroma:
                        color = np.asarray(image.convert("YCbCr"))
                        rgb[t] += color[y[2::4, None], x[None, 2::4], 1:].tobytes()
                else:
                    plane = np.asarray(image)
                    depth[t] = plane[y[:, None], x[None, :]].astype(">u2").tobytes()
            if len(rgb) + len(depth) > 7200:
                raise ValueError("Séquence trop longue pour ce banc court")
    return rgb, depth, np.array(sorted(track))


def pose(track, stamp):
    j = track[:, 0].searchsorted(stamp)
    if not 0 < j < len(track):
        return None
    a, b = track[j - 1].copy(), track[j].copy()
    if not 0 < b[0] - a[0] < .036:
        return None
    if a[4:] @ b[4:] < 0:
        b[4:] *= -1
    row = a + (b - a) * ((stamp - a[0]) / (b[0] - a[0]))
    x, y, z, w = row[4:] / np.linalg.norm(row[4:])
    # Quaternion from optical camera to Z-up world. AR Pet is Y-up
    # with a negative-Z optical axis and a bottom-up image.
    rotation = np.array([
        [1 - 2*(y*y+z*z), 2*(x*y-z*w), 2*(x*z+y*w)],
        [2*(x*y+z*w), 1 - 2*(x*x+z*z), 2*(y*z-x*w)],
        [2*(x*z-y*w), 2*(y*z+x*w), 1 - 2*(x*x+y*y)]])
    axes = np.array([[1., 0, 0], [0, 0, 1], [0, -1, 0]])
    point = axes @ row[1:4]
    basis = axes @ rotation @ np.diag([1., -1., -1.])
    return [*point, *basis.T.ravel()]


def emit(src, out, width, spacing, chroma):
    rgb, depth, track = read(src, width, chroma)
    stamps = sorted(depth)
    if not len(track) or not stamps or not rgb:
        raise ValueError("Séquence incomplète")
    keep = []
    first = min(rgb)
    for t in sorted(rgb):
        if keep and t - keep[-1][0] < spacing / 1000:
            continue
        j = bisect.bisect_left(stamps, t)
        d = min(stamps[max(0, j - 1):j+1], key=lambda v: abs(v - t))
        xyz = pose(track, t)
        if abs(t - d) <= .018 and xyz is not None:
            keep.append((t, d, xyz))
    if len(keep) < 10:
        raise ValueError("Moins de dix ensembles synchronisés")
    out.write(struct.pack(">4sii", b"APD2" if chroma else b"APD1", len(keep), width))
    for t, d, state in keep:
        out.write(struct.pack(">q12d", round((1+t-first)*1e9), *state))
        out.write(rgb[t])
        out.write(depth[d])
    print(f"{len(keep)} acquisitions conservées sur {len(rgb)}", file=sys.stderr)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("--width", type=int, default=216, choices=(216, 270, 320))
    parser.add_argument("--spacing-ms", type=int, default=160)
    parser.add_argument("--output", type=Path)
    parser.add_argument("--chroma", action="store_true", help="Ajouter Cb et Cr pour le contrôle Android")
    args = parser.parse_args()
    if not 18 <= args.spacing_ms <= 1000:
        parser.error("Espacement attendu entre 18 et 1 000 ms")
    if args.output:
        with args.output.open("xb") as out:
            emit(args.archive, out, args.width, args.spacing_ms, args.chroma)
    else:
        emit(args.archive, sys.stdout.buffer, args.width, args.spacing_ms, args.chroma)


if __name__ == "__main__":
    main()
