#!/usr/bin/env python3
"""Rejouer les décisions de continuité verticale sur un journal Lite.

python -B tools/replay-height.py session.jsonl.gz | bash tools/check-core.sh --rise
Les bornes en secondes après --rise sélectionnent les fenêtres à compter.
Le contrôle conserve les observations antérieures au début de la fenêtre.
Les données intermédiaires sont privées. L'outil reprend les mesures de la
version enregistrée, sans image et sans recalcul des trajectoires suivantes.
"""
import argparse
import gzip
import json
import math
from pathlib import Path


def records(stream):
    h = None
    origin = 0
    adjustment = None
    for line in stream:
        if not any(t in line for t in (b'"lite.direct"', b'"lite.accel"', b'"lite.foregroundMotion"',
                                       b'"lite.stream"', b'"lite.reset"', b'"lite.pose"', b'"lite.supported"',
                                       b'"video.start"', b'"lite.height"', b'"lite.rapid"')):
            continue
        row = json.loads(line)
        e, d = row['event'], row['data']
        if e == 'lite.accel':
            a, t = d.get('verticalMs2'), d.get('sensorNs')
            if a is not None and t and math.isfinite(a):
                yield ['a', t, a]
        elif e == 'video.start':
            origin = d.get('startMs') or row['elapsedMs']
        elif e in ('lite.stream', 'lite.reset', 'lite.supported', 'lite.height'):
            h, adjustment = None, None
            yield ['r']
        elif e == 'lite.pose':
            h = d.get('localHeightM') or d.get('heightM')
        elif e == 'lite.foregroundMotion':
            adjustment = d
        elif e == 'lite.rapid':
            start, end = d.get('originNs'), d.get('endNs')
            if start and end and start < end:
                yield ['p', row['elapsedMs'] - origin, start, end]
        elif e == 'lite.direct':
            t = d.get('captureNs')
            pair = adjustment if adjustment and adjustment.get('captureNs') == t else None
            adjustment = None
            start = pair.get('fromNs') if pair else d.get('referenceNs')
            ratio = (pair or d).get('heightRatio')
            raw = d.get('heightRatio') if d.get('referenceNs') == start else None
            if (not t or not start or not ratio or not h or not .4 <= h <= 2.4
                    or not 8_000_000 <= t - start <= 105_000_000):
                yield ['x']
                continue
            reliable = (d.get('bins') or 0) >= 6 and (d.get('samples') or 0) >= 108
            reliable = reliable and (d.get('correlation') or 0) > .75 and (d.get('error') or 0) <= 1
            mode = (pair or {}).get('source')
            yield ['d', row['elapsedMs'] - origin, start, t, h, ratio, (raw or 0) if reliable else 0,
                   int(bool(pair)), int(mode == 'inertia'), (pair or {}).get('ageNs') or 0]


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('path', type=Path)
    args = parser.parse_args()
    with gzip.open(args.path, 'rb') as stream:
        for record in records(stream):
            print(*record)
