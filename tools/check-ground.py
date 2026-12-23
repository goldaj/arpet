#!/usr/bin/env python3
"""Cohérence du décor reprojeté entre deux images réellement affichées.

python tools/check-ground.py JOURNAL.jsonl.gz --video 1 --window 88 95

Les temps sont ceux de la première présentation de chaque image. Donner
plusieurs --window permet de comparer des gestes dans une seule lecture.
Les mesures réutilisent des points du suivi. Elles ne constituent ni une
vérité terrain ni une mesure indépendante de la trajectoire.
"""
import argparse
from collections import Counter, OrderedDict
from math import ceil, dist, hypot, isfinite
from pathlib import Path
import runpy
from statistics import median
from typing import NamedTuple


reader = runpy.run_path(str(Path(__file__).with_name("read-session.py")))
vector = reader["vector"]
finite = reader["finite"]
NORMAL_HEIGHT = 2176
MAX_POSES = 24576


class View(NamedTuple):
    time: float
    basis: list
    fx: float
    fy: float
    rendered: tuple
    local: tuple | None
    assisted: tuple | None

    @classmethod
    def parse(cls, d, time):
        proj, v = d.get("projection"), d.get("view")
        if not (d.get("aligned") is True and vector(proj, 16) and vector(v, 16)
                and .01 < proj[0] < 100 and .01 < proj[5] < 100):
            return None

        def eye(name, height):
            p, h = d.get(name), d.get(height)
            if vector(p, 2) and finite(h) and .30 <= h <= 3:
                return p[0], h, p[1]

        shown = eye("camera", "heightM")
        if shown is not None:
            local = eye("localCamera", "localHeightM")
            # Before the optional A4 reference the VPS pose was already
            # the display pose. Keep journals with no correction fields.
            assisted = shown if local is not None else None
            if local and ("remoteAppliedM" in d or "remoteAppliedHeightM" in d):
                assisted = None
                delta, lift = d.get("remoteAppliedM"), d.get("remoteAppliedHeightM")
                if vector(delta, 2) and finite(lift) and .30 <= local[1]+lift <= 3:
                    assisted = local[0]+delta[0], local[1]+lift, local[2]+delta[1]
            return cls(time, v[:11], proj[0], proj[5], shown, local, assisted)


class Sample(NamedTuple):
    time: float
    duration: float
    error: float
    scatter: float
    local: float | None
    changed: bool
    assisted: float | None
    paper: bool


def reproject(src, dst, x, y, w, h, mode):
    """Coordonnées OpenGL depuis le bas, avec un demi-pixel aux bords."""
    a, b = src.basis, dst.basis
    u = (2*(x+.5)/w-1)/src.fx
    v = (2*(y+.5)/h-1)/src.fy
    q = a[6]-a[4]*u-a[5]*v
    if q < .30:
        return None
    sx, sy, sz = getattr(src, mode)
    dx, dy, dz = getattr(dst, mode)
    rx = sx-dx+sy*(a[0]*u+a[1]*v-a[2])/q
    rz = sz-dz+sy*(a[8]*u+a[9]*v-a[10])/q
    depth = dy*b[6]-rx*b[2]-rz*b[10]
    if depth < .12:
        return None
    px = (b[0]*rx-b[4]*dy+b[8]*rz)/depth
    py = (b[1]*rx-b[5]*dy+b[9]*rz)/depth
    return (1+px*dst.fx)*w*.5-.5, (1+py*dst.fy)*h*.5-.5


def measure(d, src, dst):
    w, h = d.get("width"), d.get("height")
    pts = d.get("accepted")
    if not (finite(w) and finite(h) and 1 < w <= 8192 and 1 < h <= 8192
            and isinstance(pts, list) and 32 <= len(pts) <= 1024 and len(pts) % 4 == 0):
        return None
    both = src.local is not None and dst.local is not None
    shared = both and src.assisted is not None and dst.assisted is not None
    shown, offline, with_server = [], [], []
    for i in range(0, len(pts), 4):
        x, y, tx, ty = pts[i:i+4]
        if not (all(map(finite, (x, y, tx, ty))) and 0 <= x < w and 0 <= tx < w
                and 0 <= y < h and 0 <= ty < h):
            continue
        p = reproject(src, dst, x, y, w, h, "rendered")
        base = reproject(src, dst, x, y, w, h, "local") if both else p
        assisted = reproject(src, dst, x, y, w, h, "assisted") if shared else p
        if p is None or base is None or assisted is None:
            continue
        # Le petit plan Y est rééchantillonné. Restaurer les proportions
        # de l'image visible et comparer les mêmes points à chaque étape du calcul.
        def difference(pos):
            return ((pos[0]-tx)*dst.fy/dst.fx/w*NORMAL_HEIGHT, (pos[1]-ty)/h*NORMAL_HEIGHT)

        a, b, c = difference(p), difference(base), difference(assisted)
        if all(map(isfinite, a+b+c)):
            with_server.append(c)
            shown.append(a)
            offline.append(b)
    if len(shown) < 8:
        return None

    def centre(values):
        return median(e[0] for e in values), median(e[1] for e in values)

    shift = centre(shown)
    scatter = median(dist(e, shift) for e in shown)
    active = shared and any(dist(v.assisted, v.local) > .0001 for v in (src, dst))
    paper = shared and any(dist(v.rendered, v.assisted) > .0001 for v in (src, dst))
    return Sample(dst.time, (d["targetNs"]-d["referenceNs"])*1e-9, hypot(*shift), scatter,
                  hypot(*centre(offline)) if both else None, active,
                  hypot(*centre(with_server)) if shared else None, paper)


def collect(rows, warnings, video=None):
    poses, clips, samples = OrderedDict(), [], []
    counters = Counter()
    start = end = None
    version = None, None
    last = dropped = snapshot = 0
    for row in rows:
        event, d = row["event"], row["data"]
        if row["seq"] != last+1:
            warnings["ruptures de séquence"] += 1
        last, dropped = row["seq"], max(dropped, row["dropped"])
        end = event
        snapshot = 0
        if event == "session.start":
            if start is not None:
                raise ValueError("Plusieurs sessions dans un seul journal.")
            start = d.get("startNs")
            version = reader["apk_version"](d)
        elif event == "video.start":
            clips.append({"id": d.get("file"), "ms": d.get("startMs", row["elapsedMs"])})
        elif event in ("video.result", "video.stop"):
            for i, clip in reversed(list(enumerate(clips, 1))):
                if clip["id"] != d.get("file"):
                    continue
                if event == "video.stop":
                    clip["stop"] = d.get("stopMs", row["elapsedMs"])
                else:
                    clip["saved"] = False if d.get("bytes") == 0 else d.get("saved")
                    if reader["snapshot_end"](d, clip):
                        snapshot = i
                break
        elif event in ("lite.reset", "lite.height"):
            poses.clear()
        elif event == "lite.pose":
            stamp = d.get("captureNs")
            if type(stamp) is int and stamp > 0 and stamp not in poses:
                time = row["elapsedMs"]*.001
                if type(start) is int and type(row.get("frameNs")) is int:
                    time = (row["frameNs"]-start)*1e-9
                pose = View.parse(d, time)
                if pose is not None:
                    poses[stamp] = pose
                    if len(poses) > MAX_POSES:
                        poses.popitem(last=False)
        elif event == "lite.matches":
            first, last_image = d.get("referenceNs"), d.get("targetNs")
            if d.get("fusionAccepted") is not True:
                counters["paires non retenues"] += 1
            elif (type(first) is not int or type(last_image) is not int or first >= last_image
                  or first not in poses or last_image not in poses):
                counters["poses exactes absentes"] += 1
            else:
                sample = measure(d, poses[first], poses[last_image])
                if sample is None:
                    counters["paires incomplètes"] += 1
                else:
                    samples.append(sample)
                    counters["paires comparables"] += 1
    if dropped:
        warnings["événements perdus"] = dropped
    if start is None:
        warnings["horloge de session absente"] += 1
    if end != "session.end" and not snapshot:
        warnings["session.end absent"] += 1
    if video is None:
        video = snapshot or reader["video_origin"](clips)
    if not 0 <= video <= len(clips):
        raise ValueError("Vidéo absente du journal.")
    origin = clips[video-1]["ms"] if video else 0
    if not finite(origin):
        raise ValueError("Origine temporelle invalide.")
    return version, video, counters, [s._replace(time=s.time-origin*.001) for s in samples]


def report(samples):
    if not samples:
        print("  Aucune paire comparable dans cet intervalle.")
        return

    def summary(title, points, field="error"):
        if not points:
            return
        values = sorted(getattr(s, field) for s in points)
        peak = max(points, key=lambda s: getattr(s, field))
        print(f"  {title} · {len(values)} paire{'s' if len(values) > 1 else ''} · médiane {median(values):.1f} · "
              f"p95 {values[ceil(.95*len(values))-1]:.1f} · max {values[-1]:.1f} à {peak.time:+.3f} s")

    summary("Écart affiché", samples)
    summary("Dispersion des points", samples, "scatter")
    summary("Intervalle < 0,5 s", [s for s in samples if s.duration < .5])
    summary("Intervalle ≥ 0,5 s", [s for s in samples if s.duration >= .5])
    changed = [s for s in samples if s.changed]
    if changed:
        summary("Après le VPS, avant A4", changed, "assisted")
        summary("Même paire en local", changed, "local")
        print(f"  Réduction médiane liée au VPS sur ces paires · "
              f"{median(s.local-s.assisted for s in changed):+.2f} px")
    paper = [s for s in samples if s.paper]
    if paper:
        summary("Affichage avec A4", paper)
        summary("Même paire avant A4", paper, "assisted")
        print(f"  Réduction médiane liée à la feuille sur ces paires · "
              f"{median(s.assisted-s.error for s in paper):+.2f} px")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("path", type=Path)
    parser.add_argument("--video", type=int, help="numéro de prise, 0 pour les temps de la session")
    parser.add_argument("--window", nargs=2, action="append", type=float, metavar=("DÉBUT", "FIN"))
    args = parser.parse_args()
    warnings = Counter()
    try:
        version, video, counters, samples = collect(reader["events"](args.path, warnings), warnings, args.video)
    except (OSError, ValueError) as failure:
        parser.error(str(failure) if isinstance(failure, ValueError) else "Lecture impossible.")
    reader["print_apk"](version, "session.start" if version != (None, None) else None, "")
    if warnings:
        print("Lecture partielle ou anomalies ·", reader["counts"](warnings))
    print("Origine des temps ·", f"video.start {video}" if video else "début de session")
    print("Ensemble du journal ·", reader["counts"](counters))
    print("Écarts en pixels pour une hauteur de 2 176 px. Points du suivi sur le plan de sol estimé.")
    print("Une correspondance erronée ou un détail en hauteur peut aussi expliquer l’écart.")
    if not args.window:
        report(samples)
    for begin, end in args.window or ():
        if not isfinite(begin) or not isfinite(end) or begin >= end:
            parser.error("Fenêtre temporelle invalide.")
        print(f"De {begin:.3f} à {end:.3f} s")
        report([s for s in samples if begin <= s.time <= end])


if __name__ == "__main__":
    main()
