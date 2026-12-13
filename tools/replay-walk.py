#!/usr/bin/env python3
"""Compare la marche Libre enregistrée à la marche actuelle, localement.

python -B tools/replay-walk.py session.jsonl.gz | bash tools/check-core.sh --walk
La sortie intermédiaire contient des mesures de mouvement. Ne pas la publier.
Rejoue le premier segment Libre sans déplacement tactile ni commande, sur sol
libre. La caméra est imposée, les obstacles et les nouveaux gestes sont exclus.
"""
import gzip
import json
import sys


def walk(stream):
    pose = image = world = None
    started = False
    for line in stream:
        r = json.loads(line)
        kind, d = r['event'], r['data']
        if kind == 'lite.image':
            image = d
        elif kind == 'lite.pose':
            pose = d
        elif kind == 'lite.world':
            world = d
        elif kind == 'lite.frame':
            if started and not d.get('free'):
                break
            if (not d.get('free') or not d.get('pet') or d.get('suspended')
                    or not pose or not image or not world):
                continue
            started = True
            lens = pose.get('localCamera') or pose['camera']
            yield [world['dt'], pose['captureNs'], *world['centre'], *lens,
                   pose.get('localHeightM') or pose['heightM'], pose['nominalM'],
                   image['tanX'], image['tanY'], *pose['view'], *d['pet'],
                   d['headingRad'], int(d['state'] == 'WANDER'), int(d['moving'])]
            world = None
        elif started and kind in ('lite.command', 'lite.reset', 'lite.stream'):
            break


if __name__ == '__main__':
    with gzip.open(sys.argv[1]) as log:
        for sample in walk(log):
            print(*sample)
