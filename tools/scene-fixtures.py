"""Télécharge trois images de référence pour l'APK d'instrumentation uniquement.
Sources et crédits sur https://scikit-image.org/docs/stable/api/skimage.data.html
"""
import argparse
import hashlib
from pathlib import Path
import urllib.request

IMAGES = {
    "astronaut": "88431cd9653ccd539741b555fb0a46b61558b301d4110412b5bc28b5e3ea6cb5",  # NASA
    "chelsea": "596aa1e7cb875eb79f437e310381d26b338a81c2da23439704a73c4651e8c4bb",  # S. van der Walt, CC0
    "camera": "b0793d2adda0fa6ae899c03989482bff9a42d3d5690fc7e3648f2795d730c23a",  # L. Varshney, CC0
}
if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("directory", type=Path)
    folder = cli.parse_args().directory.resolve()
    folder.mkdir(parents=True, exist_ok=True)
    for name, digest in IMAGES.items():
        path = folder / (name + ".png")
        if path.is_file() and hashlib.sha256(path.read_bytes()).hexdigest() == digest:
            continue
        base = "https://raw.githubusercontent.com/scikit-image/scikit-image/v0.24.0/skimage/data/"
        with urllib.request.urlopen(base + path.name, timeout=30) as f:
            data = f.read(2_000_000)
        if hashlib.sha256(data).hexdigest() != digest:
            raise SystemExit(f"Empreinte invalide {name}")
        path.write_bytes(data)
        print(name, len(data))
