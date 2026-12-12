#!/usr/bin/env python3
"""Compare deux horodatages sur les mêmes correspondances du journal Lite.
Pas de rejeu d'images, ni de mesure de l'erreur par rapport à la pièce.
"""
from argparse import ArgumentParser
from bisect import bisect_left
from collections import Counter
import gzip
import json
from math import hypot, isfinite
from statistics import median, quantiles


def dot(a, b):
    return sum(x*y for x, y in zip(a, b))


def unit(v):
    size = hypot(*v)
    if size < .5:
        raise ValueError
    return [x/size for x in v]


def orientation(t, ticks, rotation):
    i = bisect_left(ticks, t)
    if not 0 < i < len(ticks):
        raise ValueError
    a, b = ticks[i-1:i+1]
    if max(t-a, b-t) > 80_000_000:
        raise ValueError
    f = (t-a)/(b-a)
    v = [x+(y-x)*f for x, y in zip(rotation[a], rotation[b])]
    x = unit(v[:3])
    k = dot(x, v[3:6])
    y = unit([a-k*b for a, b in zip(v[3:6], x)])
    z = [x[i-2]*y[i-1]-x[i-1]*y[i-2] for i in range(3)]
    return x, y, z


def project(pixels, matrix, projection, height, size, angle):
    floor = []
    for px, py in pixels:
        u = (2*(px+.5)/size[0]-1)/projection[0]
        v = (2*(py+.5)/size[1]-1)/projection[5]
        for _ in range(angle//90):
            u, v = -v, u
        x, y, z = (dot(row, (u, v, -1)) for row in matrix)
        if z > -.12:
            raise ValueError
        floor.append((-height*x/z, height*y/z))
    return floor


def centred(points):
    mx, my = (sum(x)/len(points) for x in zip(*points))
    return [(x-mx, y-my) for x, y in points]


def residual(old, new):
    # Least squares with one common scale and two translation components.
    a, b = centred(old), centred(new)
    ratio = sum(dot(x, y) for x, y in zip(a, b))/sum(dot(y, y) for y in b)
    return sum(hypot(x-ratio*u, y-ratio*v) for (x, y), (u, v) in zip(a, b))/len(a)


def compare(path):
    optics, images, poses, capture, rotation, matches = {}, {}, {}, {}, {}, []
    issues = Counter()
    with gzip.open(path, 'rb') as stream:
        for line in stream:
            try:
                row = json.loads(line)
                name, d = row['event'], row['data']
                if name == 'lite.optics':
                    optics = d
                elif name == 'lite.image' and optics.get('realtime') and d['captureNs'] > 0:
                    images[d['captureNs']] = (d['stampNs'], (d['rotationDeg']-optics['sensorDeg']) % 360)
                elif name == 'lite.pose':
                    poses[d['captureNs']] = (d['projection'], d['nominalM'])
                elif name == 'lite.capture':
                    capture[d['stampNs']] = (d['exposureNs'], d['rollingSkewNs'])
                elif name == 'lite.rotation':
                    rotation[d['sensorNs']] = d['deviceToEnu']
                elif name == 'lite.matches' and d['accepted']:
                    matches.append(d)
            except (TypeError, KeyError, ValueError, AttributeError):
                issues['ligne ignorée'] += 1
    ticks = sorted(rotation)
    series = []
    for d in matches:
        try:
            p = d['accepted']
            if len(p) < 12 or len(p) % 4:
                raise ValueError
            endpoints = []
            for j, t in enumerate((d['referenceNs'], d['targetNs'])):
                stamp, angle = images[t]
                exposure, skew = capture[stamp]
                if not (0 < exposure <= 150e6 and 0 <= skew <= 100e6 and angle % 90 == 0):
                    raise ValueError
                pixels = list(zip(p[2*j::4], p[2*j+1::4]))
                endpoints.append([project(pixels, orientation(stamp+dt, ticks, rotation),
                                          *poses[t], (d['width'], d['height']), angle)
                                  for dt in (0, (exposure+skew)/2)])
            errors = [1000*residual(*pair) for pair in zip(*endpoints)]
            if not all(map(isfinite, errors)):
                raise ValueError
            series.append(errors)
        except (IndexError, TypeError, KeyError, ValueError, ArithmeticError):
            issues['paire non comparable'] += 1
    print(f"{len(series)}/{len(matches)} paires comparables · horloge commune et métadonnées exactes")
    if issues:
        print(dict(issues))
    if len(series) < 2:
        return
    for label, errors in zip(('Début', 'Milieu'), zip(*series)):
        p90 = quantiles(errors, n=10, method='inclusive')[8]
        print(f"{label} · résidu médian {median(errors):.2f} mm · p90 {p90:.2f} mm")


if __name__ == '__main__':
    parser = ArgumentParser(description=__doc__)
    parser.add_argument('journal')
    compare(parser.parse_args().journal)
