"""Les mesures de pose du banc ne doivent pas fournir de translation au suivi."""
import io
from pathlib import Path
import runpy
import struct
import unittest

try:
    import numpy as np
except ImportError:
    np = None


@unittest.skipIf(np is None, "Nécessite le banc RGB-D facultatif avec NumPy")
class ImuReplayTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.imu = runpy.run_path(str(Path(__file__).parents[1] / "prepare-imu.py"))

    def rows(self):
        time = 20 + .01*np.arange(320)
        acceleration = np.column_stack((time, np.zeros(len(time)), 9.80665*np.ones(len(time)), np.zeros(len(time))))
        rotation = np.zeros((len(time), 5))
        rotation[:, 0] = time
        rotation[:, 4] = 1
        return time[25:-25:3], acceleration, rotation

    def test_quaternion_signs_are_equivalent(self):
        plain = self.rows()
        changed = self.rows()
        changed[2][::2, 4] *= -1
        changed[2][:, 0] += .004
        expected = self.imu["readings"](plain)[2]
        actual = self.imu["readings"](changed)[2]
        np.testing.assert_allclose(actual, expected)
        np.testing.assert_allclose(np.linalg.det(actual), 1)

    def test_sensor_and_rotation_gaps_are_preserved(self):
        for index in (1, 2):
            rows = list(self.rows())
            rows[index] = np.delete(rows[index], np.s_[110:136], axis=0)
            clock, _, _ = self.imu["readings"](rows)
            self.assertGreater(max(np.diff(clock)), .24)
            self.assertFalse(any(1.86 < t < 2.10 for t in clock))

    def test_no_calibration_from_static_view(self):
        with self.assertRaisesRegex(ValueError, "indéterminé"):
            self.imu["calibration"](self.rows())

    def test_breaks_at_invalid_rotation(self):
        rows = self.rows()
        rows[2][:, 4] = 0
        with self.assertRaisesRegex(ValueError, "Rotation"):
            self.imu["readings"](rows)

    def test_samples_have_camera_axis_convention(self):
        buffer = io.BytesIO()
        count = self.imu["emit"](self.rows(), np.eye(4, 3), buffer)
        self.assertEqual(len(buffer.getvalue()), count * 32)
        stamp, x, y, z = struct.unpack(">q3d", buffer.getvalue()[:32])
        self.assertEqual(stamp, 800000000)
        np.testing.assert_allclose([x, y, z], [0, 0, 9.80665])
