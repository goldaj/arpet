"""Short fixed-lag smoother. No images, identifiers or persistent state.

Each sample is (relative t, x, height, z, visual confidence, Δv[3],
displacement from rest[3]). The last two terms are integrated on the
phone over the preceding interval, with the same clock as the exposure.
The output is a translation in the phone's world axes at the last sample.
"""
from math import hypot, isfinite, sqrt
from struct import Struct

# Network byte order. The client chooses a new epoch on every discontinuity.
HEADER = Struct("!4sqqqI")
SAMPLE = Struct("!11f")
RESULT = Struct("!4sqqq5fI")
MOTION_RESULT = Struct("!4sqqq8fI")
MIN_SAMPLES, MAX_SAMPLES = 6, 24
EMPTY = (0., 0., 0., 0., 0.)
NO_MOTION = EMPTY + (0., 0., 0.)


def validate(rows):
    if not MIN_SAMPLES <= len(rows) <= MAX_SAMPLES:
        raise ValueError("window")
    for i, row in enumerate(rows):
        if len(row) != 11 or not all(isfinite(v) for v in row):
            raise ValueError("sample")
        if (not -4.5 <= row[0] <= .001 or not 0 <= row[4] <= 1
                or max(map(abs, row[1:4])) > 10 or max(map(abs, row[5:8])) > 3
                or max(map(abs, row[8:])) > .65):
            raise ValueError("range")
        if i and not .034 <= row[0]-rows[i-1][0] <= .37:
            raise ValueError("interval")
    if abs(rows[-1][0]) > .001:
        raise ValueError("time origin")


def solve(main, edge, far, rhs):
    """LDLᵀ with half bandwidth 2, overwriting the coefficients."""
    for i in range(len(rhs)):
        if i >= 2:
            v = far[i]
            far[i] /= main[i-2]
            main[i] -= v * far[i]
            edge[i] -= v * edge[i-1]
            rhs[i] -= far[i] * rhs[i-2]
        if i:
            v = edge[i]
            edge[i] /= main[i-1]
            main[i] -= v * edge[i]
            rhs[i] -= edge[i] * rhs[i-1]
        if main[i] <= 1e-10:
            raise ValueError("degenerate")
    for i in range(len(rhs)-1, -1, -1):
        rhs[i] /= main[i]
        if i+1 < len(rhs):
            rhs[i] -= edge[i+1] * rhs[i+1]
        if i+2 < len(rhs):
            rhs[i] -= far[i+2] * rhs[i+2]
    return rhs


def smooth(rows, axis):
    # A position is a soft observation. The speed difference between two
    # adjacent intervals is independent of their unknown starting speed.
    # This formulation never integrates a guessed initial velocity.
    n = len(rows)
    observed = [r[axis+1] for r in rows]
    vertical = axis == 1
    sigma = [.009 + .041*(1-r[4])**2 if r[4] else .32 for r in rows]
    motion = []
    for i in range(2, n):
        a, b = rows[i-1], rows[i]
        u, v = 1/(a[0]-rows[i-2][0]), 1/(b[0]-a[0])
        dv = a[5+axis] - a[8+axis]*u + b[8+axis]*v
        # Horizontal gravity leakage from imperfect orientation is larger.
        noise = (.035 if vertical else .060) + .08*abs(dv) + .075*(1/u+1/v)
        motion.append((u, -(u+v), v, dv, noise))
    x = observed
    for _ in range(4):
        # Cauchy-like reweighting keeps isolated steps in a bad visual pose
        # from moving a coherent track. Keep a positive diagonal throughout.
        main = [1/(s*s*sqrt(1+((v-p)/(2*s))**2)) for s, v, p in zip(sigma, x, observed)]
        rhs = [a*b for a, b in zip(main, observed)]
        edge, far = [0.]*n, [0.]*n
        for i, (u, w, v, dv, noise) in enumerate(motion, 2):
            error = u*x[i-2]+w*x[i-1]+v*x[i]-dv
            weight = 1/(noise*noise*sqrt(1+(error/(4*noise))**2))
            main[i-2] += u*u*weight
            main[i-1] += w*w*weight
            main[i] += v*v*weight
            edge[i-1] += u*w*weight
            edge[i] += w*v*weight
            far[i] += u*v*weight
            rhs[i-2] += u*dv*weight
            rhs[i-1] += w*dv*weight
            rhs[i] += v*dv*weight
        x = solve(main, edge, far, rhs)
    return x


def interrupted(rows):
    """Short, constant visual offset following a loss of confidence.

    After subtracting measured acceleration, a physically continuous camera
    has the same unknown linear drift before and after the interruption.
    Look for a step in *position* with that same slope. Refuse an inconsistent
    prefix, changing error, a one-frame excursion, or a gap too far in the past.
    """
    split = next((i for i in range(len(rows)-1, 0, -1)
                  if rows[i][4] < .45 <= rows[i-1][4]), None)
    if split is None or split < 5 or split == len(rows)-1 or rows[split][0] < -.75:
        return None
    # Build the acceleration-only displacement once, at irregular times.
    t = [r[0] for r in rows]
    pre = []
    for i in range(split-1, -1, -1):
        if t[split]-t[i] > 1.15 or rows[i][4] < .60:
            break
        pre.append(i)
    if len(pre) < 5 or t[pre[0]]-t[pre[-1]] < .36:
        return None
    mean_t = sum(t[i] for i in pre)/len(pre)
    variance = sum((t[i]-mean_t)**2 for i in pre)
    offsets, rates = [], []
    for k in range(3):
        drift = [rows[0][1+k]]
        moment = velocity = 0.
        for i in range(1, len(rows)):
            moment += velocity*(t[i]-t[i-1]) + rows[i][8+k]
            velocity += rows[i][5+k]
            drift.append(rows[i][1+k]-moment)
        mean = sum(drift[i] for i in pre)/len(pre)
        slope = sum((drift[i]-mean)*(t[i]-mean_t) for i in pre)/variance
        offsets.append([mean+slope*(x-mean_t)-v for x, v in zip(t, drift)])
        rates.append(velocity+slope)
    delta = list(zip(*offsets))
    spread = sqrt(sum(hypot(*delta[i])**2 for i in pre)/len(pre))
    if spread > .015 or max(hypot(*delta[i]) for i in pre) > .029 or hypot(*rates) > 2.85:
        return None
    initial = hypot(*delta[split])
    if initial < max(.056, 6*spread) or initial > .205:
        return None
    for i in range(split+1, len(rows)):
        discord = hypot(*(a-b for a, b in zip(delta[i], delta[split])))
        if discord > min(initial*.42, .022+.037*(t[i]-t[split])):
            return None
    if not .041 <= hypot(*delta[-1]) <= .22:
        return None
    # The uncertainty of the velocity estimate grows with the horizon.
    confidence = min(.91, .98-6*spread) * (1+.48*t[split])
    return (*delta[-1], confidence, spread, *rates)


def estimate_motion(rows):
    validate(rows)
    good = [i for i, r in enumerate(rows) if r[4] >= .45]
    if len(good) < 4 or rows[good[-1]][0] < -.32 or rows[good[-3]][0] < -.8:
        return NO_MOTION
    repair = interrupted(rows)
    if repair is not None:
        return repair
    tracks = [smooth(rows, k) for k in range(3)]
    correction = tuple(tracks[k][-1] - rows[-1][k+1] for k in range(3))
    # Robust recent inlier residual and speed guard limit the trust in a
    # window that mixes changed frames of reference or IMU saturation.
    errors = sorted(hypot(*(tracks[k][i]-rows[i][k+1] for k in range(3))) for i in good[-10:])
    noise = errors[len(errors)//2]
    dt = rows[-1][0]-rows[-2][0]
    speed = hypot(*(a[-1]-a[-2] for a in tracks))/dt
    # Account for acceleration inside the last interval. The phone uses
    # the terminal velocity only to verify that an error still exists.
    velocity = tuple((a[-1]-a[-2]-rows[-1][8+k])/dt+rows[-1][5+k]
                     for k, a in enumerate(tracks))
    if speed > 2.85 or hypot(*velocity) > 3.2 or noise > .05 or hypot(*correction) > .27:
        return NO_MOTION
    trust = min(1., len(good)/7) * max(0., 1-noise/.065) * (1+rows[good[-1]][0])
    return (*correction, trust, noise, *velocity)


def estimate(rows):
    return estimate_motion(rows)[:5]
