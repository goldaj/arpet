"""Private TLS endpoint. No filesystem writes, external calls or payload logs."""
import asyncio
import ipaddress
import os
from pathlib import Path
import ssl
import time

from refine import HEADER, MAX_SAMPLES, MIN_SAMPLES, MOTION_RESULT, RESULT, SAMPLE, estimate_motion, refine_motion

MAX_PEERS = 4
PRIVATE = ipaddress.ip_network("100.64.0.0/10")


async def requests(reader, writer):
    previous = 0.
    while True:
        packet = await asyncio.wait_for(reader.readexactly(HEADER.size), 5.)
        magic, epoch, seq, stamp, count = HEADER.unpack(packet)
        if magic not in (b"ARP1", b"ARP2", b"ARP3") or not MIN_SAMPLES <= count <= MAX_SAMPLES:
            return
        data = await asyncio.wait_for(reader.readexactly(SAMPLE.size*count), 1.)
        elapsed = time.monotonic()-previous
        if elapsed < .065:
            await asyncio.sleep(.065-elapsed)
        previous = time.monotonic()
        solver = refine_motion if magic == b"ARP3" else estimate_motion
        fit = solver(list(SAMPLE.iter_unpack(data)))
        usec = int((time.monotonic()-previous)*1e6)
        if magic in (b"ARP2", b"ARP3"):
            writer.write(MOTION_RESULT.pack(b"ARR"+magic[-1:], epoch, seq, stamp, *fit, usec))
        else:
            writer.write(RESULT.pack(b"ARR1", epoch, seq, stamp, *fit[:5], usec))
        await asyncio.wait_for(writer.drain(), 1.)


async def main():
    address = ipaddress.ip_address(os.environ["ARPET_BIND"])
    clients = {ipaddress.ip_address(i) for i in os.environ["ARPET_CLIENTS"].split(",")}
    if address not in PRIVATE or not clients or not all(i in PRIVATE for i in clients):
        raise SystemExit("Private endpoint and clients required")
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    context.minimum_version = ssl.TLSVersion.TLSv1_2
    credentials = Path(os.environ["CREDENTIALS_DIRECTORY"])
    context.load_cert_chain(credentials/"service.crt", credentials/"service.key")
    active = 0

    async def connected(reader, writer):
        nonlocal active
        active += 1
        try:
            peer = ipaddress.ip_address(writer.get_extra_info("peername")[0])
            if peer in clients and active <= MAX_PEERS:
                await requests(reader, writer)
        except (EOFError, OSError, ValueError, TimeoutError):
            pass
        finally:
            active -= 1
            writer.close()

    service = await asyncio.start_server(connected, str(address), 17443, ssl=context,
                                         limit=4096, backlog=5, ssl_handshake_timeout=3.)
    async with service:
        await service.serve_forever()


if __name__ == "__main__":
    asyncio.run(main())
