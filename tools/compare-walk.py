#!/usr/bin/env python3
"""Comparer sur les mêmes tronçons Libre le code livré en RC6 et le moteur courant.

Utiliser des lancements distincts. Aucune image n'est chargée, les positions
sont transmises aux processus locaux par un tuyau. Le dossier temporaire
contient uniquement du code public et les classes JVM. Nécessite Git et JDK 17.
"""
import argparse
import gzip
import io
import json
import os
from pathlib import Path
import re
import runpy
import subprocess
from tempfile import TemporaryDirectory
import zipfile

ROOT = Path(__file__).resolve().parents[1]
BASE = "28f8acd533663cf56e834fda8a8b6c0cffc771ba"
PATHS = ("core/src/main/java", "app/src/lite/java")
TESTS = ROOT/"tools/tests/fr/arpet/app/lite"
SEGMENTS = runpy.run_path(str(ROOT/"tools/replay-walk.py"))["segments"]


def build(root, old):
    output = root/("rc6" if old else "current")
    output.mkdir()
    source = ROOT
    if old:
        # Extraire uniquement les sources Java publiques du commit de livraison.
        source = output/"src"
        archive = subprocess.run(["git", "archive", "--format=zip", BASE, *PATHS],
                                 cwd=ROOT, capture_output=True, check=True).stdout
        with zipfile.ZipFile(io.BytesIO(archive)) as ref:
            for path in ref.namelist():
                if not path.endswith(".java"):
                    continue
                target = source/path
                if not target.resolve().is_relative_to(source.resolve()):
                    raise ValueError("Chemin de source invalide")
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(ref.read(path))
    sources = os.pathsep.join(str(source/p) for p in PATHS)
    files = [TESTS/"TrailReplay.java"]
    if not old:
        files.append(TESTS/"WalkReplay.java")
    subprocess.run(["javac", "-encoding", "UTF-8", "--release", "17", "-sourcepath", sources,
                    "-classpath", output, "-d", output, *files], check=True)
    entry = ["TrailReplay", "--rc6"] if old else ["WalkReplay", "--segments"]
    return ["java", "-cp", output, "fr.arpet.app.lite."+entry[0], entry[1]]


def launch(path, used):
    origins, durations = set(), {}
    payload = bytearray()

    def events(stream):
        for line in stream:
            if b'"session.start"' in line:
                row = json.loads(line)
                origins.add((row.get("utcMs"), row["data"].get("session")))
            elif b'"lite.' in line:
                yield line

    with gzip.open(path) as log:
        for sample in SEGMENTS(events(log)):
            i, _, dt, *_ = sample
            durations[i] = durations.get(i, 0.)+dt
            payload.extend((" ".join(map(str, sample))+"\n").encode("ascii"))
    if len(origins) != 1 or (None, None) in origins or not origins.isdisjoint(used):
        raise ValueError("Lancement déjà présenté, absent ou ambigu")
    used.update(origins)
    return payload if max(durations.values(), default=0.) >= 2 else None


def measure(command, data):
    raw = subprocess.run(command, input=data, capture_output=True, check=True).stdout.decode("ascii")
    total = next(line for line in raw.splitlines() if line.startswith("Total "))
    data = {k: float(v) for k, v in re.findall(r"(\w+)=([0-9.]+)", total)}
    data["segments"] = sum(line.startswith("Segment ") for line in raw.splitlines())
    return data


def aggregate(rows):
    duration = sum(r["time"] for r in rows)
    out = {"time": duration}
    for key in ("replayCentre", "replayFull"):
        out[key] = sum(r[key]*r["time"] for r in rows)/duration
    for key in ("segments", "near", "pausedNear", "overlap", "newOverlap", "far"):
        out[key] = sum(r[key] for r in rows)
    for key in ("speed", "absentLongest"):
        out[key] = max(r[key] for r in rows)
    return out


def show(label, left, right):
    if left["time"] != right["time"] or left["segments"] != right["segments"]:
        raise ValueError("Tronçons différents entre les deux moteurs")
    print(f"{label} · {left['segments']} tronçons · {left['time']:.3f} s")
    for title, r in (("RC6", left), ("Actuel", right)):
        print(f"  {title} · centre {r['replayCentre']:.2f} % · entier {r['replayFull']:.2f} %"
              f" · absence {r['absentLongest']:.3f} s · proximité {r['near']:.3f} s"
              f" · dont pause {r['pausedNear']:.3f} s · chevauchement {r['overlap']:.3f} s"
              f" · dont nouveau {r['newOverlap']:.3f} s · hors rayon {r['far']:.3f} s"
              f" · pointe {r['speed']:.3f} m/s")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("logs", type=Path, nargs="+")
    args = parser.parse_args()
    with TemporaryDirectory() as tmp:
        before, now = (build(Path(tmp), old) for old in (True, False))
        left, right, used = [], [], set()
        for i, path in enumerate(args.logs, 1):
            payload = launch(path, used)
            if not payload:
                print(f"Prise {i} sans tronçon Libre de deux secondes")
                continue
            left.append(measure(before, payload))
            right.append(measure(now, payload))
            show(f"Prise {i}", left[-1], right[-1])
        if not left:
            raise ValueError("Aucune marche Libre exploitable")
        show(f"Ensemble de {len(left)} lancements", aggregate(left), aggregate(right))


if __name__ == "__main__":
    try:
        main()
    except (OSError, EOFError, KeyError, TypeError, IndexError, ValueError, StopIteration,
            subprocess.SubprocessError, zipfile.BadZipFile):
        raise SystemExit("Vérifier JDK 17, le commit de référence et les journaux de lancements distincts.") from None
