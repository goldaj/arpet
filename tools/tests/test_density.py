"""Timing belongs to a capture, observations to a batch, and unique vertices to a plan."""
from pathlib import Path
import runpy
import unittest


assess = runpy.run_path(str(Path(__file__).resolve().parents[1] / 'check-space.py'))['assess']


class DensityReport(unittest.TestCase):
    def test_secondary_progress_is_not_another_live_measurement(self):
        primary = dict(captureNs=12, measured=True, depthNs=4_000_000, tested=98, points=21, checked=7)
        rows = [
            (12, 'lite.spatial', primary),
            (40, 'lite.spatial', primary),  # same exposure with a late segmentation
            (50, 'lite.room3d', dict(captureNs=12, rays=5, _ageNs=48_000_000)),
            (80, 'lite.room3d', dict(captureNs=13, rays=0)),
            (81, 'lite.room3d', dict(captureNs=14, rays=0)),
            (90, 'lite.roomLater', dict(captureNs=13, points=9, stored=True, ageNs=65_000_000)),
            (95, 'lite.roomLater', dict(captureNs=14, points=1, stored=False)),
            (100, 'lite.roomDisplay', dict(uniqueCells=4, fineSamples=2, laterPoints=1)),
            (1000, 'lite.room3d', dict(captureNs=15, rays=50)),
        ]
        result = assess(rows, 0, 1000)
        self.assertEqual((1, 98, 21, 7), tuple(result[k] for k in ('mesures', 'patches_testés', 'candidats', 'confirmés')))
        room = result['carte']
        self.assertEqual(4, room['profondeur_ms']['p50'])
        self.assertEqual(48, room['écriture_utile_ms']['p50'])
        self.assertEqual(65, room['différé_ms']['p50'])
        self.assertEqual(5, room['rayons_par_s'])
        self.assertEqual(9, room['rayons_différés_par_s'])
        self.assertEqual(1, room['vues_vides_récupérées'])
        self.assertEqual(4, room['dernier_aperçu_uniqueCells'])
        self.assertNotIn('intervalle_utile_ms', room)
