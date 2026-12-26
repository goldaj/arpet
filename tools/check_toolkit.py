"""Offline comparisons on synthetic inputs. No capture, installation or training."""
import runpy
from types import ModuleType

import json
import os
from pathlib import Path
import subprocess
import sys
import unittest

PIN = "523e0e49f1f8b31658f267d4bbf9733318e4a02c"
ROOT = Path(__file__).resolve().parents[1]
TOOLKIT = os.environ.get("AGENT_TOOLKIT_DIR")


def blob(path):
    return subprocess.check_output(
        ["git", "--no-replace-objects", "-C", TOOLKIT, "cat-file", "blob", PIN + ":" + path],
        env={**os.environ, "GIT_ALLOW_PROTOCOL": "", "GIT_NO_LAZY_FETCH": "1"},
    )


def entry(capability, path):
    catalog = json.loads(blob("catalog/capabilities.json"))
    if not any(item["id"] == capability and item["status"] == "available"
               and path in item["entrypoints"] for item in catalog["capabilities"]):
        raise ValueError(f"Missing pinned entry: {capability}")
    return blob(path)


def module(capability, path):
    shared = ModuleType(Path(path).stem)
    exec(compile(entry(capability, path), path, "exec"), shared.__dict__)
    return shared


def local(filename):
    return runpy.run_path(str(ROOT / "tools" / filename))


@unittest.skipUnless(TOOLKIT, "local toolkit needed")
class Comparisons(unittest.TestCase):
    def test_metadata(self):
        checker = module("mobile-apk-release-qa", "tools/mobile-qa/android/apk_release_check.py")
        metadata = local("check-package.py")["metadata"]
        for code in (1, 23, 99):
            signing = "Signer #1 certificate SHA-256 digest: " + "a" * 64
            info = f"package: name='fr.arpet.app' versionCode='{code}' versionName='1.0'"
            metadata.__globals__["command"] = lambda folder, tool, *args: signing if tool == "apksigner" else info
            current = checker.parse_metadata(signing, info, "fr.arpet.app")
            self.assertEqual(metadata(None, None)[:3], (current["signer"], current["code"], current["version"]))

    def test_pose_delay(self):
        checker = module("ar-pose-delay", "tools/data-measurement/ar/pose_delay.py")
        measure = local("check-delay.py")["measure"]
        poses = [(i * 100_000_000, i // 4, (i / 100, 0, 0), (0, 0, 1)) for i in range(10)]
        for delay in (1, 100, 145, 300, 600):
            self.assertEqual(measure(poses, delay), checker.measure(poses, delay))

    def test_motion(self):
        checker = module("ar-optical-metrics", "tools/data-measurement/ar/optical_metrics.py")
        native = local("check-motion.py")
        a = ([1, 0, 0, 0, 0, 0, 1, 0, 0, -1, 0], 1, 1)
        b = ([1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1], 1, 1)
        for previous, current in [(a, a), (a, b), (None, a)]:
            self.assertEqual(native["overlap"](previous, current), checker.overlap(previous, current))
        rotation = {0: [0, 0, 1], 32_000_000: [1, 0, 0]}
        for middle in (0, 16_000_000, 32_000_000):
            args = ((10_000_000, 100), rotation, sorted(rotation), middle, 1)
            self.assertEqual(native["calculate"](*args), checker.calculate(*args))

    def test_stored_scores(self):
        checker = module("ai-binary-probability-scores", "tools/ai/forecast-evaluation/binary_scores.py")
        performance = local("train-forecast.py")["performance"]
        for pairs in [[(.1, 0), (.9, 1)], [(.9, 0), (.1, 1)], [(.4, 0), (.4, 1)],
                      [(.1, 0), (.3, 1), (.2, 0), (.3, 0)], [(.3, 0)], [(.2, 1)]]:
            score, auc = performance(pairs, lambda x: x)
            result = checker.binary_scores(pairs)
            self.assertEqual(result["brier"], score)
            if len({label for _, label in pairs}) == 1:
                self.assertEqual(auc, 0)
                self.assertIsNone(result["roc_auc"])
            else:
                self.assertEqual(result["roc_auc"], auc)
        with self.assertRaises(ValueError):
            checker.binary_scores([(1.1, 0)])


if __name__ == "__main__":
    if not TOOLKIT:
        sys.exit("Set AGENT_TOOLKIT_DIR to a trusted local clone")
    unittest.main(verbosity=2)
