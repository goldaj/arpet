#!/usr/bin/env python3
"""Rejouer les tentatives de premier appui Libre de Lite.

python -B tools/replay-framing.py session.jsonl.gz | bash tools/check-core.sh --framing 780 2 160
Le flux intermédiaire est privé. Le banc teste chaque image séparément,
sur sol libre, avec la hauteur des commandes exprimée en millièmes d'écran.
"""
import argparse
import gzip
import json
import math
from pathlib import Path


def records(stream):
    image = pose = spawn = world = None
    stream_id = 0
    names = (b'"lite.image"', b'"lite.pose"', b'"lite.spawn"', b'"lite.world"', b'"lite.frame"',
             b'"lite.stream"', b'"lite.reset"')
    for line in stream:
        if not any(k in line for k in names):
            continue
        row = json.loads(line)
        key, data = row['event'], row['data']
        if key in ('lite.stream', 'lite.reset'):
            image = pose = spawn = world = None
            stream_id += 1
        elif key == 'lite.image':
            image = data
        elif key == 'lite.pose':
            pose = data
        elif key == 'lite.spawn':
            spawn = data
        elif key == 'lite.world':
            world = data
        elif key == 'lite.frame':
            if (data.get('free') and not data.get('suspended') and image and pose and spawn and world
                    and pose.get('captureNs') and pose.get('captureNs') == image.get('captureNs') and world.get('centre')
                    and pose.get('camera') and pose.get('view')):
                sample = [row['elapsedMs']*.001, stream_id, int(bool(data.get('placementReady'))),
                          int(spawn.get('candidate') is not None), int(bool(spawn.get('placed'))),
                          pose['heightM'], *pose['camera'], *world['centre'], image['tanX'], image['tanY'],
                          *pose['view']]
                if len(sample) != 28 or not all(isinstance(v, (int, float)) and math.isfinite(v) for v in sample):
                    raise ValueError('Pose non exploitable')
                yield sample
            image = pose = spawn = world = None


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('path', type=Path)
    with gzip.open(parser.parse_args().path, 'rb') as session:
        for record in records(session):
            print(*record)
