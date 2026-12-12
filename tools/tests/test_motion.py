"""Relecture des expositions du suivi Lite, sans images ni données privées."""
from collections import Counter
import math
from pathlib import Path
import runpy
import unittest

motion = runpy.run_path(str(Path(__file__).resolve().parents[1]/"check-motion.py"))
collect = motion["collect"]
MS = 1_000_000


def pose(t):
    angle = t/1000-1
    s, c = math.sin(angle), math.cos(angle)
    return "lite.rotation", {"sensorNs": t*MS, "deviceToEnu": [c, 0, s, 0, 1, 0, -s, 0, c]}


def sample(*extra, common=True, exposure=20):
    entries = [("session.start", {"versionName": "0.9.7-dev", "versionCode": 18}),
               ("lite.optics", {"realtime": common}),
               ("video.start", {"file": "test", "startMs": 150}),
               pose(980), pose(1000), pose(1020),
               ("lite.capture", {"stampNs": 980*MS, "iso": 800, "exposureNs": exposure*MS}),
               *extra, ("video.stop", {"file": "test"}),
               ("video.result", {"file": "test", "bytes": 100, "saved": True, "snapshot": True})]
    return [dict(event=n, data=d, elapsedMs=i*100, seq=i, dropped=0)
            for i, (n, d) in enumerate(entries, 1)]


def image(t=1000, distinct=True, **extra):
    return "lite.image", {"captureNs": t*MS, "stampNs": (t-20)*MS, "recent": True, "tanY": .68,
                          "distinct": distinct, **extra}


class MotionTest(unittest.TestCase):
    def test_interpolation_and_snapshot(self):
        warnings = Counter()
        out = collect(sample(image(), image(distinct=False), ("lite.analysis", {
            "captureNs": 1000*MS, "accepted": True})), warnings)
        self.assertFalse(warnings)
        self.assertEqual(out[:2], (("0.9.7-dev", 18), 1))
        value, = out[2]
        self.assertAlmostEqual(value.smear, 32, delta=.01)
        self.assertAlmostEqual(value.time, .65)
        self.assertTrue(value.solved)
        self.assertFalse(value.measured)
        self.assertEqual((value.exposure, value.iso), (20, 800))

    def test_missing_and_disjoint_clocks(self):
        for rows in (sample(image(994)), sample(image(), common=False), sample(image(), exposure=-1)):
            value, = collect(rows, Counter())[2]
            self.assertIsNone(value.smear)
        warnings = Counter()
        collect(sample(image(), ("lite.analysis", {"captureNs": 1111*MS})), warnings)
        self.assertEqual(warnings["analyses sans image"], 1)

    def test_overlap_rays_go_below_the_horizon(self):
        same = ([1, 0, 0, 0, 0, 0, 1, 0, 0, -1, 0], 3, 1.5)
        turned = ([1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1], 3, 1.5)
        self.assertEqual(motion["overlap"](same, same), 1)
        self.assertEqual(motion["overlap"](same, turned), 0)
        self.assertIsNone(motion["overlap"](turned, None))

    def test_use_value_seen_by_phone_and_unique_earliest_image(self):
        values = collect(sample(image(smearPx2176=7, scan=True), image(smearPx2176=60)), Counter(), 0)[2]
        value, = values
        self.assertTrue(value.measured and value.active)
        self.assertEqual(value.smear, 7)
        with self.assertRaises(ValueError):
            collect(sample(image()), Counter(), 2)
