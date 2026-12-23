#!/usr/bin/env python3
"""Compare la marche Libre enregistrée à la marche actuelle, localement.

python -B tools/replay-walk.py session.jsonl.gz | bash tools/check-core.sh --walk
La sortie intermédiaire contient des mesures de mouvement. Ne pas la publier.
Rejoue le premier segment Libre sans déplacement tactile ni commande, sur sol
libre. La caméra est imposée, les obstacles et les nouveaux gestes sont exclus.
Avec --segments, rejoue les tronçons continus en incluant les pas et les
reprises de flux. Utiliser alors la cible --trail du script check-core.sh.
"""
import argparse
import gzip
import json
import math
from pathlib import Path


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


def segments(stream):
    """Un tronçon commence à la position observée. Ne jamais lui substituer
    un point de la prise suivante ni associer la caméra d'une autre image.
    """
    fields = {}
    group = None
    segment = 0
    last = lastframe = -1
    for line in stream:
        e = json.loads(line)
        name, frame, data = e['event'], e.get('frame'), e['data']
        if name in ('lite.reset', 'lite.stream', 'lite.movement', 'lite.command', 'lite.anchor'):
            group = None
            fields.clear()
        elif name == 'lite.spawn' and data.get('placed'):
            group = None
        elif name in ('lite.pose', 'lite.image', 'lite.world'):
            fields[name] = frame, data
        elif name == 'lite.frame':
            info, fields = fields, {}
            if (not data.get('free') or not data.get('pet') or data.get('suspended')
                    or not data.get('active') or data.get('called') or data.get('playing')
                    or type(frame) is not int or len(info) != 3 or any(f != frame for f, _ in info.values())):
                group = None
                continue
            p, i, w = (info[key][1] for key in ('lite.pose', 'lite.image', 'lite.world'))
            now = e.get('frameNs')
            key = data.get('stream'), data.get('session')
            lens = p.get('localCamera') or p.get('camera')
            if any(not isinstance(a, list) or len(a) != size for a, size in (
                    (w.get('centre'), 2), (lens, 2), (p.get('view'), 16), (data.get('pet'), 2))):
                group = None
                continue
            sample = [now, w.get('dt'), p.get('captureNs'), p.get('steps'), *w['centre'],
                      *lens, p.get('localHeightM') or p.get('heightM'),
                      p.get('nominalM'), i.get('tanX'), i.get('tanY'), *p['view'], *data['pet'],
                      w.get('roamM') or 2.]
            if (len(sample) != 31 or any(type(v) not in (int, float) or not math.isfinite(v) for v in sample)
                    or not 0 <= w['dt'] <= .1 or p['steps'] < 0 or min(i['tanX'], i['tanY']) <= 0):
                group = None
                continue
            if group != key or not 0 < now - last <= 300_000_000 or lastframe + 1 != frame:
                segment += 1
            last, lastframe, group = now, frame, key
            yield [segment, *sample]


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('path', type=Path)
    parser.add_argument('--segments', action='store_true')
    args = parser.parse_args()
    with gzip.open(args.path) as log:
        for sample in (segments if args.segments else walk)(log):
            print(*sample)
