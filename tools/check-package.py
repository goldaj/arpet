"""Contrôle un APK unifié et, pour une mise à jour privée, son prédécesseur.

Le chemin de la configuration et le certificat ne sont jamais imprimés.
À lancer avec les build-tools 35.0.0 et le JDK 17.
"""
import argparse
import hashlib
import ipaddress
import os
from pathlib import Path
import re
import subprocess
import sys
import zipfile
import zlib


ROOT = Path(__file__).resolve().parents[1]


def verify(ok, message):
    if not ok:
        raise ValueError(message)


def command(folder, tool, *args):
    suffix = (".bat" if tool == "apksigner" else ".exe") if os.name == "nt" else ""
    result = subprocess.run([folder/(tool+suffix), *args], capture_output=True, timeout=100)
    verify(result.returncode == 0, "Contrôle Android en échec avec "+tool)
    return result.stdout.decode("utf8", errors="replace")


def metadata(folder, path):
    signing = command(folder, "apksigner", "verify", "--print-certs", path)
    signers = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]{64})", signing, re.M)
    verify(len(signers) == 1, "Signataire non vérifié")
    info = command(folder, "aapt", "dump", "badging", path)
    match = re.search(r"^package: name='fr\.arpet\.app' versionCode='(\d+)' versionName='([^']+)'", info, re.M)
    verify(match, "Paquet ou version incorrects")
    return signers[0], int(match[1]), match[2], info


def check(args):
    verify(bool(args.previous) == bool(args.pose_config),
           "Indiquer ensemble l’ancien APK et la configuration pour la mise à jour privée")
    signed, code, version, properties = metadata(args.tools, args.apk)
    gradle = (ROOT/"app"/"build.gradle").read_text(encoding="utf8")
    verify(re.search(rf"(?m)^\s*versionCode\s+{code}\s*$", gradle)
           and re.search(rf"(?m)^\s*versionName\s+'{re.escape(version)}'\s*$", gradle),
           "APK d’une autre version que le dépôt")
    command(args.tools, "zipalign", "-c", "-P", "16", "4", args.apk)
    verify(re.findall(r"^launchable-activity: name='([^']+)'", properties, re.M)
           == ["fr.arpet.app.DashboardActivity"], "Lanceur ou quantité de lanceurs incorrects")
    verify("uses-feature: name='android.hardware.camera.ar'" not in properties, "ARCore obligatoire")
    verify("android.permission.INTERNET" in properties and "android.permission.RECORD_AUDIO" not in properties,
           "Autorisations incohérentes")
    manifest = command(args.tools, "aapt", "dump", "xmltree", args.apk, "AndroidManifest.xml")
    for mode in ("MainActivity", "lite.LiteActivity", "simulation.SimulationActivity",
                 "ScreenRecordingService", "GardenWidget"):
        verify(f'"fr.arpet.app.{mode}"' in manifest, "Composant manquant "+mode)
    verify("android.appwidget.action.APPWIDGET_UPDATE" in manifest and "android.appwidget.provider" in manifest,
           "Déclaration du widget incomplète")
    verify(re.search(r'com\.google\.ar\.core".{0,180}\s+[^\n]*"optional"', manifest), "ARCore facultatif non confirmé")
    with zipfile.ZipFile(args.apk) as archive:
        verify(archive.testzip() is None, "Archive endommagée")
        verify(not any(p.lower().endswith((".apd", ".apm", ".jsonl", ".jsonl.gz", ".tgz", ".mp4")) or
                       p in ("assets/astronaut.jpg", "assets/chelsea.jpg", "assets/camera.jpg", "assets/chair.jpg",
                             "assets/astronaut.png", "assets/chelsea.png", "assets/camera.png")
                       for p in archive.namelist()), "Données de test présentes dans le paquet principal")
        visits = "assets/visit.bin" in archive.namelist()
        models = "assets/initial.learn" in archive.namelist()
        verify(args.previous or not (visits or models), "Données privées dans le paquet standard")
        if args.learning:
            verify(models and archive.read("assets/initial.learn") == args.learning.read_bytes(),
                   "Agrégat d’apprentissage absent ou différent")
        if models:
            seed = archive.read("assets/initial.learn")
            verify(len(seed) == 560 and seed[:4] == b"APL1" and
                   zlib.crc32(seed[:-4]) == int.from_bytes(seed[-4:], 'big'),
                   "Agrégat d’apprentissage invalide")
        if args.visit:
            verify(visits and archive.read("assets/visit.bin") == args.visit.read_bytes(),
                   "Récupération chiffrée absente ou différente")
        verify(any("arcore_sdk" in p for p in archive.namelist()), "Bibliothèque ARCore absente")
        verify("assets/scene.tflite" in archive.namelist() and
               hashlib.sha256(archive.read("assets/scene.tflite")).hexdigest() ==
               "ff36e24d40547fe9e645e2f4e8745d1876d6e38b332d39a82f0bf0f5d1d561b3",
               "Modèle de segmentation absent ou modifié")
        verify({"assets/Apache-2.0.txt", "assets/NOTICE.txt"}.issubset(archive.namelist()),
               "Licences du modèle absentes")
        for arch in ("arm64-v8a", "armeabi-v7a", "x86_64"):
            verify(f"lib/{arch}/libtensorflowlite_jni.so" in archive.namelist(), "LiteRT absent pour " + arch)
        if args.previous:
            old_signer, old_code, _, _ = metadata(args.tools, args.previous)
            verify(signed == old_signer and old_code < code, "Signataire modifié ou code non incrémenté")
            verify("application-debuggable" not in properties, "Paquet privé débogable")
            config = dict(row.strip().split("=", 1) for row in args.pose_config.read_text("ascii").splitlines()
                          if row.startswith(("address=", "certificate=")))
            verify(re.fullmatch(r"[A-Za-z0-9+/=]{200,4096}", config.get("certificate", "")),
                   "Certificat public absent")
            try:
                allowed = ipaddress.ip_address(config.get("address", "")) in ipaddress.ip_network("100.64.0.0/10")
            except ValueError:
                allowed = False
            verify(allowed, "Adresse du service hors du réseau privé")
            dex = [archive.read(f) for f in archive.namelist() if re.fullmatch(r"classes\d*\.dex", f)]
            verify(all(any(v.encode("ascii") in d for d in dex) for v in config.values()),
                   "Configuration privée différente du paquet")
            print("Mise à jour privée · même signataire · code croissant · configuration intégrée · non débogable")
    print("AR Pet", version, "· code", code, "· lanceur unique · trois modes · signature et alignement vérifiés")
    print(args.apk.stat().st_size, "octets · SHA-256", hashlib.sha256(args.apk.read_bytes()).hexdigest())


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("apk", type=Path)
    p.add_argument("--tools", type=Path, default=Path(os.environ.get("ANDROID_HOME", "."))/"build-tools"/"35.0.0")
    p.add_argument("--previous", type=Path)
    p.add_argument("--pose-config", type=Path)
    p.add_argument("--learning", type=Path)
    p.add_argument("--visit", type=Path)
    try:
        check(p.parse_args())
    except (OSError, zipfile.BadZipFile, subprocess.SubprocessError, UnicodeError):
        sys.exit("Lecture ou exécution impossible. Vérifier les chemins et le SDK.")
    except ValueError as exc:
        sys.exit(str(exc))
