"""Use the same solver over a local binary stream during regression tests."""
import sys
import os
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "server"))
from refine import HEADER, MOTION_RESULT, SAMPLE, estimate_motion, refine_motion  # noqa: E402

stream = sys.stdin.buffer
while packet := stream.read(HEADER.size):
    magic, epoch, seq, stamp, count = HEADER.unpack(packet)
    if magic not in (b'ARP2', b'ARP3'):
        raise ValueError("protocol")
    body = stream.read(count * SAMPLE.size)
    solver = refine_motion if magic == b'ARP3' and os.environ.get("ARPET_BASELINE") != "1" else estimate_motion
    fit = solver(list(SAMPLE.iter_unpack(body)))
    sys.stdout.buffer.write(MOTION_RESULT.pack(b'ARR'+magic[-1:], epoch, seq, stamp, *fit, 0))
    sys.stdout.buffer.flush()
