"""Projection du repère sur une caméra verticale synthétique."""
from collections import Counter
from pathlib import Path
import runpy
import unittest


ground = runpy.run_path(str(Path(__file__).resolve().parents[1]/"check-ground.py"))
collect = ground["collect"]


def pose(stamp, x=0, h=1.5):
    return {"captureNs": stamp, "aligned": True, "heightM": h, "localHeightM": h,
            "camera": [x, 0], "localCamera": [0, 0],
            "projection": [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, -1, -1, 0, 0, 0, 0],
            "view": [1, 0, 0, 0, 0, 0, 1, 0, 0, -1, 0, 0, -x, 0, -h, 1]}


def pair(src, dst, dx=-4):
    pts = []
    for x in (20, 45, 70, 95):
        for y in (20, 60, 100):
            pts.extend((x, y, x+dx, y))
    return {"referenceNs": src, "targetNs": dst, "width": 120, "height": 120,
            "accepted": pts, "fusionAccepted": True}


def session(*extra):
    entries = [("session.start", {"startNs": 1000, "versionName": "1.2.3", "versionCode": 22}),
               ("video.start", {"file": "test", "startMs": 50}),
               ("lite.pose", pose(1)), ("lite.pose", pose(2, .10)),
               *extra, ("session.end", {})]
    return [dict(seq=i, elapsedMs=i*100, event=n, dropped=0, data=d)
            for i, (n, d) in enumerate(entries, 1)]


class ReprojectionTest(unittest.TestCase):
    def test_exact_cameras_and_earliest_render(self):
        rows = session(("lite.pose", pose(2, .52)), ("lite.matches", pair(1, 2)))
        version, video, counts, samples = collect(rows, Counter())
        self.assertEqual((version, video, counts["paires comparables"]), (("1.2.3", 22), 1, 1))
        value, = samples
        self.assertAlmostEqual(value.time, .35)
        self.assertAlmostEqual(value.error, 0)
        self.assertAlmostEqual(value.local, 2176/30)
        self.assertTrue(value.changed)
        self.assertAlmostEqual(value.scatter, 0)

    def test_bad_match_and_wrong_shift(self):
        p = pair(1, 2, dx=0)
        p["accepted"][2] += 14
        rows = session(("lite.matches", p))
        value, = collect(rows, Counter(), 0)[3]
        self.assertAlmostEqual(value.time, .4)
        self.assertAlmostEqual(value.error, 2176/30)
        self.assertAlmostEqual(value.local, 0)

    def test_reject_incomplete_or_discontinuous_pairs(self):
        p = pair(1, 2)
        rows = session(("lite.matches", dict(p, accepted=[1, 2, 1, 2]*7)),
                       ("lite.matches", dict(p, fusionAccepted=False)), ("lite.matches", pair(2, 1)),
                       ("lite.matches", pair(1, 3)), ("lite.height", {}), ("lite.matches", p))
        _, _, counts, samples = collect(rows, Counter())
        self.assertFalse(samples)
        self.assertEqual(counts["paires incomplètes"], 1)
        self.assertEqual(counts["poses exactes absentes"], 3)
        self.assertEqual(counts["paires non retenues"], 1)

    def test_without_server_fields(self):
        rows = session(("lite.matches", pair(1, 2)))
        rows[2]["data"].pop("localCamera")
        sample, = collect(rows, Counter())[3]
        self.assertAlmostEqual(sample.error, 0)
        self.assertIsNone(sample.local)
        self.assertFalse(sample.changed)

    def test_paper_and_remote_effects_are_separate(self):
        for dx in (0, .04, .10):
            rows = session(("lite.matches", pair(1, 2)))
            rows[2]["data"].update(remoteAppliedM=[0, 0], remoteAppliedHeightM=0)
            rows[3]["data"].update(remoteAppliedM=[dx, 0], remoteAppliedHeightM=0)
            sample, = collect(rows, Counter())[3]
            self.assertEqual(sample.changed, dx != 0)
            self.assertEqual(sample.paper, dx != .10)
            self.assertAlmostEqual(sample.error, 0)
            self.assertAlmostEqual(sample.assisted, (1-dx/.10)*2176/30)
            self.assertAlmostEqual(sample.local, 2176/30)

    def test_corrupt_effect_is_not_attributed(self):
        rows = session(("lite.matches", pair(1, 2)))
        rows[3]["data"].update(remoteAppliedM=[0, "x"], remoteAppliedHeightM=0)
        sample, = collect(rows, Counter())[3]
        self.assertIsNone(sample.assisted)
        self.assertFalse(sample.changed or sample.paper)
        self.assertAlmostEqual(sample.error, 0)
