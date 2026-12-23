"""Rejouer les parcours de la RC5 et comparer les métriques par trajet.

Les trois groupes partagent les mêmes déclinaisons de RoomReplay. Le CSV
ne contient que les mesures de scènes calculées, aucun journal utilisateur.
"""
import argparse
import csv
import math
import os
from pathlib import Path
import re
import statistics
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
GROUPS = {
    "mobilier": "0 1 4 6 24 26 100 101 103 104 106 107 120 400 402 405 406 426 503 526 601 606 706 321 322 324 326 427 502 506 523 602 607 621 721 724 727 --free 0 101 402 406 503 26",
    "variante": "801 804 824 826 --alt 800 806 110 111 116 127 183 412 415 416 483 486 514 536 611 726",
    "flou": "0 6 24 61 82 104 126 186 320 324 405 520 601 727 806 --alt 10 101 427 503 526 721 826 --free 0 101 416",
}
HEADER = ("groupe", "trajet", "bruit", "mode", "camera_cm", "p95_px", "hauteur_cm",
          "taille_pct", "visible_px", "fin_px", "pic_px")


def cases(name):
    alt, mode = "A", "fixe"
    for arg in GROUPS[name].split():
        if arg == "--alt":
            alt = "B"
        elif arg == "--free":
            mode = "libre"
        else:
            yield name, arg, alt, mode


def checked(values):
    data = tuple(float(v) for v in values)
    if len(data) != len(HEADER)-4 or not all(math.isfinite(v) and v >= 0 for v in data):
        raise ValueError(f"Mesure invalide {data!r}")
    return data


def metric(line, label, unit):
    match = re.search(rf"(?:^| ){label} (\d+(?:\.\d+)?){unit}(?: |$)", line)
    if not match:
        raise ValueError(f"Mesure absente ou invalide pour {label}")
    return match[1]


def parse(name, text):
    expected = list(cases(name))
    rows = {}
    room = None
    for line in text.splitlines():
        if line.startswith("Room "):
            if room or "rapid=true grid=true" not in line:
                raise ValueError("Mesure de caméra absente ou inattendue")
            room = line
        elif line.startswith("Furniture "):
            if not room or len(rows) == len(expected):
                raise ValueError("Trajet non apparié")
            key = expected[len(rows)]
            _, code, alt, mode = key
            if (not room.startswith(f"Room {int(code)//100}/{int(code)//10%10} ")
                    or not line.startswith(f"Furniture {code} shake=true guard=true fixed={str(mode == 'fixe').lower()} ")
                    or not line.endswith(f" alt={str(alt == 'B').lower()}")):
                raise ValueError(f"Configuration inattendue pour {key}")
            rows[key] = checked((metric(room, "RMS", "cm"), metric(room, "foot P95", "px"),
                                 metric(room, "height", "cm"), metric(room, "size", "%"),
                                 metric(line, "visibleP95", "px"), metric(line, "end", "px"),
                                 metric(room, "peakFoot", "px")))
            room = None
    if room or len(rows) != len(expected):
        raise ValueError(f"Série incomplète {name}, {len(rows)}/{len(expected)}")
    return rows


def replay(name, bash):
    env = os.environ.copy()
    options = env.get("JAVA_TOOL_OPTIONS", "")
    if any("arpet." in env.get(k, "") for k in ("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS")):
        raise ValueError("Retirer les propriétés arpet.* des options Java avant la comparaison")
    if name == "flou":
        env["JAVA_TOOL_OPTIONS"] = (options + " -Darpet.handheld=true").strip()
    cmd = [bash, "tools/check-core.sh", "--furniture", *GROUPS[name].split()]
    print(f"Calcul de la série {name}…", file=sys.stderr, flush=True)
    result = subprocess.run(cmd, check=True, stdout=subprocess.PIPE, cwd=ROOT, env=env)
    return parse(name, result.stdout.decode("utf-8", errors="replace"))


def write_csv(stream, rows):
    table = csv.writer(stream, lineterminator="\n")
    table.writerow(HEADER)
    for key, values in rows.items():
        table.writerow((*key, *values))


def read_csv(path):
    rows = {}
    with path.open(encoding="utf-8-sig", newline="") as stream:
        table = csv.reader(stream)
        if tuple(next(table, ())) != HEADER:
            raise ValueError(f"En-tête inattendu dans {path}")
        for row in table:
            key = tuple(row[:4])
            if not key or key[0] not in GROUPS or key not in cases(key[0]) or key in rows:
                raise ValueError(f"Trajet inattendu ou dupliqué dans {path} {key}")
            rows[key] = checked(row[4:])
    return rows


def category(key):
    name, code, _, mode = key
    if name == "variante":
        name = "lent" if int(code) >= 800 else "autre bruit"
    return f"{name} {mode}"


def compare(before, after):
    labels = []
    for key in after:
        if key not in before:
            raise ValueError(f"Trajet de référence absent {key}")
        title = category(key)
        if title not in labels:
            labels.append(title)
    for title in labels:
        keys = [key for key in after if category(key) == title]
        print(f"{title} · {len(keys)} trajectoires")
        for i, label in enumerate(HEADER[4:]):
            a = [before[k][i] for k in keys]
            b = [after[k][i] for k in keys]
            better = sum(u > v for u, v in zip(a, b))
            worse = sum(u < v for u, v in zip(a, b))
            print(f"  {label} · médiane {statistics.median(a):g} → {statistics.median(b):g}"
                  f" · maximum {max(a):g} → {max(b):g} · mieux {better} · moins bien {worse}")
        for key in keys:
            p, q = before[key][1], after[key][1]
            if q > p:
                print(f"  p95 en hausse · trajet {key[1]} bruit {key[2]} · {p:g} → {q:g} px")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--group", choices=GROUPS, help="Calculer un seul groupe")
    parser.add_argument("--bash", default="bash", help="Chemin de Bash, par exemple Git Bash sous Windows")
    parser.add_argument("--read", type=Path, help="Relire une série CSV déjà calculée")
    parser.add_argument("--save", type=Path, help="Enregistrer les mesures dans un nouveau CSV")
    parser.add_argument("--base", type=Path, default=ROOT/"docs"/"audit"/"mesures-rc5.csv")
    args = parser.parse_args()
    base = read_csv(args.base)
    stored = read_csv(args.read) if args.read else None
    rows = {}
    for name in ([args.group] if args.group else GROUPS):
        if stored is None:
            rows.update(replay(name, args.bash))
        else:
            for key in cases(name):
                if key not in stored:
                    raise ValueError(f"Série incomplète, trajet absent {key}")
                rows[key] = stored[key]
    compare(base, rows)
    if args.save:
        with args.save.open("x", encoding="utf-8", newline="") as stream:
            write_csv(stream, rows)


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        raise SystemExit(f"Comparaison interrompue · {error}") from error
