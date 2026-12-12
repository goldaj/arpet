"""Use the same solver over a local binary stream during regression tests."""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "server"))
from refine import HEADER, MOTION_RESULT, SAMPLE, estimate_motion  # noqa: E402

stream = sys.stdin.buffer
while packet := stream.read(HEADER.size):
    magic, epoch, seq, stamp, count = HEADER.unpack(packet)
    if magic != b'ARP2':
        raise ValueError("protocol")
    body = stream.read(count * SAMPLE.size)
    fit = estimate_motion(list(SAMPLE.iter_unpack(body)))
    sys.stdout.buffer.write(MOTION_RESULT.pack(b'ARR2', epoch, seq, stamp, *fit, 0))
    sys.stdout.buffer.flush()
