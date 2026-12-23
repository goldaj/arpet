import asyncio
import math
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import service
from refine import (HEADER, MOTION_RESULT, NO_MOTION, RESULT, SAMPLE,
                    estimate_motion, refine_motion, sustained_step)
from test_refine import trace


class TemporalTests(unittest.TestCase):
    def test_confirmed_even_at_high_visual_confidence(self):
        old = new = 0.
        found = count = 0
        for rate in (7, 9, 10, 12):
            for seed in range(24):
                rows = trace(seed, .0015, rate, count=20)
                for r in rows[-4:]:
                    r[1] += .028
                    r[2] -= .078
                for axis in (1, 2, 3):
                    base = rows[-1][axis]
                    for r in rows:
                        r[axis] -= base
                update = refine_motion(rows)
                old += math.dist(estimate_motion(rows)[:3], (-.028, .078, 0.))
                new += math.dist(update[:3], (-.028, .078, 0.))
                found += int(sustained_step(rows) is not None)
                count += 1
        self.assertGreater(found, .85*count)
        self.assertLess(new, old*.23)

    def test_do_not_smooth_out_real_camera_motion(self):
        for rate in (7, 8, 11, 12):
            for seed in range(50):
                clean = trace(seed, .002, rate)
                self.assertIsNone(sustained_step(clean))
                # One spike is not an enduring change.
                clean[-1][2] += .07
                self.assertIsNone(sustained_step(clean))
                clean = trace(seed, .002, rate)
                for i, r in enumerate(clean[-5:]):
                    r[2] -= .023*i
                self.assertIsNone(sustained_step(clean))
        # Two missed fixes separated by a single detection.
        mixed = trace()
        mixed[-3][4] = mixed[-1][4] = 0
        self.assertEqual(refine_motion(mixed), NO_MOTION)

    def test_refuse_damaged_inputs(self):
        for bad in (float("nan"), -200, 300):
            rows = trace()
            rows[5][4] = bad
            with self.assertRaises(ValueError):
                refine_motion(rows)
        with self.assertRaises(ValueError):
            refine_motion([])


class Sink:
    def __init__(self):
        self.data = b""

    def write(self, response):
        self.data += response

    async def drain(self):
        return None


class ProtocolTest(unittest.IsolatedAsyncioTestCase):
    async def test_old_and_current_clients(self):
        for version in (1, 2, 3):
            stream = asyncio.StreamReader()
            writer = Sink()
            rows = trace()
            for row in rows[-3:]:
                row[2] += .068
            magic = ("ARP"+str(version)).encode()
            stream.feed_data(HEADER.pack(magic, 4, 17, 350, len(rows)) +
                             b"".join(SAMPLE.pack(*row) for row in rows))
            stream.feed_eof()
            with self.assertRaises(asyncio.IncompleteReadError):
                await service.requests(stream, writer)
            result = (RESULT if version == 1 else MOTION_RESULT).unpack(writer.data)
            self.assertEqual(result[:4], (b"ARR"+magic[-1:], 4, 17, 350))
            expected = (refine_motion if version == 3 else estimate_motion)(rows)
            for x, y in zip(expected, result[4:-1]):
                self.assertAlmostEqual(x, y, places=5)
