"""Lecture de sessions synthétiques, sans appareil ni données de capture."""
from argparse import ArgumentParser, Namespace
from contextlib import redirect_stdout
import gzip
import io
import json
from pathlib import Path
import runpy
from tempfile import TemporaryDirectory
import unittest


reader = runpy.run_path(str(Path(__file__).resolve().parents[1]/"read-session.py"))
VERSION = {"versionName": "2.3.4-dev", "versionCode": 2**32+7}
KEY = "v2.3.4-dev-c4294967303-20000101-000000-000-123abc"


def event(seq, name, data, **extra):
    return dict(seq=seq, elapsedMs=50*seq, event=name, data=data, dropped=0, **extra)


def member(*rows):
    return gzip.compress("".join(json.dumps(row)+"\n" for row in rows).encode())


class SessionVersionTest(unittest.TestCase):
    def report(self, stream, filename="session.gz", video=None):
        with TemporaryDirectory() as directory:
            path = Path(directory)/filename
            path.write_bytes(stream)
            output = io.StringIO()
            args = Namespace(path=path, at=None, window=1, video=video, svg=None)
            with redirect_stdout(output):
                reader["analyse"](args, ArgumentParser())
            text = output.getvalue()
            self.assertNotIn(KEY, text)
            return text

    def setUp(self):
        filename = "ARPet-"+KEY+"-100.mp4"
        self.first = member(event(1, "session.start", dict(VERSION, version="2.3.4-dev", session=KEY)))
        self.last = member(event(2, "video.start", {"file": filename, "startMs": 100}, apk=VERSION),
                           event(3, "video.result", {"file": filename, "saved": True, "bytes": 1}),
                           event(4, "session.end", {}))

    def test_installed_version_once_and_video_link(self):
        text = self.report(self.first+self.last, video=1)
        self.assertIn("versionName 2.3.4-dev · versionCode 4294967303 · session.start", text)
        self.assertEqual(text.count("versionName"), 1)
        self.assertIn("enregistrée", text)
        self.assertIn("trous de seq 0", text)
        self.assertNotIn("Lecture partielle", text)

    def test_delay_uses_continuous_segments_and_time_tolerance(self):
        delay = runpy.run_path(str(Path(__file__).resolve().parents[1]/"check-delay.py"))
        poses = [(0, 0, (0, 1, 0), (0, 0, 1)), (300_000_000, 0, (.25, 1, 0), (1, 0, 0)),
                 (600_000_000, 1, (5, 1, 0), (1, 0, 0)), (960_000_000, 1, (6, 1, 0), (1, 0, 0))]
        self.assertEqual(delay["measure"](poses, 300), ([25.0], [90.0]))

    def test_new_lite_counters(self):
        text = self.report(self.first+member(
            event(2, "lite.spawn", {"placed": True, "adjusted": True}),
            event(3, "lite.frame", {"offscreen": True, "behind": True}, frame=1),
            event(4, "lite.analysis", {"latePairNs": 321, "accepted": True, "relative": True}),
            event(5, "lite.analysis", {"latePairNs": -1, "accepted": True, "relative": True}),
            event(6, "session.end", {})))
        for key in ("centre hors champ", "centre derrière", "placement décalé",
                    "tentatives après retard", "paires retenues après retard"):
            self.assertIn(key+" ×1", text)

    def test_snapshot_matches_last_recording_only(self):
        rows = []
        for i in range(2):
            name = f"clip{i}.mp4"
            rows.extend([event(2+3*i, "video.start", {"file": name}),
                         event(3+3*i, "video.stop", {"file": name}),
                         event(4+3*i, "video.result", {"file": name, "bytes": 11, "saved": True,
                                                     "snapshot": True})])
        text = self.report(self.first+member(*rows))
        self.assertIn("Export de la vidéo 2", text)
        self.assertIn("Origine des temps · video.start 2", text)
        self.assertNotIn("session.end absent", text)
        continued = self.first+member(*rows, event(8, "app.resume", {}))
        self.assertIn("session.end absent", self.report(continued))
        self.assertNotIn("Export de la vidéo", self.report(continued+member(event(9, "session.end", {}))))
        self.assertIn("session.end absent", self.report(self.first+member(*rows[:-1])))

    def test_legacy(self):
        text = self.report(member(event(1, "session.start", {"version": "0.1-dev"}), event(2, "session.end", {})))
        self.assertIn("versionName 0.1-dev · versionCode inconnu", text)

    def test_missing_first_block_or_partial_header(self):
        for prefix in (b"", self.first[15:], b"\x00"*65535, b"\x00\x1f\x8b\x08broken"):
            with self.subTest(prefix_length=len(prefix)):
                text = self.report(prefix+self.last, video=1)
                self.assertIn("versionName 2.3.4-dev · versionCode 4294967303 · bloc gzip", text)
                self.assertIn("session.start absent", text)
                self.assertIn("trous de seq 1", text)
                self.assertIn("enregistrée", text)

    def test_filename_fallback_is_unverified(self):
        text = self.report(member(event(4, "session.end", {})), "ARPet-"+KEY+".jsonl.gz")
        self.assertIn("versionCode 4294967303 · nom du fichier, non vérifié", text)
        self.assertIn("APK · version inconnue", self.report(member(event(4, "session.end", {}))))

    def test_conflict_and_invalid_fields(self):
        data = {"versionName": "4.5", "versionCode": 15}
        text = self.report(self.first+member(event(2, "session.end", {}, apk=data)))
        self.assertIn("versions APK contradictoires", text)
        self.assertIn("4294967303 · session.start", text)
        self.assertEqual((None, None), reader["apk_version"]({"version": "a\nb", "versionCode": True}))


if __name__ == "__main__":
    unittest.main()
