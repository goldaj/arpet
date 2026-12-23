import math
import random
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from refine import (EMPTY, HEADER, MOTION_RESULT, RESULT, SAMPLE,  # noqa: E402
                    estimate, estimate_motion, interrupted, smooth)


def trace(seed=10, jitter=.0, rate=10, count=18):
    # Constant acceleration has an exact trapezoidal integral at any rate.
    gen = random.Random(seed)
    dt = 1/rate
    v = (.5, -.8, -.3)
    a = (.09, -.2, .14)
    rows = []
    for i in range(count):
        t = (i-count+1)*dt
        p = [v[k]*t + a[k]*t*t/2 + gen.gauss(0, jitter) for k in range(3)]
        rows.append([t, *p, .85, *(x*dt for x in a), *(x*dt*dt/2 for x in a)])
    return rows


class RefineTest(unittest.TestCase):
    def test_terminal_velocity(self):
        self.assertEqual(MOTION_RESULT.size, 64)
        for rate in (6, 8, 10, 12):
            values = estimate_motion(trace(rate=rate))
            self.assertEqual(estimate(trace(rate=rate)), values[:5])
            self.assertLess(math.dist(values[5:], (.5, -.8, -.3)), 1e-6)

    def test_interruption_needs_independent_consistency(self):
        for rate in (6, 8, 10, 12):
            for seed in range(10):
                clean = trace(seed, .001, rate)
                clean[-4][4] = 0.
                self.assertIsNone(interrupted(clean))
                for sample in clean[-4:]:
                    sample[2] += .108
                result = interrupted(clean)
                self.assertIsNotNone(result)
                self.assertAlmostEqual(result[1], -.108, delta=.012)
                self.assertLess(abs(estimate_motion(clean)[1]+.108), .012)
                clean[-1][2] -= .108
                self.assertIsNone(interrupted(clean))
                clean[-2][4] = clean[-3][4] = 0.
                self.assertIsNone(interrupted(clean))

    def test_wire(self):
        self.assertEqual((HEADER.size, SAMPLE.size, RESULT.size), (32, 44, 52))
        packet = b''.join(SAMPLE.pack(*r) for r in trace())
        dx, dy, dz, q, _ = estimate(list(SAMPLE.iter_unpack(packet)))
        self.assertLess(math.hypot(dx, dy, dz), 1e-6)
        self.assertGreater(q, .9)

    def test_irregular_intervals(self):
        rows = trace()
        rows.pop(3)
        rows.pop(9)
        for a,b in zip(rows, rows[1:]):
            dt = b[0]-a[0]
            for k, acc in enumerate((.09, -.2, .14)):
                b[5+k] = dt*acc
                b[8+k] = .5*dt*dt*acc
        self.assertLess(math.hypot(*estimate(rows)[:3]), 1e-7)

    def test_dropout(self):
        for rate in (7, 8, 9, 12):
            rows = trace(rate=rate)
            for i in [-2, -1]:
                rows[i][1:5] = [*rows[-3][1:4], 0]
            dx, dy, dz, trust, _ = estimate(rows)
            if rate == 7:
                # The innovation exceeds 27 cm. Leave it to local recovery.
                self.assertEqual((dx, dy, dz, trust), (0., 0., 0., 0.))
                continue
            self.assertGreater(trust, .65)
            self.assertLess(math.hypot(*(p+d for p, d in zip(rows[-1][1:4],(dx,dy,dz)))),.02)

    def test_outliers(self):
        before, after = [], []
        for seed in range(60):
            rows = trace(seed, .007)
            rows[-1][2] += .11
            rows[-1][4] = .27
            result = estimate(rows)
            before.append(abs(rows[-1][2]))
            after.append(abs(result[1]+rows[-1][2]))
        self.assertLess(sum(after),sum(before)*.25)

    def test_unsupported(self):
        rows = trace()
        for r in rows[-4:]:
            r[4] = 0
        self.assertEqual(estimate(rows), EMPTY)
        rows = trace()
        rows[-1][1] = -3.
        self.assertEqual(estimate(rows), EMPTY)
        for bad in (math.inf, math.nan, 99.):
            rows = trace()
            rows[5][6] = bad
            with self.assertRaises(ValueError):
                estimate(rows)

    def test_uniform_motion(self):
        rows = trace()
        for r in rows:
            r[1:4] = [r[0]*2, 0., 0.]
            r[5:] = [0.]*6
        self.assertLess(math.hypot(*estimate(rows)[:3]),.00001)
        self.assertLess(max(map(abs,smooth(rows,1))),.00001)


if __name__ == "__main__":
    unittest.main()
