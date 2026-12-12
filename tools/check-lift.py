#!/usr/bin/env python3
"""Compare la variation de hauteur inertielle et celle du rendu Lite.

python tools/check-lift.py JOURNAL.jsonl.gz --video 1 --window DEBUT FIN

Temps en secondes. Répéter --window pour plusieurs gestes dans la même prise.
Choisir des bornes au repos, avant le départ et après le freinage du téléphone.
Seul le journal est lu. Aucun accès aux images ou au fichier vidéo.
"""
import argparse
from bisect import bisect_left
from collections import Counter
from pathlib import Path
import runpy
from statistics import median, pstdev, quantiles
import sys


reader = runpy.run_path(str(Path(__file__).with_name("read-session.py")))
finite = reader["finite"]
MAX_GAP = .055  # Même tolérance que VerticalMotion pour les trous de mesure.


def load(args):
    warnings = Counter()
    videos, accel, poses, fixes, breaks = [], [], [], [], []
    start = None
    seq = dropped = 0
    complete = False
    snapshot = 0
    for row in reader["events"](args.path, warnings):
        if row["seq"] != seq+1:
            warnings["ruptures de séquence"] += 1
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
        elif name == "lite.accel":
            t, a = d.get("sensorNs"), d.get("verticalMs2")
            if isinstance(t, int) and finite(a) and abs(a) <= 25:
                if accel and t <= accel[-1][0]:
                    breaks.append(accel[-1][0])
                else:
                    accel.append((t, a))
        elif name == "lite.pose" and isinstance(d.get("captureNs"), int) and finite(d.get("heightM")):
            poses.append((d["captureNs"], d["heightM"]))
        elif name == "lite.analysis" and d.get("accepted") and isinstance(d.get("captureNs"), int):
            fixes.append(d["captureNs"])
        elif name in ("app.pause", "lite.stream", "lite.reset", "lite.height") and isinstance(row.get("tNs"), int):
            breaks.append(row["tNs"])
    if not isinstance(start, int) or not accel:
        raise ValueError("Horloge de session ou accélération verticale Lite absente.")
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
    origin = start + round(offset * 1_000_000)
    print(f"Origine · vidéo {video} à {offset/1000:.3f} s" if video else "Origine · début de session")
    return ([(t-origin)*1e-9 for t, _ in accel], [a for _, a in accel],
            [((t-origin)*1e-9, h) for t, h in poses], sorted((t-origin)*1e-9 for t in fixes),
            [(t-origin)*1e-9 for t in breaks])


def displacement(t, a, breaks, begin, end):
    """Intégration trapézoïdale entre le premier et le dernier échantillon de [début, fin[."""
    i, j = bisect_left(t, begin), bisect_left(t, end)
    if j-i < 5 or t[i]-begin > MAX_GAP or end-t[j-1] > MAX_GAP:
        raise ValueError("Couverture inertielle insuffisante aux bornes.")
    if any(begin <= b < end for b in breaks):
        raise ValueError("Pause, rupture du flux ou changement de hauteur dans la fenêtre.")
    velocity = height = 0.
    for k in range(i+1, j):
        dt = t[k]-t[k-1]
        if dt > MAX_GAP:
            raise ValueError(f"Trou inertiel de {dt*1000:.1f} ms au-delà des 55 ms admises.")
        previous = velocity
        velocity += .5*(a[k-1]+a[k])*dt
        height += .5*(previous+velocity)*dt
    # La vitesse finale imposée nulle retire la moyenne temporelle de
    # l'accélération, gravité et biais constant compris.
    span = t[j-1]-t[i]
    return height-.5*span*velocity, velocity/span


def report(data, begin, end):
    t, a, poses, fixes, breaks = data
    dz, gravity = displacement(t, a, breaks, begin, end)
    nearby = []
    for left in range(-5, 6):
        for right in range(-5, 6):
            try:
                nearby.append(displacement(t, a, breaks, begin+.03*left, end+.03*right)[0])
            except ValueError:
                continue
    h0, h1 = ([h for time, h in poses if b-.09 <= time < b+.09] for b in (begin, end))
    rendered = f"{median(h1)-median(h0):+.3f} m" if h0 and h1 else "indisponible"
    print(f"  Inertie {dz:+.3f} m · rendu {rendered} (médianes à ±90 ms)")
    if len(nearby) == 121:
        q = quantiles(nearby, n=20, method="inclusive")
        print(f"  Sensibilité ±150 ms · p5 {q[0]:+.3f} · médiane {q[9]:+.3f} · p95 {q[18]:+.3f} m")
    else:
        print(f"  Sensibilité indisponible · {len(nearby)}/121 fenêtres valides")
    edge = min(.25, (end-begin)/2)
    first, last = (a[bisect_left(t, x):bisect_left(t, x+edge)] for x in (begin, end-edge))
    spread = f"{pstdev(first):.3f}/{pstdev(last):.3f} m/s²" if min(len(first), len(last)) >= 2 else "indisponibles"
    print(f"  Moyenne retirée {gravity:.3f} m/s² · écarts-types début/fin sur {edge:.3f} s {spread}")
    accepted = fixes[bisect_left(fixes, begin):bisect_left(fixes, end)]
    gap = max((y-x for x, y in zip(accepted, accepted[1:])), default=0.)
    total = max(gap, accepted[0]-begin, end-accepted[-1]) if accepted else end-begin
    between = f"{gap:.3f} s" if len(accepted) >= 2 else "indisponible"
    print(f"  {len(accepted)} solutions visuelles acceptées · intervalle maximal entre solutions {between}"
          f" · avec les bornes {total:.3f} s")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("path", metavar="JOURNAL.jsonl.gz")
    parser.add_argument("--video", type=int, help="numéro de prise, échecs compris, ou 0 pour la session")
    parser.add_argument("--window", nargs=2, type=float, action="append", required=True, metavar=("DEBUT", "FIN"))
    args = parser.parse_args()
    if any(not (finite(b) and finite(e) and b < e) for b, e in args.window):
        parser.error("Indiquer deux temps finis croissants par fenêtre.")
    try:
        data = load(args)
    except OSError:
        parser.error("Impossible de lire ce fichier local.")
    except ValueError as error:
        parser.error(str(error))
    print("Hypothèse · vitesse verticale nulle aux deux bornes et biais constant."
          " Une erreur de borne ou un mouvement prolongé peut fausser le résultat."
          " La sensibilité ne mesure pas la précision physique.")
    failed = False
    for b, e in args.window:
        print(f"Fenêtre · {b:.3f} à {e:.3f} s")
        try:
            report(data, b, e)
        except ValueError as error:
            print("  Estimation refusée ·", error)
            failed = True
    return int(failed)


if __name__ == "__main__":
    for output in (sys.stdout, sys.stderr):
        if not output.isatty():
            output.reconfigure(encoding="utf-8")
    sys.exit(main())
