import gzip
import json
from pathlib import Path
import runpy
import tempfile
import unittest

trainer = runpy.run_path(str(Path(__file__).resolve().parents[1] / "train-forecast.py"))


def write(root, name, n, token="alpha"):
    path = root / (name + ".jsonl.gz")
    with gzip.open(path, "wt", encoding="utf-8") as out:
        print(json.dumps({"event": "session.start", "utcMs": 5000,
                          "data": {"session": token}}), file=out)
        for i in range(n):
            print(json.dumps({"event": "lite.analysis", "data": {
                "accepted": i % 11 < 6, "inliers": i % 11, "captureNs": 1000000000 + i*120000000,
                "matches": 15, "relative": True,
            }}), file=out)
    return path


class ForecastTests(unittest.TestCase):
    def test_no_session_leak(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            a, b = write(root, "first", 301), write(root, "more", 521)
            other = write(root, "holdout", 231, "beta")
            with self.assertRaises(ValueError):
                trainer["split"]([a], [b])
            training, test = trainer["split"]([a, b], [other])
            self.assertEqual(len(training), 1)
            self.assertEqual(len(training[0].samples), 520)
            weights = trainer["fit"](training)
            self.assertNotIn("alpha", trainer["java"](weights))
            items = test[0].samples
            a = list(trainer["adaptive"](items, weights))
            b = list(trainer["adaptive"]([(x, y if i < 80 else 1-y)
                                          for i, (x, y) in enumerate(items)], weights))
            self.assertEqual([x[-1] for x in a[:81]], [x[-1] for x in b[:81]])
            self.assertNotEqual(a[81][-1], b[81][-1])

    def test_roc_ties(self):
        self.assertEqual(trainer["performance"]([(0, 0), (1, 1)], lambda x: .5), (.25, .5))
        self.assertEqual(trainer["performance"]([(0, 0), (1, 1)], lambda x: x), (0., 1.))
