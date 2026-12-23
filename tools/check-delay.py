#!/usr/bin/env python3
"""Mesure le mouvement local pendant un délai hypothétique. Aucun appel réseau.

Un paquet reçu à t+L concerne la pose à t. Le déplacement mesuré ici serait
perdu en écrasant directement la pose actuelle par celle de t, même si les
deux estimations du passé concordaient. Ce n'est pas une vérité terrain.
"""
import argparse
from bisect import bisect_left
from collections import Counter
import math
from pathlib import Path
import runpy
from statistics import median

reader = runpy.run_path(str(Path(__file__).with_name("read-session.py")))
MS = 1_000_000


def load(path, number):
    poses, clips = [], []
    warnings = Counter()
    segment, seq = 0, 0
    start = None
    snapshot = 0
    for row in reader["events"](path, warnings):
        name, d = row["event"], row["data"]
        snapshot = 0
        if row["seq"] != seq+1:
            segment += 1
            warnings["rupture de séquence"] += 1
        seq = row["seq"]
        if name == "session.start":
            if start is not None:
                raise ValueError("Plusieurs sessions.")
            start = d.get("startNs")
        if name == "video.start":
            clips.append({"id": d.get("file"), "start": d.get("startMs", row["elapsedMs"])})
        elif name == "video.stop" and clips and d.get("file") == clips[-1]["id"]:
            clips[-1]["stop"] = d.get("stopMs", row["elapsedMs"])
        elif name == "video.result" and clips and reader["snapshot_end"](d, clips[-1]):
            snapshot = len(clips)
        if name in ("app.pause", "lite.stream", "lite.reset", "lite.height",
                    "lite.vision", "lite.movement", "lite.anchor"):
            segment += 1
        if name != "lite.pose" or not d.get("aligned"):
            continue
        t, camera, view, h = d.get("captureNs"), d.get("camera"), d.get("view"), d.get("heightM")
        if not (isinstance(t, int) and reader["vector"](camera, 2)
                and reader["vector"](view, 16) and reader["finite"](h)):
            continue
        if poses and poses[-1][0] >= t:
            continue
        if poses and t-poses[-1][0] > 150*MS:
            segment += 1
        # The third row of the column-major view matrix is the negative optical axis.
        poses.append((t, segment, (camera[0], h, camera[1]), (view[2], view[6], view[10])))
    if warnings:
        print("Lecture partielle ·", reader["counts"](warnings))
    if number is None:
        number = snapshot or 1
    if number:
        if not start or not 1 <= number <= len(clips) or "stop" not in clips[number-1]:
            raise ValueError("Prise absente ou sans fin connue.")
        clip = clips[number-1]
        begin, end = start+clip["start"]*MS, start+clip["stop"]*MS
        poses = [p for p in poses if begin <= p[0] <= end]
    return poses


def measure(poses, delay_ms):
    times = [p[0] for p in poses]
    travel, angle = [], []
    for t, group, xyz, axis in poses:
        arrival = t+delay_ms*MS
        j = bisect_left(times, arrival)
        if j == len(times):
            break
        later, next_group, now, new_axis = poses[j]
        if group != next_group or later-arrival > 55*MS:
            continue
        travel.append(100*math.dist(xyz, now))
        cosine = sum(a*b for a, b in zip(axis, new_axis))
        angle.append(math.degrees(math.acos(max(-1., min(1., cosine)))))
    return travel, angle


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("path", type=Path)
    parser.add_argument("--video", type=int, help="0 pour la session entière")
    parser.add_argument("--delay", type=int, nargs="+", default=[100, 300, 600], help="délais en ms")
    args = parser.parse_args()
    if any(d <= 0 for d in args.delay):
        parser.error("Délai strictement positif requis.")
    try:
        poses = load(args.path, args.video)
    except (ValueError, OSError) as exc:
        parser.error(str(exc))
    if not poses:
        parser.error("Aucune vue alignée.")
    print("Déplacement des poses estimées · premier échantillon à partir du délai, tolérance +55 ms")
    print("Délai (ms) · paires · déplacement médian / p95 (cm) · rotation de visée médiane / p95 (°)")
    for delay in args.delay:
        travel, angle = measure(poses, delay)
        if travel:
            k = math.ceil(.95*len(travel))-1
            print(f"{delay:5} · {len(travel):6} · {median(travel):6.1f} / {sorted(travel)[k]:6.1f}"
                  f" · {median(angle):6.1f} / {sorted(angle)[k]:6.1f}")
        else:
            print(delay, "· aucune paire continue")


if __name__ == "__main__":
    main()
