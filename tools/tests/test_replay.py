"""Relectures hors ligne, données synthétiques sans accès à une session réelle."""
import json
import gzip
from pathlib import Path
import runpy
from tempfile import TemporaryDirectory
import unittest

TOOLS = Path(__file__).resolve().parents[1]
walk = runpy.run_path(str(TOOLS/'replay-walk.py'))['segments']
rise = runpy.run_path(str(TOOLS/'replay-height.py'))['records']
compare = runpy.run_path(str(TOOLS/'compare-walk.py'))
framing = runpy.run_path(str(TOOLS/'replay-framing.py'))['records']


def event(kind, n, **data):
    return json.dumps(dict(event=kind, elapsedMs=n*40, frame=n,
                           frameNs=1_000_000_000+n*40_000_000, data=data)).encode()


class FramingTest(unittest.TestCase):
    def test_only_a_complete_unbroken_placement_attempt(self):
        def candidate(n):
            return [event("lite.image", n, captureNs=n, tanX=.4, tanY=.8),
                    event("lite.pose", n, captureNs=n, camera=[1., 2.], heightM=1.75, view=list(range(16))),
                    event("lite.spawn", n, candidate=[1., 0.], placed=True),
                    event("lite.world", n, centre=[1.2, 1.8]),
                    event("lite.frame", n, free=True, placementReady=True)]
        interrupted = candidate(3)
        interrupted.insert(3, event('lite.stream', 3))
        bad = candidate(4)
        bad[0] = event("lite.image", 4, captureNs=1, tanX=.4, tanY=.8)
        rows = [*candidate(1), event('video.start', 1, startMs=40), *candidate(2),
                *interrupted, *bad, *candidate(5)[1:], *candidate(6)]
        samples = list(framing(rows))
        self.assertEqual([r[0] for r in samples], [.04, .08, .24])
        self.assertEqual([r[1] for r in samples], [0, 0, 1])
        self.assertEqual(samples[0][2:12], [1, 1, 1, 1.75, 1., 2., 1.2, 1.8, .4, .8])
        self.assertTrue(all(len(r) == 28 for r in samples))


def free(n, *, stream=1, session=1, active=True, called=False, spawn=False, free=True):
    yield event("lite.image", n, tanX=.4, tanY=.8)
    yield event("lite.pose", n, captureNs=n*40_000_000, camera=[0., 1.], localCamera=[.25, 1.],
                heightM=1.5, localHeightM=1.4, nominalM=1.6, view=[float(j) for j in range(16)], steps=3)
    if spawn:
        yield event("lite.spawn", n, placed=True)
    yield event("lite.world", n, dt=.04, centre=[0., 0.], roamM=1.75)
    yield event("lite.frame", n, stream=stream, session=session, active=active,
                free=free, pet=[.1, -1.2], called=called)


class WalkReaderTest(unittest.TestCase):
    def test_boundaries(self):
        rows = [*free(1), *free(2), *free(3, spawn=True), *free(4, stream=2), *free(5, session=2, stream=2),
                *free(6, called=True), *free(7), *free(9), event("lite.command", 9), *free(10),
                *free(11, active=False), *free(12), *free(13, free=False), *free(14)]
        read = list(walk(rows))
        self.assertEqual([r[0] for r in read], [1, 1, 2, 3, 4, 5, 6, 7, 8, 9])
        self.assertTrue(all(len(r) == 32 for r in read))
        self.assertEqual(read[0][4:13], [3, 0., 0., .25, 1., 1.4, 1.6, .4, .8])
        self.assertEqual(read[1][-3:], [.1, -1.2, 1.75])

    def test_stale_and_missing_images(self):
        a = list(free(2))
        a[0] = event("lite.image", 1, tanX=.4, tanY=.8)
        b = list(free(3))[1:]
        c = list(free(4))
        c[0] = event("lite.image", 4, tanX=0, tanY=.8)
        d = list(free(5))
        d[2] = event("lite.world", 5, dt=.2, centre=[0, 0])
        self.assertFalse(list(walk([*a, *b, *c, *d])))
        self.assertEqual([r[0] for r in walk([*free(1), event("lite.stream", 1), *free(2)])], [1, 2])

    def test_bad_vector_does_not_shift_the_columns(self):
        broken = list(free(2))
        broken[2] = event("lite.world", 2, dt=.03, centre=[0])
        self.assertEqual([r[0] for r in walk([*free(1), *broken, *free(3)])], [1, 2])

    def test_splits_are_deduplicated_by_launch(self):
        used = set()
        with TemporaryDirectory() as tmp:
            p = Path(tmp)/"test.gz"
            for n in (54, 60):
                rows = [event("session.start", 0, session="A")]
                for i in range(1, n):
                    rows.extend(free(i))
                p.write_bytes(gzip.compress(b"\n".join(rows)))
                if n == 54:
                    self.assertTrue(compare["launch"](p, used))
                else:
                    with self.assertRaises(ValueError):
                        compare["launch"](p, used)

    def test_percentages_use_time_and_counts_sum(self):
        a = dict(time=10., replayCentre=64., replayFull=60., segments=2, near=.3, pausedNear=.3,
                 overlap=0., newOverlap=0., far=0., speed=2.1, absentLongest=1.6)
        b = dict(a, time=30., replayCentre=32., replayFull=20., absentLongest=8.9)
        result = compare['aggregate']([a, b])
        self.assertEqual(result['replayCentre'], 40)
        self.assertEqual(result['replayFull'], 30)
        self.assertEqual(result['near'], .6)
        self.assertEqual(result['segments'], 4)
        self.assertEqual(result['absentLongest'], 8.9)


class HeightReaderTest(unittest.TestCase):
    def test_match_only_identical_exposures_and_clocks(self):
        a, b = 1_000_000_000, 1_040_000_000
        rows = [event("video.start", 1, startMs=35),
                event("lite.pose", 2, localHeightM=1.4, heightM=1.5),
                event("lite.accel", 2, sensorNs=a, verticalMs2=9.8),
                event("lite.foregroundMotion", 3, captureNs=b, fromNs=a, source="inertia",
                      heightRatio=.96, ageNs=50_000_000),
                event("lite.direct", 3, captureNs=b, referenceNs=a, heightRatio=1.01, bins=7,
                      samples=140, correlation=.95, error=.05),
                event("lite.rapid", 4, originNs=a, endNs=b),
                event("lite.reset", 5), event("lite.direct", 6, captureNs=b, referenceNs=a, heightRatio=.99)]
        self.assertEqual(list(rise(rows)), [
            ['a', a, 9.8], ['d', 85, a, b, 1.4, .96, 1.01, 1, 1, 50_000_000],
            ['p', 125, a, b], ['r'], ['x']])
        rows[3] = event("lite.foregroundMotion", 3, captureNs=b-1, source="inertia", heightRatio=.8)
        self.assertEqual(list(rise(rows))[1], ['d', 85, a, b, 1.4, 1.01, 1.01, 0, 0, 0])

    def test_do_not_align_a_long_baseline_with_a_substitute(self):
        rows = [event("lite.pose", 1, heightM=1.2),
                event("lite.foregroundMotion", 2, captureNs=140_000_000, fromNs=100_000_000,
                      heightRatio=.995, source="plane"),
                event("lite.direct", 2, captureNs=140_000_000, referenceNs=70_000_000,
                      bins=6, samples=140, correlation=.99, error=.05, heightRatio=.93)]
        self.assertEqual(list(rise(rows))[0][5:9], [.995, 0, 1, 0])


if __name__ == '__main__':
    unittest.main()
