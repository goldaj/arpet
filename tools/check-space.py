#!/usr/bin/env python3
"""Compare the room model and the renderer on a selected recording, locally.

No private coordinates or filenames in the output. This detects disagreements
between two estimates, not physical ground truth. Times are seconds after
video.start. A clip export can contain earlier recording attempts.
"""
import argparse
from collections import Counter
import gzip
import json
import math


def events(path, keys):
    patterns = [('"event":"' + event + '"').encode() for event in keys]
    with gzip.open(path, 'rb') as stream:
        for line in stream:
            if any(pattern in line for pattern in patterns):
                row = json.loads(line)
                if row['event'] in keys:
                    yield row['elapsedMs'], row['event'], row['data']


def intersects(render, planes, border=.03, footprints=()):
    """Test the camera-to-centre ray against the inside of a supported patch."""
    uv = render.get('centreUvDepthM')
    if not uv or uv[2] <= 0 or not (0 <= uv[0] < 1 and 0 <= uv[1] < 1):
        return False
    c = render['cameraWorldM']
    v = [m - x for x, m in zip(c, render['centreWorldM'])]
    if abs(v[1]) < .001:
        return False
    radius = max(render['radiusXM'], render['radiusYM'])
    for i in range(0, len(planes) - 9, 10):
        x, z, y, ax, az, width, depth = planes[i:i + 7]
        u = (y - c[1]) / v[1]
        if not 0 < u < 1 or math.hypot(*v) * (1 - u) < radius:
            continue
        dx, dz = c[0] + u*v[0] - x, c[2] + u*v[2] - z
        a, b = dx*ax + dz*az, dz*ax - dx*az
        if width <= 0 or depth <= 0 or abs(a) > width/2 - border or abs(b) > depth/2 - border:
            continue
        if i//10 < len(footprints):
            col, row = min(7, int(8*a/width+4)), min(7, int(8*b/depth+4))
            if not (int(footprints[i//10]) & (1 << (row*8+col))):
                continue
        return True
    return False


def assess(rows, start, end):
    metrics = Counter()
    seen = set()
    render = None
    semantics = Counter()
    room = Counter()
    models = {}
    for when, event, d in rows:
        if event == 'pet.draw':
            render = d
        if not start <= when < end:
            continue
        if event == 'pet.draw':
            metrics['rendus'] += 1
            q = d.get('coverEstimate')
            if q is not None:
                metrics['évaluables'] += 1
                metrics['masqués'] += int(q > 0)
                if 'maskActive' in d:
                    metrics['masque_actif'] += int(d['maskActive'])
        if event == 'lite.occlusion':
            metrics['projections'] += 1
            metrics['projections_vides'] += int(not d.get('pixels'))
            metrics['pixels_carte'] += d.get('atlasPixels', 0)
            metrics['pixels_agrandis'] += d.get('magnifiedPixels', 0)
        if event == 'lite.roomBridge':
            room['intermédiaires'] += 1
            room['intermédiaires_retenues'] += int(bool(d.get('kept')))
            # Their geometric results are counted once by room3d.
        if event == 'lite.roomPlan':
            room['plans_ouverts'] += 1
            for key in ('points', 'faces', 'edges3d', 'holes', 'weak', 'targets', 'captions'):
                room['dernier_plan_' + key] = d.get(key, 0)
        if event == 'lite.roomDisplay':
            for key in ('shots', 'eligible', 'compared', 'overlaid', 'recovered', 'uniqueCells', 'stableCells',
                        'plans', 'visits', 'commonOrigin', 'legacyHeight', 'visualLinks', 'pooledLinks', 'rayPairs', 'rayLinks', 'manualLinks', 'inconsistent', 'unreadable',
                        'situatedShots', 'noMapShots', 'waitingShots', 'waitingPoints', 'waitingEdges'):
                room['dernier_aperçu_' + key] = d.get(key, 0)
        if event == 'lite.room3d':
            # Snapshot counters may span several clips or reset on a room change.
            room['mesures'] += 1
            room['sans_rayon'] += int(not d.get('rays'))
            room['rayons'] += d.get('rays', 0)
            room['observations_arêtes'] += d.get('edges3d', 0)
            room['sept_repères_ou_plus'] += int(d.get('located', 0) >= 7)
            room['sans_localisation_ni_rayon'] += int(not d.get('located') and not d.get('rays'))
            room['rayons_multivues'] += d.get('multiRays', 0)
            room['raccords'] += int(bool(d.get('inliers')))
            room['recalées'] += int(bool(d.get('aligned')))
            room['avec_prévisions'] += int(bool(d.get('predictions')))
            room['avec_ancienne_visite'] += int(bool(d.get('oldCells')))
            room['avec_retour_interne'] += int(bool(d.get('returningCells')))
            room['vues_rattachées'] += d.get('joined', 0)
            if d.get('shots'):
                room['dernières_vues_cumulées'] = d['shots']
                if 'rooms' in d:
                    room['pièces_actives'] = d['rooms']
                    room['repères_de_calcul'] = d.get('localFrames', 0)
                else:
                    room['dernières_zones_cumulées'] = d.get('zones', 0)
            if d.get('zoneReason') in {'epoch', 'lens', 'gap', 'conflict', 'jump', 'uncertain', 'start'}:
                room['rupture_' + d['zoneReason']] += 1
        if event == 'lite.learning' and d.get('task') in {'TRACK', 'DETECT', 'PLACE', 'ROUTE'}:
            models[d['task']] = {k: d[k] for k in ('sessions', 'examples', 'positive', 'adjusted', 'influence',
                'onlineBrier', 'baseBrier', 'rateBrier', 'sessionOutcomes', 'sessionWalks',
                'sessionCompleted', 'sessionBaseBrier', 'sessionUsedBrier') if k in d}
        if event != 'lite.spatial':
            continue
        if 'topPixels' in d:
            metrics['pixels_plateau'] += d['topPixels']
            metrics['pixels_comparés'] += d['planeComparedPx']
            metrics['paires_ajustées'] += d['refinedPairs']
            metrics['plans_photométriques'] += sum(bool(x) for x in (d.get('topData') or [])[5::6])
        items = d.get('objectData') or []
        for i in range(0, len(items)-11, 12):
            if items[i] in (9, 11, 16, 18, 20):
                semantics[int(items[i+7])] += 1
        if not d.get('measured') or d['captureNs'] in seen:
            continue
        seen.add(d['captureNs'])
        metrics['mesures'] += 1
        metrics['sans_point_confirmé'] += int(not d.get('checked'))
        metrics['sans_paire_testée'] += int(not d.get('tested'))
        metrics['points_sans_confirmation'] += int(bool(d.get('points')) and not d.get('checked'))
        for key in ('detailTrials', 'detailPoints', 'laterTrials', 'laterPoints', 'floorVeto', 'bandPixels'):
            if key in d:
                metrics[key] += d[key]
        metrics['paires_épipolaires'] += d.get('epipolarFits', 0)
        metrics['pauses_revérifiées'] += int(bool(d.get('pauseTested')))
        metrics['plateaux'] += int(bool(d.get('shelves')))
        if render and intersects(render, d.get('shelfData') or [], footprints=d.get('shelfTiles') or []):
            metrics['intersections'] += 1
            if render.get('coverEstimate') == 0:
                metrics['intersections_à_zéro'] += 1
    return dict(metrics, sources_objets=dict(semantics), carte=dict(room), derniers_modèles=models)


def recordings(path):
    markers = {}
    for _, kind, data in events(path, {'video.start', 'video.stop', 'lite.learningClip'}):
        if kind == 'video.start':
            markers = {}
        elif kind == 'video.stop':
            if data.get('startMs', -1) >= 0:
                yield data, markers
            markers = {}
        elif data.get('boundary') == 'end' and data.get('task') in {'TRACK', 'DETECT', 'PLACE', 'ROUTE'}:
            markers[data['task']] = {k: data[k] for k in ('sessions', 'valid', 'total', 'outcomes', 'adjusted',
                'walks', 'completed', 'baseBrier', 'usedBrier', 'influence') if k in data}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('journal')
    parser.add_argument('--video', type=int, help='1-based index, default last completed clip')
    parser.add_argument('--start', type=float, default=0)
    parser.add_argument('--end', type=float)
    a = parser.parse_args()
    clips = list(recordings(a.journal))
    index = a.video if a.video is not None else len(clips)
    if not 1 <= index <= len(clips):
        parser.error('prise introuvable')
    clip, markers = clips[index - 1]
    origin = clip['startMs']
    end = clip['stopMs'] if a.end is None else min(clip['stopMs'], origin+1000*a.end)
    start = origin+1000*a.start
    if not origin <= start < end:
        parser.error('intervalle hors de la prise')
    chosen = {'lite.spatial', 'pet.draw', 'lite.occlusion', 'lite.room3d', 'lite.roomBridge',
              'lite.roomPlan', 'lite.roomDisplay', 'lite.learning'}
    result = assess(events(a.journal, chosen), start, end)
    if start == origin and end == clip['stopMs'] and markers:
        result['modèles_de_la_prise'] = markers
    print(json.dumps(result, ensure_ascii=False))


if __name__ == '__main__':
    main()
