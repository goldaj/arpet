"""Apprendre hors ligne le risque de perdre la prochaine mesure visuelle.
Ne lit que les événements de suivi et l'origine du lancement pour dédoublonner.
Aucune coordonnée, image, empreinte de pièce ou clé de session dans le modèle.
"""
import argparse
from dataclasses import dataclass
import gzip
import json
from math import hypot, exp, isfinite
from pathlib import Path

NAMES = ("bias", "rejected", "recentLoss", "inliers", "quality", "residual", "shift",
         "scale", "features", "relative", "flow", "flowRatio", "flowError", "interval",
         "weak", "motionOnWeak")
GAP = 380_000_000


@dataclass
class Session:
    tokens: set
    samples: list
    events: int
    version: str


def vector(d, history, dt):
    def ratio(k, m):
        return min(1., (d.get(k) or 0) / m)
    accepted = bool(d.get("accepted"))
    matches = d.get("matches") or 0
    inliers = d.get("inliers") or 0
    movement = min(1., hypot(*(d.get("delta") or (0, 0))) / .22)
    gap = min(1., abs((d.get("scale") or 1) - 1) / .16)
    coverage = min(1., inliers / max(1, matches))
    weak = 1 - min(1., inliers / 12)
    return (1., float(not accepted), history, min(1., inliers/32), coverage, ratio("residualM", .045),
            movement, gap, ratio("features", 50), float(bool(d.get("relative"))), ratio("flowInliers", 32),
            ratio("flowInliers", max(1, d.get("flowMatches") or 0)), ratio("flowResidualM", .06),
            min(1., dt / 240_000_000), weak, (movement+gap)*.5*weak)


def read(path):
    tokens, rows = set(), []
    version = "antérieure"
    with gzip.open(path, "rb") as stream:
        for line in stream:
            if b'"session.start"' in line:
                header = json.loads(line)
                data = header["data"]
                tokens.add((header.get("utcMs"), data.get("session")))
                version = data.get("versionName", version)
            elif b'"lite.analysis"' in line or b'"lite.reset"' in line or b'"lite.stream"' in line:
                event = json.loads(line)
                if event["event"] == "lite.analysis":
                    rows.append(event["data"])
                elif event["event"] in ("lite.reset", "lite.stream"):
                    rows.append(None)
    if len(tokens) != 1 or (None, None) in tokens:
        raise ValueError("Origine de session absente ou ambiguë")
    samples, prev, history = [], None, .5
    for d in rows:
        if d is None:
            prev, history = None, .5
            continue
        stamp = d["captureNs"]
        dt = stamp-prev[0] if prev else 0
        lost = int(not d.get("accepted", False))
        if prev and 35_000_000 <= dt <= GAP:
            samples.append((prev[1], lost))
        else:
            history, dt = .5, 0
        history += .36*(lost-history)
        v = vector(d, history, dt)
        prev = (stamp, v) if all(map(isfinite, v)) else None
    return Session(tokens, samples, sum(d is not None for d in rows), version)


def split(training, validation):
    def unique(paths):
        by_id = {}
        for file in paths:
            s = read(file)
            token = next(iter(s.tokens))
            if token not in by_id or s.events > by_id[token].events:
                by_id[token] = s
        return by_id
    train, test = unique(training), unique(validation)
    if set(train).intersection(test):
        raise ValueError("Même lancement dans apprentissage et validation")
    return list(train.values()), list(test.values())


def sigmoid(z):
    return 1/(1+exp(-max(-24., min(24., z))))


def predict(x, weights):
    return sigmoid(sum(a*b for a, b in zip(x, weights)))


def solve(matrix, vector):
    # Positive definite regularised Hessian, small dense system.
    n = len(matrix)
    for i in range(n):
        diag = matrix[i][i]
        if diag < 1e-12:
            raise ValueError("Hessienne dégénérée")
        for j in range(i+1, n):
            factor = matrix[j][i] / diag
            for k in range(i+1, n):
                matrix[j][k] -= factor * matrix[i][k]
            vector[j] -= factor*vector[i]
    for i in range(n-1, -1, -1):
        vector[i] = (vector[i]-sum(matrix[i][j]*vector[j] for j in range(i+1, n))) / matrix[i][i]
    return vector


def fit(sessions):
    n = len(NAMES)
    # A long video cannot dominate just because recording lasted longer.
    rows = [(x, y, min(1., 1250/max(1, len(s.samples))))
            for s in sessions for x, y in s.samples]
    if len(rows) < 180 or len({y for x, y, w in rows}) < 2:
        raise ValueError("Pas assez de mesures ou une seule classe")
    weights = [0.]*n
    penalty = [.02]+[3.]*(n-1)
    for _ in range(14):
        hessian = [[p if i == j else 0. for i in range(n)] for j, p in enumerate(penalty)]
        grad = [-a*b for a, b in zip(weights, penalty)]
        for x, y, w in rows:
            p = predict(x, weights)
            for i, a in enumerate(x):
                if not a:
                    continue
                grad[i] += w*a*(y-p)
                row = hessian[i]
                scale = a*p*(1-p)*w
                for j in range(i+1):
                    row[j] += scale*x[j]
        for i in range(n):
            for j in range(i):
                hessian[j][i] = hessian[i][j]
        delta = solve(hessian, grad)
        weights = [a+b for a, b in zip(weights, delta)]
        if sum(b*b for b in delta) < 1e-14:
            break
    return [round(x, 9) for x in weights]


def adaptive(items, weights):
    """Causal mixture. Score a forecast before using its outcome to recalibrate.
    Bias and losses are volatile, scoped to this launch and past transitions.
    """
    bias, slow, costs = 0., .5, [0.]*4
    for x, y in items:
        if x[13] == 0:
            slow = .5
        slow += .12*(x[1]-slow)
        z = sum(a*b for a, b in zip(x, weights))
        p = [sigmoid(z), sigmoid(z+bias), x[2], slow]
        votes = [exp(-1.9*(c-min(costs))) for c in costs]
        result = sum(a*b for a, b in zip(p, votes))/sum(votes)
        yield x, y, result
        bias = max(-3., min(3., .998*bias+.18*(y-p[1])))
        costs = [.994*c+(prediction-y)**2 for c, prediction in zip(costs, p)]


def performance(data, fn):
    pairs = sorted((fn(x), y) for x, y in data)
    n = len(pairs)
    positives = sum(y for p, y in pairs)
    auc = wins = negative = 0
    i = 0
    while i < n:
        j = i+1
        while j < n and pairs[j][0] == pairs[i][0]:
            j += 1
        yes = sum(y for p, y in pairs[i:j])
        no = j-i-yes
        wins += yes*(negative+.5*no)
        negative += no
        i = j
    if negative and positives:
        auc = wins/negative/positives
    return (sum((y-p)**2 for p, y in pairs)/n, auc)


def report(sessions, tests, weights):
    rows = [r for s in sessions for r in s.samples]
    base = sum(y for x, y in rows)/len(rows)
    states = {}
    for value in (0, 1):
        observed = [y for x, y in rows if x[1] == value]
        states[value] = sum(observed)/len(observed) if observed else base
    print("Entraînement", len(rows), "paires,", sum(bool(s.samples) for s in sessions),
          "lancements exploitables sur", len(sessions))
    print("Risque de référence", round(base, 4), "transition", [round(x, 4) for x in states.values()])
    for test in tests:
        items = test.samples
        if not items:
            print(test.version, "aucune paire admissible")
            continue
        scores = list(adaptive(items, weights))
        for scope, data in (("toutes", items), ("après succès", [row for row in items if not row[0][1]])):
            if not data:
                continue
            print(test.version, scope, len(data), "paires,", sum(y for x, y in data), "rejets")
            for title, fn in (("taux fixe", lambda x: base), ("transition", lambda x: states[x[1]]),
                              ("historique", lambda x: x[2]), ("appris", lambda x: predict(x, weights))):
                brier, auc = performance(data, fn)
                print(f"{title} Brier {brier:.5f} AUC {auc:.4f}")
            chosen = [(p, y) for x, y, p in scores if scope == "toutes" or not x[1]]
            brier, auc = performance(chosen, lambda p: p)
            print(f"adaptatif Brier {brier:.5f} AUC {auc:.4f}")


def java(weights):
    content = "\n".join(f"        {v:.9f}, // {n}" for v, n in zip(weights, NAMES))
    return ("package fr.arpet.app.lite;\n\n"
            "/** Aggregate logistic coefficients. Generated by tools/train-forecast.py. */\n"
            "final class ForecastWeights {\n"
            "    static final double[] W={\n"+content+"\n    };\n}\n")


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--train", type=Path, nargs="+", required=True)
    cli.add_argument("--test", type=Path, nargs="+", required=True)
    cli.add_argument("--java", type=Path)
    args = cli.parse_args()
    train, test = split(args.train, args.test)
    coef = fit(train)
    report(train, test, coef)
    if args.java:
        with args.java.open("w", encoding="utf-8", newline="\n") as out:
            out.write(java(coef))
