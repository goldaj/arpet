"""Compare les traces de test synthétiques de deux exécutions --relay.
Les générations sont distinctes des données utilisées pour l'apprentissage.
"""
import argparse
from pathlib import Path
import re
from statistics import mean

TRIAL = re.compile(r"^(\w+) (\d+)ms, RMS (\d+\.\d+) -> (\d+\.\d+) cm, peak "
                   r"(\d+\.\d+) -> (\d+\.\d+), after (\d+\.\d+), used (\d+)$")


def read(path):
    runs = []
    for line in path.read_text(encoding="utf-8").splitlines():
        m = TRIAL.fullmatch(line)
        if not m:
            continue
        name, lag, local, assisted, peak, after, tail, used = m.groups()
        runs.append((name, int(lag), float(local), float(assisted), float(peak), float(after),
                     float(tail), int(used)))
    return runs


def report(before, after):
    if len(before) != 504 or len(after) != 504:
        raise ValueError("Séries incomplètes")
    if any(a[:3] != b[:3] for a, b in zip(before, after)):
        raise ValueError("Ordre des trajectoires ou référence locale différents")
    if any(b[1] == 600 and (b[7] or b[3] != b[2]) for b in after):
        raise ValueError("Réponse périmée appliquée")
    if any(b[6] > .90 or b[5] > b[4]+.11 for b in after):
        raise ValueError("Résidu ou pointe excessifs")
    print("Moyenne des RMS en cm à 32, 83, 120, 172 et 240 ms · sorties arrondies au centième")
    print("Profil      Local    ARP2    ARP3    Réponses admises ARP2 / ARP3")
    for title in sorted({b[0] for b in before}) + ["Tous"]:
        def sample(runs):
            return [r for r in runs if r[1] <= 240 and (title == "Tous" or r[0] == title)]
        a, b = sample(before), sample(after)
        print(f"{title:<10} {mean(i[2] for i in a):>6.3f}  {mean(i[3] for i in a):>6.3f}  "
              f"{mean(i[3] for i in b):>6.3f}     {sum(i[7] for i in a):>5} / {sum(i[7] for i in b):>5}")


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("baseline", type=Path)
    cli.add_argument("candidate", type=Path)
    args = cli.parse_args()
    report(read(args.baseline), read(args.candidate))
