"""Relecture partielle privée pour check-orbit.py --replay. Python 3 et JDK 17."""
from collections import Counter
import os
from pathlib import Path
import subprocess
import tempfile


def commands(path, reader):
    frames, references = {}, {}
    pending = rotation = image = None
    warnings = Counter()
    seq = 0
    for row in reader["events"](path, warnings):
        if row["seq"] != seq+1 or row["dropped"] or warnings:
            raise ValueError("Relecture impossible sur un journal discontinu.")
        seq = row["seq"]
        name, d = row["event"], row["data"]
        if name in ("lite.reset", "lite.height", "lite.stream", "app.pause"):
            frames.clear()
            references.clear()
            pending = rotation = image = None
            yield "reset", 0, d.get("metres", 1.25)
        elif name == "lite.rotation":
            rotation = d
        elif name == "lite.accel":
            if reader["finite"](d.get("eastMs2")) and reader["finite"](d.get("southMs2")):
                yield "acc", d["sensorNs"], d["eastMs2"], d["southMs2"]
            elif rotation and abs(d["sensorNs"]-rotation["sensorNs"]) <= 55_000_000:
                # Journaux antérieurs à la 0.9.3. Approximation par le dernier axe connu.
                r = rotation["deviceToEnu"]
                x, y, z = d["xyz"]
                yield "acc", d["sensorNs"], x*r[0]+y*r[1]+z*r[2], -(x*r[3]+y*r[4]+z*r[5])
        elif name == "lite.matches":
            references[d["captureNs"]] = d.get("referenceNs")
        elif name == "lite.analysis":
            pending = d
        elif name == "lite.image":
            image = row
        elif name == "lite.pose":
            now = image["tNs"] if image and image["frame"] == row["frame"] else row["tNs"]
            if pending:
                m, pending = pending, None
                t = m["captureNs"]
                k = references.get(t)
                if t in frames:
                    if (m.get("accepted") or m.get("tentative")) and m.get("inliers") and k in frames and m.get("delta"):
                        # La translation du solveur utilise la hauteur nominale de la clé.
                        key = frames[k]
                        scale = key["heightM"]/key["nominalM"]
                        dx, dz = (u*scale for u in m.get("filteredDelta") or m["delta"])
                        h = d["targetHeightM"] if m["accepted"] else key["heightM"]*(m.get("filteredRatio") or m["scale"])
                        kind = "absolute"
                        if m.get("relative"):
                            kind = "pair" if m.get("localKeyNs", -1) == -1 else "local"
                        elif m["accepted"]:
                            dx, dz = d["target"]
                        else:
                            dx, dz = dx+key["camera"][0], dz+key["camera"][1]
                        yield ("fix", t, t+m["latencyNs"], k, dx, dz, h, m["inliers"], kind,
                               m.get("inertialSupport", False), m.get("filteredResidualM") or m["residualM"],
                               *frames[t]["raw"])
                    else:
                        yield "gap", t
                    if m.get("accepted"):
                        frames[t].update(heightM=d["targetHeightM"], camera=d["target"])
            frames[d["captureNs"]] = d
            yield "pose", d["captureNs"], now, *d["raw"]
    if warnings:
        raise ValueError("Le journal contient des lignes illisibles.")


def replay(path, reader):
    root = Path(__file__).resolve().parents[1]
    src = os.pathsep.join(str(root/p) for p in ("app/src/lite/java", "core/src/main/java"))
    test = root/"tools/tests/fr/arpet/app/lite/OrbitReplay.java"
    results = {}
    try:
        # Aucune donnée de la session sur disque. Le temporaire contient les classes Java.
        with tempfile.TemporaryDirectory() as classes:
            subprocess.run(["javac", "--release", "17", "-encoding", "UTF-8", "-d", classes,
                            "-classpath", classes, "-sourcepath", src, str(test)], check=True)
            data = "".join(" ".join(map(str, row))+"\n" for row in commands(path, reader))
            poses = subprocess.run(["java", "-cp", classes, "fr.arpet.app.lite.OrbitReplay"],
                                   input=data, text=True, capture_output=True, check=True)
            for line in poses.stdout.splitlines():
                t, x, z, h = line.split()
                results[int(t)] = (float(x), float(z), float(h))
    except (OSError, subprocess.SubprocessError, KeyError, TypeError, IndexError, ArithmeticError, ValueError):
        raise ValueError("Relecture impossible. Vérifier le JDK 17 et les champs du journal Lite.") from None
    return results
