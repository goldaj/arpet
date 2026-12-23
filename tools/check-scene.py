#!/usr/bin/env python3
"""Compare les contours Lite journalisés à leur rejeu local sur les poses enregistrées.

python tools/check-scene.py journal.jsonl.gz --video 1
python tools/check-scene.py journal.jsonl.gz --video 1 --window 100 130
python tools/check-scene.py journal.jsonl.gz --video 0 --source autre-depot

Python 3 et JDK 17. Une fenêtre se rapporte à la réception de lite.edges, en
secondes depuis video.start (0 pour la session), fin exclue. Les observations
précédentes alimentent les pistes. Les images, le solveur du sol, l'ordonnancement
et l'application des corrections dans la fusion ne sont pas rejoués.
"""
import argparse
from collections import Counter
import math
import os
from pathlib import Path
import runpy
import subprocess
import tempfile


ROOT = Path(__file__).resolve().parents[1]
reader = runpy.run_path(str(ROOT / "tools/read-session.py"))
vector, finite = reader["vector"], reader["finite"]


def pack(edge, image, pose, analysis, result, reset):
    n = edge["segments"]
    xy, tracks, kinds = edge["xyxyStrength"], edge["trackIdViewsAngleRms"], edge["class"]
    if (not isinstance(n, int) or not 0 <= n <= 36 or not vector(xy, 5*n)
            or len(tracks) != 4*n or not vector(tracks[1::4], n) or not vector(kinds, n)
            or not vector(pose["view"], 16) or not vector(pose["camera"], 2)
            or not vector(result["target"], 2) or not finite(pose["heightM"])
            or not finite(result["targetHeightM"]) or not finite(image["tanX"])
            or not finite(image["tanY"]) or edge["measured"] != analysis["accepted"]):
        raise ValueError
    return (int(reset), int(edge["chainReset"]), int(edge["measured"]),
            int(analysis["tentative"]), int(analysis["bridge"]), edge["captureNs"], edge["latencyNs"],
            edge["width"], edge["height"], image["tanX"], image["tanY"],
            *pose["camera"], pose["heightM"], *result["target"], result["targetHeightM"],
            *pose["view"], n, *xy, *map(int, tracks[1::4]), *map(int, kinds),
            edge["supportMatches"], int(edge["supportUsed"]))


def load(path):
    warnings = Counter()
    samples, videos = [], []
    frames, solved = {}, {}
    image = read = pending = None
    seq = lost = 0
    reset = True
    snapshot = 0
    for row in reader["events"](path, warnings):
        snapshot = 0
        name, data, frame = row["event"], row["data"], row.get("frame")
        if row["seq"] != seq+1:
            warnings["ruptures de séquence"] += 1
            reset = True
        seq, lost = row["seq"], max(lost, row["dropped"])
        if name == "video.start":
            videos.append({"id": data.get("file"), "ms": data.get("startMs", row["elapsedMs"])})
        elif name in ("video.stop", "video.result"):
            for video in reversed(videos):
                if video["id"] == data.get("file"):
                    if name == "video.stop":
                        video["stop"] = data.get("stopMs", row["elapsedMs"])
                    else:
                        video["saved"] = False if data.get("bytes") == 0 else data.get("saved")
                        if reader["snapshot_end"](data, video):
                            snapshot = videos.index(video)+1
                    break
        elif name in ("app.pause", "lite.stream", "lite.reset", "lite.height"):
            frames.clear()
            solved.clear()
            image = read = pending = None
            reset = True
        elif name == "lite.image":
            image = data
        elif name == "lite.read":
            read = (frame, data["captureNs"])
        elif name == "lite.analysis":
            pending = frame, data
        elif name == "lite.pose":
            # La base optique et la prévision sont prises au prélèvement.
            # La cible de fusion arrive sur un autre rendu, après l'analyse.
            t = data["captureNs"]
            if read == (frame, t) and image and image["captureNs"] == t:
                frames[t] = image, data
                read = None
            if pending and pending[0] == frame:
                analysis = pending[1]
                solved[analysis["captureNs"]] = analysis, data
                pending = None
        elif name == "lite.edges":
            t = data.get("captureNs")
            try:
                fields = pack(data, *frames.pop(t), *solved.pop(t), reset)
            except (KeyError, TypeError, IndexError, ValueError, OverflowError):
                warnings["observations incomplètes"] += 1
                reset = True
                continue
            samples.append((row["elapsedMs"], fields))
            reset = False
    if lost:
        warnings["événements perdus"] = lost
    if warnings:
        print("Lecture partielle ·", reader["counts"](warnings))
    return samples, videos, snapshot


def replay(root, samples, begin, end):
    src = os.pathsep.join(str(root/p) for p in ("app/src/lite/java", "core/src/main/java"))
    test = ROOT / "tools/tests/fr/arpet/app/lite/SceneReplay.java"
    room = Path("app/src/lite/java/fr/arpet/app/lite/RoomMap.java")
    extra = []
    if not (root/room).is_file():
        # Au besoin, appliquer la carte de l'outil aux pistes de la 0.9.4.
        extra.extend(str(ROOT/p) for p in (room, room.with_name("ObstacleMemory.java"),
                                           room.with_name("WalkingFlank.java"),
                                           Path("core/src/main/java/fr/arpet/core/Ground.java")))
        print("Carte simulée avec la version de l'outil, absente des sources comparées.")
    rows = (("1 " if t >= begin else "0 ") + " ".join(map(str, fields)) + "\n"
            for t, fields in samples if t < end)
    # Aucune donnée de session écrite dans le répertoire des classes compilées.
    with tempfile.TemporaryDirectory() as classes:
        subprocess.run(["javac", "-J-XX:ActiveProcessorCount=2", "--release", "17", "-encoding", "UTF-8",
                        "-d", classes, "-classpath", classes, "-sourcepath", src, str(test), *extra], check=True)
        run = subprocess.run(["java", "-XX:ActiveProcessorCount=2", "-Dfile.encoding=UTF-8", "-cp", classes,
                              "fr.arpet.app.lite.SceneReplay"], input="".join(rows), encoding="utf-8",
                             capture_output=True, check=True)
    print(run.stdout, end="")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("path", type=Path)
    parser.add_argument("--video", type=int, help="N° de prise, 0 pour toute la session")
    parser.add_argument("--window", type=float, nargs=2, metavar=("DEBUT", "FIN"))
    parser.add_argument("--source", type=Path, default=ROOT, help="Dépôt à compiler, par défaut celui de l'outil")
    args = parser.parse_args()
    try:
        samples, videos, snapshot = load(args.path)
    except (OSError, KeyError, TypeError, ValueError):
        parser.error("Journal Lite illisible.")
    video = args.video if args.video is not None else (snapshot or reader["video_origin"](videos))
    if not 0 <= video <= len(videos):
        parser.error("Vidéo absente du journal.")
    origin = videos[video-1]["ms"] if video else 0
    end = videos[video-1].get("stop", math.inf) if video else math.inf
    begin = origin
    if args.window:
        if not all(map(finite, args.window)) or args.window[1] <= args.window[0]:
            parser.error("Fenêtre temporelle invalide.")
        begin = origin + 1000*args.window[0]
        end = origin + 1000*args.window[1]
    if not any(begin <= t < end for t, _ in samples):
        parser.error("Aucun résultat lite.edges exploitable dans cet intervalle.")
    print(f"Origine · vidéo {video} à {origin/1000:.3f} s" if video else "Origine · début de session")
    try:
        replay(args.source.resolve(), samples, begin, end)
    except (OSError, subprocess.SubprocessError):
        parser.error("Relecture impossible. Vérifier le JDK 17, les sources Lite et le journal 0.9.4 ou ultérieur.")


if __name__ == "__main__":
    main()
