#!/usr/bin/env python3
"""Compare la réussite du suivi au flou estimé pendant l’exposition.

python -B tools/check-motion.py JOURNAL.jsonl.gz --video 1 --window 88 95

Les versions anciennes ne consignent pas cette estimation. Les rotations
et expositions exactes du journal permettent une reconstruction hors ligne.
Elle peut utiliser une mesure qui n’était pas arrivée au moment du rendu.
La rotation ne renseigne ni sur la netteté réelle ni sur une translation.
"""
import argparse
from bisect import bisect_left
from collections import Counter
import math
from pathlib import Path
import runpy
from statistics import median
from typing import NamedTuple

reader = runpy.run_path(str(Path(__file__).with_name("read-session.py")))
finite, vector = reader["finite"], reader["vector"]
MS = 1_000_000


class Row(NamedTuple):
    time: float
    smear: float | None
    measured: bool
    solved: bool | None
    exposure: float | None
    iso: float | None
    active: bool
    support: float | None
    cut: bool
    rise: float | None


def overlap(previous, current):
    """Fraction des rayons vers le sol qui restent cadrés par rotation seule."""
    if previous is None or current is None:
        return None
    a, fx, fy = previous
    b, bx, by = current
    n = visible = 0
    for i in range(-3, 4):
        for j in range(-3, 4):
            u, v = i*.28/fx, j*.28/fy
            x, y, z = (a[k]*u+a[k+1]*v-a[k+2] for k in (0, 4, 8))
            if y > -.36:
                continue
            n += 1
            right, up, back = (b[k]*x+b[4+k]*y+b[8+k]*z for k in range(3))
            if abs(right*bx) < -back and abs(up*by) < -back:
                visible += 1
    return visible/n if n else 0


def calculate(camera, rotation, stamps, middle, ty):
    """Approximation indépendante en interpolant l’axe optique unitaire."""
    if camera is None or not finite(ty) or not .01 < ty < 10:
        return None
    exposure = camera[0]
    if not finite(exposure) or not MS <= exposure <= 150*MS:
        return None

    def axis(t):
        k = bisect_left(stamps, t)
        if k < len(stamps) and stamps[k] == t:
            return rotation[t]
        if k == 0 or k == len(stamps):
            return None
        a, b = stamps[k-1], stamps[k]
        if max(t-a, b-t) > 80*MS:
            return None
        f = (t-a)/(b-a)
        r = [x*(1-f)+y*f for x, y in zip(rotation[a], rotation[b])]
        n = math.hypot(*r)
        return [v/n for v in r] if n > .8 else None

    before, after = axis(middle-16*MS), axis(middle+16*MS)
    if before and after:
        return math.dist(before, after)*1088*exposure/(32*MS*ty)


def collect(rows, warnings, video=None):
    camera, rotation, images, decisions = {}, {}, {}, {}
    views, bridges = {}, {}
    clips = []
    common = False
    last = dropped = snapshot = 0
    end = version = None
    for row in rows:
        event, d = row["event"], row["data"]
        if row["seq"] != last+1:
            warnings["ruptures de séquence"] += 1
        last, dropped, end, snapshot = row["seq"], max(dropped, row["dropped"]), event, 0
        stamp, middle = d.get("stampNs"), d.get("captureNs")
        if event == "session.start":
            if version is not None:
                raise ValueError("Plusieurs sessions dans un seul journal.")
            version = reader["apk_version"](d)
        elif event == "video.start":
            clips.append({"id": d.get("file"), "ms": d.get("startMs", row["elapsedMs"])})
        elif event in ("video.stop", "video.result"):
            for i, clip in reversed(list(enumerate(clips, 1))):
                if clip["id"] != d.get("file"):
                    continue
                if event == "video.stop":
                    clip["stop"] = d.get("stopMs", row["elapsedMs"])
                    break
                clip["saved"] = False if d.get("bytes") == 0 else d.get("saved")
                if reader["snapshot_end"](d, clip):
                    snapshot = i
                break
        elif event == "lite.optics":
            common = d.get("realtime") is True
        elif event == "lite.capture" and type(stamp) is int and stamp > 0:
            camera[stamp] = d.get("exposureNs"), d.get("iso")
        elif event == "lite.rotation" and type(d.get("sensorNs")) is int:
            m = d.get("deviceToEnu")
            if vector(m, 9) and .95 < math.hypot(*m[2::3]) < 1.05:
                rotation[d["sensorNs"]] = m[2::3]
        elif type(middle) is int and middle > 0:
            if event == "lite.image" and d.get("distinct") and d.get("recent") and type(stamp) is int:
                images.setdefault(middle, (row["elapsedMs"], stamp, d.get("tanY"),
                                  d.get("smearPx2176"), common, d.get("scan") is True))
            elif event == "lite.pose" and middle not in views:
                m, proj = d.get("view"), d.get("projection")
                if vector(m, 16) and vector(proj, 16) and min(proj[0], proj[5]) > .01:
                    views[middle] = m[:11], proj[0], proj[5]
            elif event == "lite.analysis":
                decisions[middle] = d.get("accepted") is True
                if d.get("bridge") or d.get("inertialSupport") or d.get("bridgeTurn"):
                    bridges[middle] = (d.get("bridgeSinceNs"), d.get("bridgeOverlap"),
                                       d.get("bridgeTurn") is True, d.get("bridgeDisplacementM"))
    if dropped:
        warnings["événements perdus"] = dropped
    if video is None:
        video = snapshot or reader["video_origin"](clips)
    if not 0 <= video <= len(clips):
        raise ValueError("Vidéo absente du journal.")
    origin = clips[video-1]["ms"] if video else 0
    if not finite(origin):
        raise ValueError("Origine temporelle invalide.")
    if end != "session.end" and not snapshot:
        warnings["session.end absent"] += 1
    if version is None:
        warnings["session.start absent"] += 1
    stamps = sorted(rotation)
    out = []
    for t, (elapsed, key, ty, logged, realtime, active) in images.items():
        result = camera.get(key)
        exp, iso = result or (None, None)
        native = finite(logged) and logged >= 0
        value = logged if native else calculate(result, rotation, stamps, t, ty) if realtime else None
        source, support, cut, rise = bridges.get(t, (None, None, False, None))
        if not finite(support):
            support = overlap(views.get(source), views.get(t)) if type(source) is int else None
        out.append(Row((elapsed-origin)*.001, value, native, decisions.get(t),
                       exp/MS if finite(exp) else None, iso if finite(iso) else None, active, support, cut,
                       rise if finite(rise) else None))
    missing = len(decisions.keys()-images.keys())
    if missing:
        warnings["analyses sans image"] += missing
    return version or (None, None), video, out


def report(rows):
    estimates = [x for x in rows if x.smear is not None]
    native = sum(x.measured for x in estimates)
    print(f"{len(rows)} aperçus distincts récents · {native} mesures en direct · "
          f"{len(estimates)-native} estimations reconstituées · {sum(x.active for x in rows)} corrigés")
    for title, field in (("Exposition (ms)", "exposure"), ("ISO", "iso"), ("Flou estimé (px à 2176)", "smear")):
        values = sorted(getattr(x, field) for x in rows if getattr(x, field) is not None)
        if values:
            print(f"  {title} · n {len(values)} · médiane {median(values):.1f} · "
                  f"p95 {values[math.ceil(.95*len(values))-1]:.1f}")
    bridges = [x for x in rows if x.support is not None]
    if bridges:
        low = [x for x in bridges if x.support < .25]
        print(f"  Relais ou appuis inertiels · {len(bridges)} évaluables · {len(low)} sous 25 % de champ commun "
              f"· {sum(x.cut for x in bridges)} arrêts effectifs")
        for group, title in ((bridges, "tous"), ([x for x in bridges if x.support >= .25], "champ suffisant")):
            peak = max((abs(x.rise) for x in group if x.rise is not None), default=None)
            if peak is not None:
                print(f"  Excursion prédite maximale ({title}) · {peak*100:.1f} cm")
    start = 0
    for limit in (6, 12, 20, 30, 45, 60, math.inf):
        solved = [x.solved for x in estimates if x.solved is not None and start <= x.smear < limit]
        if solved:
            print(f"  [{start}, {limit}[ px · {sum(solved)}/{len(solved)} analyses acceptées "
                  f"({sum(solved)/len(solved):.1%})")
        start = limit


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("path", type=Path)
    parser.add_argument("--video", type=int)
    parser.add_argument("--window", nargs=2, action="append", type=float, metavar=("DÉBUT", "FIN"))
    args = parser.parse_args()
    warnings = Counter()
    try:
        version, video, rows = collect(reader["events"](args.path, warnings), warnings, args.video)
    except (OSError, ValueError) as failure:
        parser.error(str(failure) if isinstance(failure, ValueError) else "Lecture impossible.")
    reader["print_apk"](version, "session.start" if version != (None, None) else None, "")
    if warnings:
        print("Lecture partielle ou anomalies ·", reader["counts"](warnings))
    print("Origine des temps ·", f"video.start {video}" if video else "début de session")
    print("Estimation au centre par rotation. Les translations, le bruit et la mise au point peuvent aussi intervenir.")
    if not args.window:
        report(rows)
    for begin, end in args.window or ():
        if not math.isfinite(begin) or not math.isfinite(end) or begin >= end:
            parser.error("Fenêtre temporelle invalide.")
        print(f"De {begin:.3f} à {end:.3f} s")
        report([s for s in rows if begin <= s.time <= end])


if __name__ == "__main__":
    main()
