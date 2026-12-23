"""Convertir hors Git des journaux Lite en mesures de qualité sans positions.
Un lancement compte une fois, même si plusieurs arrêts vidéo ont été partagés.
Les temps des analyses sont relatifs à la première analyse. Aucun identifiant n'est écrit.
"""
import argparse
import gzip
import json
import math
from pathlib import Path


def read(path):
    session, rows, origin = None, [], None
    with gzip.open(path, 'rb') as f:
        for line in f:
            if not any(k in line for k in (b'"session.start"', b'"lite.analysis"', b'"lite.reset"', b'"lite.stream"')):
                continue
            e = json.loads(line)
            d = e['data']
            if e['event'] == 'session.start':
                if session is not None or not e.get('utcMs'):
                    raise ValueError('Origine ambiguë')
                session = (e['utcMs'], d.get('session', ''))
            elif e['event'] in ('lite.reset', 'lite.stream'):
                rows.append('-')
            elif e['event'] == 'lite.analysis':
                t = d['captureNs']
                if origin is None:
                    origin = t
                if d.get('seed') or d.get('cause') == 'téléphone immobile':
                    rows.append('-')
                    continue
                def value(k):
                    return d.get(k) or 0
                fields = [t-origin+1, int(bool(value('accepted'))), value('inliers'), value('matches'),
                          value('residualM'), math.hypot(*(d.get('delta') or [0, 0])), d.get('scale') or 1,
                          value('features'), int(bool(value('relative'))), value('flowInliers'),
                          value('flowMatches'), value('flowResidualM')]
                rows.append(' '.join(map(str, fields)))
    if session is None:
        raise ValueError('Journal sans lancement')
    return session, rows


def convert(paths, folder):
    launches = {}
    for path in paths:
        token, rows = read(path)
        if len(rows) > len(launches.get(token, [])):
            launches[token] = rows
    folder.mkdir(parents=True, exist_ok=True)
    for i, key in enumerate(sorted(launches), 1):
        (folder / f'{i:03}.learn').write_text('\n'.join(launches[key]), encoding='ascii')
    print(f'{len(launches)} lancements, {sum(map(len, launches.values()))} lignes')


if __name__ == '__main__':
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument('folder', type=Path)
    args.add_argument('logs', nargs='+', type=Path)
    cfg = args.parse_args()
    convert(cfg.logs, cfg.folder)
