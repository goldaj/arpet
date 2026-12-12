#!/usr/bin/env python3
"""Compare la reprojection du sol et le rendu Lite en rotation.

python tools/check-orbit.py JOURNAL.jsonl.gz --video 1 --window DEBUT FIN

Répéter --window pour plusieurs passages. Temps de capture en secondes depuis
l’origine choisie, borne finale exclue. Seul le journal local est lu.
"""
import argparse
from collections import Counter
import math
from pathlib import Path
import runpy
from statistics import mean, median
import sys


reader = runpy.run_path(str(Path(__file__).with_name("read-session.py")))
finite, vector = reader["finite"], reader["vector"]


def load(args):
    warnings = Counter()
    videos, poses, pairs, repeats = [], {}, [], []
    start = previous = None
    seq = dropped = 0
    complete = False
    snapshot = 0
    for row in reader["events"](args.path, warnings):
        if row["seq"] != seq+1:
            warnings["ruptures de séquence"] += 1
            previous = None
        seq, dropped = row["seq"], max(dropped, row["dropped"])
        name, d = row["event"], row["data"]
        snapshot = 0
        if name == "session.start":
            if start is not None:
                raise ValueError("Plusieurs sessions dans un seul journal.")
            start = d.get("startNs")
        elif name == "session.end":
            complete = True
        elif name == "video.start":
            videos.append({"id": d.get("file"), "ms": d.get("startMs", row["elapsedMs"])})
        elif name == "video.stop" and videos and d.get("file") == videos[-1]["id"]:
            videos[-1]["stop"] = d.get("stopMs", row["elapsedMs"])
        elif name == "video.result":
            for v in reversed(videos):
                if v["id"] == d.get("file"):
                    v["saved"] = False if d.get("bytes") == 0 else d.get("saved")
                    if reader["snapshot_end"](d, v):
                        snapshot = videos.index(v)+1
                    break
        elif name in ("app.pause", "lite.stream", "lite.reset", "lite.height"):
            previous = None
            poses.clear()
        elif name == "lite.pose":
            t, h = d.get("captureNs"), d.get("heightM")
            if not (isinstance(t, int) and finite(h) and h > 0 and vector(d.get("camera"), 2)
                    and vector(d.get("view"), 16) and vector(d.get("projection"), 16)
                    and d["projection"][0] > 0 and d["projection"][5] > 0):
                warnings["poses invalides"] += 1
                previous = None
                continue
            camera = (*d["camera"], h)
            if previous and t == previous[0]:
                repeats.append((t, 100*math.dist(camera, previous[1])))
            previous = t, camera
            # Une mesure peut être reçue pendant une réutilisation de la texture.
            poses.setdefault(t, (camera, d["view"], d["projection"]))
        elif name == "lite.matches" and d.get("fusionAccepted"):
            t0, t1 = d.get("referenceNs"), d.get("targetNs")
            if not (isinstance(t0, int) and isinstance(t1, int) and 0 < t1-t0 < 350_000_000):
                continue
            xy, w, h = d.get("accepted"), d.get("width"), d.get("height")
            if not (t0 in poses and t1 in poses and t1 == d.get("captureNs")
                    and finite(w) and w > 0 and finite(h) and h > 0 and isinstance(xy, list)
                    and len(xy) >= 8 and len(xy) % 4 == 0 and all(map(finite, xy))):
                warnings["paires incomplètes"] += 1
                continue
            a, b = poses[t0], poses[t1]
            # Trace de la rotation relative des deux bases GLES.
            trace = sum(a[1][k]*b[1][k] for k in (0, 1, 2, 4, 5, 6, 8, 9, 10))
            if trace < 1+2*math.cos(math.radians(3)):
                pairs.append((t1, a, b, xy, w, h, t0))
    if not isinstance(start, int):
        raise ValueError("Horloge de session absente.")
    if not complete and not snapshot:
        warnings["session.end absent"] += 1
    if dropped:
        warnings["événements perdus"] = dropped
    if warnings:
        print("Lecture partielle ou anomalies ·", reader["counts"](warnings))
    video = args.video if args.video is not None else (snapshot or reader["video_origin"](videos))
    if not 0 <= video <= len(videos):
        raise ValueError("Vidéo absente du journal.")
    offset = videos[video-1]["ms"] if video else 0
    if not finite(offset):
        raise ValueError("Origine temporelle invalide.")
    print(f"Origine · vidéo {video} à {offset/1000:.3f} s" if video else "Origine · début de session")
    return start + round(offset*1_000_000), pairs, repeats


def compare(a, b, xy, w, h):
    """Reprojeter les points récents dans l’image de référence, en pixels d’analyse."""
    def ground(pose, x, y):
        _, v, p = pose
        u, r = (2*(x+.5)/w-1)/p[0], (2*(y+.5)/h-1)/p[5]
        dx, dy, dz = (u*v[k]+r*v[k+1]-v[k+2] for k in (0, 4, 8))
        if dy >= -1e-6:
            raise ValueError
        return -dx/dy, -dz/dy

    points = []
    for k in range(0, len(xy), 4):
        x, y, i, j = xy[k:k+4]
        points.append((ground(a, x, y), ground(b, i, j), x, y))
    # Ajuster ancien rayon = translation + échelle * nouveau rayon, sans rotation libre.
    (x0, z0, h0), v, p = a
    x1, z1, h1 = b[0]
    ax, az = map(mean, zip(*(u for u, _, _, _ in points)))
    bx, bz = map(mean, zip(*(u for _, u, _, _ in points)))
    denom = sum((x-bx)**2+(z-bz)**2 for _, (x, z), _, _ in points)
    if denom < 1e-10:
        raise ValueError
    scale = sum((x-ax)*(i-bx)+(z-az)*(j-bz) for (x, z), (i, j), _, _ in points)/denom
    if scale <= 0:
        raise ValueError
    dx, dz = h0*(ax-scale*bx), h0*(az-scale*bz)

    def error(tx, tz, height):
        total = 0.
        for _, (i, j), x, y in points:
            X, Z = tx+height*i, tz+height*j
            u, r, back = (X*v[k]-h0*v[k+4]+Z*v[k+8] for k in range(3))
            if back >= -1e-6:
                raise ValueError
            total += math.hypot((1-u*p[0]/back)*w/2-.5-x, (1-r*p[5]/back)*h/2-.5-y)
        return total/len(points)

    return (error(x1-x0, z1-z0, h1), error(dx, dz, h1), error(dx, dz, h0*scale),
            100*math.hypot(x1-x0-dx, z1-z0-dz))


def report(data, begin, end, replay=None):
    origin, pairs, repeats = data
    lo, hi = origin+round(begin*1e9), origin+round(end*1e9)
    movement = [dist for t, dist in repeats if lo <= t < hi]
    print(f"Fenêtre · {begin:g} à {end:g} s")
    if movement:
        print(f"  Même texture · caméra déplacée de plus de 1 cm en 3D sur "
              f"{sum(d > 1 for d in movement)}/{len(movement)} répétitions · maximum {max(movement):.2f} cm")
    else:
        print("  Aucune répétition mesurable.")
    values, formats, skipped = [], set(), 0
    modeled = []
    for t, a, b, xy, w, h, t0 in pairs:
        if lo <= t < hi:
            try:
                values.append(compare(a, b, xy, w, h))
                formats.add((w, h))
                if replay is not None and t0 in replay and t in replay:
                    prior, current = (replay[t0], *a[1:]), (replay[t], *b[1:])
                    modeled.append(compare(prior, current, xy, w, h)[0])
            except ValueError:
                skipped += 1
    print(f"  {len(values)} paires utilisables · {skipped} géométries invalides")
    if not values:
        return False
    if len(formats) > 1:
        print("  Formats d’analyse différents, réduire la fenêtre pour comparer les pixels.")
        return False
    w, h = formats.pop()
    print(f"  Analyse {w:g} × {h:g}")
    for name, series in zip(("Rendu (px)", "XZ ajusté (px)", "XZ et hauteur ajustés (px)", "Écart XZ (cm)"),
                            zip(*values)):
        p95 = sorted(series)[math.ceil(.95*len(series))-1]
        print(f"  {name:27} moyenne {mean(series):7.3f} · médiane {median(series):7.3f} · p95 {p95:7.3f}")
    if replay is not None:
        if len(modeled) != len(values):
            print("  Relecture incomplète, comparaison indisponible.")
            return False
        print(f"  Relecture partielle (px)     moyenne {mean(modeled):7.3f} · médiane {median(modeled):7.3f}")
    return True


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("path", metavar="JOURNAL.jsonl.gz")
    parser.add_argument("--replay", action="store_true", help="rejouer la fusion Lite du dépôt avec un JDK 17")
    parser.add_argument("--video", type=int, help="numéro de prise, échecs compris, ou 0 pour la session")
    parser.add_argument("--window", nargs=2, type=float, action="append", required=True, metavar=("DEBUT", "FIN"))
    args = parser.parse_args()
    if any(not (finite(b) and finite(e) and b < e) for b, e in args.window):
        parser.error("Indiquer deux temps finis croissants par fenêtre.")
    try:
        data = load(args)
        replay = None
        if args.replay:
            tool = runpy.run_path(str(Path(__file__).with_name("orbit_replay.py")))
            replay = tool["replay"](args.path, reader)
            print("Simulation conditionnée par les mesures enregistrées. Correspondances et hauteurs déjà calculées, "
                  "sans nouvelle détection, recherche de vues ni relais vertical.")
    except OSError:
        parser.error("Impossible de lire ce fichier local.")
    except ValueError as error:
        parser.error(str(error))
    print("Paires fusionnées · seconde capture dans la fenêtre · moins de 350 ms et rotation supérieure à 3°.")
    print("Première pose par texture · résidu moyen par paire en pixels d’analyse."
          " Ajustements sur les mêmes points retenus, sans mesure indépendante de dérive physique.")
    results = [report(data, b, e, replay) for b, e in args.window]
    return int(not all(results))


if __name__ == "__main__":
    for output in (sys.stdout, sys.stderr):
        if not output.isatty():
            output.reconfigure(encoding="utf-8")
    sys.exit(main())
