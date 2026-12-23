from contextlib import redirect_stdout
import csv
import importlib.util
import io
from pathlib import Path
import tempfile
import unittest

TOOL = Path(__file__).resolve().parents[1] / "compare-room.py"
SPEC = importlib.util.spec_from_file_location("compare_room", TOOL)
room = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(room)


def sample(group):
    lines = []
    for _, code, alt, mode in room.cases(group):
        lines.append(f"Room {int(code)//100}/{int(code)//10%10} rapid=true grid=true RMS 4.2cm "
                     "peak 9.0cm height 5.5cm foot P95 32px size 3.5% peakFoot 80px")
        lines.append(f"Furniture {code} shake=true guard=true fixed={str(mode == 'fixe').lower()} "
                     f"visibleP95 22.7px end 1.6px alt={str(alt == 'B').lower()}")
    return "\n".join(lines)


class RoomSeriesTest(unittest.TestCase):
    def test_roundtrip(self):
        rows = {}
        for title in room.GROUPS:
            rows.update(room.parse(title, sample(title)))
        self.assertEqual(len(rows), 88)
        self.assertEqual(rows["flou", "101", "B", "libre"], (4.2, 32, 5.5, 3.5, 22.7, 1.6, 80))
        with tempfile.TemporaryDirectory() as work:
            path = Path(work) / "suite.csv"
            with path.open("w", encoding="utf-8", newline="") as stream:
                room.write_csv(stream, rows)
            self.assertEqual(room.read_csv(path), rows)
            with path.open("a", encoding="utf-8", newline="") as stream:
                csv.writer(stream).writerow((*next(iter(rows)), *next(iter(rows.values()))))
            with self.assertRaises(ValueError):
                room.read_csv(path)

    def test_incomplete_or_different_scene(self):
        text = sample("flou")
        for invalid in ("", text.split("\n", 1)[1], text.rsplit("\n", 1)[0],
                        text.replace("fixed=false", "fixed=true"),
                        text.replace("alt=true", "alt=false"),
                        text.replace("32px", "NaNpx"), text.replace("4.2cm", "4.2px"),
                        text.replace("Room 1/0 ", "Room 1/2 "), text+"\n"+text):
            with self.assertRaises(ValueError):
                room.parse("flou", invalid)

    def test_reference(self):
        folder = room.ROOT / "docs" / "audit"
        a, b = [room.read_csv(folder / f"mesures-rc{v}.csv") for v in (4, 5)]
        expected = {key for name in room.GROUPS for key in room.cases(name)}
        self.assertEqual(set(a), expected)
        self.assertEqual(set(b), expected)
        out = io.StringIO()
        with redirect_stdout(out):
            room.compare(a, b)
        self.assertIn("p95_px · médiane 39 → 29", out.getvalue())
        self.assertIn("602 bruit A · 11 → 29 px", out.getvalue())
        self.assertEqual(out.getvalue().count("p95 en hausse"), 8)
        with self.assertRaises(ValueError):
            room.compare({}, b)
