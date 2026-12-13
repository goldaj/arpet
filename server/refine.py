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


def sustained_step(rows):
    """Try several recent change points *after* removing measured impulse.

    The stationary or translating camera model is fitted to the prefix only.
    Require agreement with both an independent short fit and the later frames.
    In particular, do not erase a real acceleration, a drift, a single noisy
    observation or an already completed local recovery.
    """
    count = len(rows)
    if count < 9 or rows[-1][4] < .45 or rows[-2][4] < .45:
        return None
    # Fast reject for clean visual intervals. An anomalous speed change must
    # be supported by more than just the last frame.
    changes = []
    for i in range(count-2, max(6, count-7)-1, -1):
        a, b, d = rows[i-2:i+1]
        old, dt = b[0]-a[0], d[0]-b[0]
        if d[0] < -.70 or dt > .245 or old > .245:
            break
        step = tuple(d[k+1]-b[k+1]-d[k+8]-dt*((b[k+1]-a[k+1]-b[k+8])/old+b[k+5])
                     for k in range(3))
        if .018 < hypot(*step) < .20:
            changes.append((i, step))
    if not changes:
        return None
    t = [r[0] for r in rows]
    drift = []
    velocity = []
    for k in range(3):
        series = [rows[0][1+k]]
        impulse = integrated = 0.
        for i in range(1, count):
            integrated += impulse*(t[i]-t[i-1])+rows[i][8+k]
            impulse += rows[i][5+k]
            series.append(rows[i][1+k]-integrated)
        velocity.append(impulse)
        drift.append(series)

    def line(begin, end):
        times = t[begin:end]
        size = len(times)
        mean = sum(times)/size
        var = sum((x-mean)**2 for x in times)
        slopes, offsets = [], []
        for values in drift:
            ys = values[begin:end]
            centre = sum(ys)/size
            slope = sum((x-mean)*(v-centre) for x, v in zip(times, ys))/var
            slopes.append(slope)
            offsets.append(centre-slope*mean)
        return slopes, offsets

    winner = None
    for split, step in changes:
        start = split-1
        while start >= 0 and t[split]-t[start] < 1.17 and rows[start][4] >= .58:
            start -= 1
        start += 1
        if split-start < 6 or t[split-1]-t[start] < .37:
            continue
        slopes, offsets = line(start, split)
        later, second = line(split-4, split)
        delta = [tuple(offsets[k]+slopes[k]*t[i]-drift[k][i] for k in range(3))
                 for i in range(start, count)]
        pre, post = delta[:split-start], delta[split-start:]
        spread = sqrt(sum(hypot(*v)**2 for v in pre)/len(pre))
        length = hypot(*post[0])
        if not max(.021, 5*spread) <= length <= .17 or spread > .0095:
            continue
        if any(hypot(*v) > .016 for v in pre):
            continue
        if hypot(*(a+b for a, b in zip(post[0], step))) > .009+.24*length:
            continue
        # A true step leaves *parallel* trajectories. Test both position and
        # velocity so continued bending or a slow floor bias cannot pass.
        width = max(hypot(*(a-b for a, b in zip(v, post[0]))) for v in post)
        if width > min(.021, .37*length):
            continue
        disagreement = hypot(*(a-b for a, b in zip(offsets, second)))
        if disagreement > min(.024, .40*length) or hypot(*(a-b for a, b in zip(slopes, later))) > .075:
            continue
        rate = tuple(a+b for a, b in zip(slopes, velocity))
        if hypot(*rate) > 2.85 or not .019 <= hypot(*post[-1]) <= .19:
            continue
        # A response is advice for one time instant. The client separately
        # transports it to display time and cancels already repaired offsets.
        quality = min(.91, .99-7*spread-3*width-2*disagreement)*(1+.38*t[split])
        if quality < .54:
            continue
        if winner is not None:
            return None  # Ambiguous split.
        winner = (*post[-1], quality, max(spread, width*.40), *rate)
    return winner


def refine_motion(rows):
    """ARP3 keeps the ARP2 payload. Only the server performs the extra fits."""
    validate(rows)
    if rows[-1][4] < .45 <= rows[-2][4] and rows[-3][4] < .45:
        # A single isolated recovery between two failures is not a reliable
        # terminal velocity, particularly at the turning point of a bend.
        return NO_MOTION
    result = sustained_step(rows)
    if result is not None:
        return result
    return estimate_motion(rows)
