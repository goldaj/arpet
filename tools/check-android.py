"""Recette locale de navigation pour un émulateur Android déjà démarré.

python tools/check-android.py --serial emulator-5554 [--adb chemin/vers/adb]
APK unifié installé, écran déverrouillé et émulateur réservé à cet essai.
0 = parcours vérifié, 1 = échec, 2 = contrôle incomplet ou indisponible.
Aucune installation, autorisation, modification de réglage ou capture caméra.
Le résultat ne qualifie ni l'image, ni les capteurs, ni l'ancrage physique.
"""
import argparse
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = "fr.arpet.app"
MENU = ".DashboardActivity"
SIM = ".simulation.SimulationActivity"
LITE = ".lite.LiteActivity"


class Incomplete(Exception):
    pass


def button(tree, label):
    for node in tree.iter("node"):
        names = {node.get(k, "").casefold() for k in ("text", "content-desc")}
        if (node.get("package") != PACKAGE or label.casefold() not in names
                or node.get("enabled") != "true" or node.get("clickable") != "true"):
            continue
        bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
        if bounds:
            x, y, right, bottom = map(int, bounds.groups())
            if right > x and bottom > y:
                return (x + right) // 2, (y + bottom) // 2
    return None


class Emulator:
    def __init__(self, adb, serial):
        if not re.fullmatch(r"emulator-\d+", serial):
            raise Incomplete("Indiquer explicitement un émulateur local de la forme emulator-5554.")
        self.command = [adb, "-H", "127.0.0.1", "-s", serial, "shell"]
        if not any(self.shell("getprop", key) == "1" for key in ("ro.kernel.qemu", "ro.boot.qemu")):
            raise Incomplete("Cible non reconnue comme émulateur Android.")
        if self.shell("settings", "get", "secure", "touch_exploration_enabled") == "1":
            raise Incomplete("Exploration tactile active. Vérifier la navigation avec TalkBack manuellement.")
        if not self.shell("pm", "path", PACKAGE).startswith("package:"):
            raise Incomplete("APK AR Pet absent.")

    def shell(self, *args):
        result = subprocess.run(self.command + list(args), timeout=25, capture_output=True,
                                stdin=subprocess.DEVNULL, check=True)
        return result.stdout.decode("utf-8", errors="replace").strip()

    def focused(self, activity):
        windows = self.shell("dumpsys", "window")
        focus = next((line for line in windows.splitlines() if "mCurrentFocus=" in line), "")
        return any(PACKAGE + "/" + prefix + activity in focus for prefix in ("", PACKAGE))

    def screen(self, activity):
        for _ in range(12):
            if self.focused(activity):
                break
            time.sleep(.4)
        else:
            raise RuntimeError("Écran attendu absent ou recouvert par une boîte de dialogue " + activity)
        # A forced pseudo-terminal keeps the XML in memory, even on a headless host.
        data = self.shell("-tt", "uiautomator", "dump", "/dev/tty")
        xml = re.search(r"<hierarchy\b.*?</hierarchy>", data, re.DOTALL)
        if not xml:
            if "idle state" in data and activity != MENU and self.focused(activity):
                # Live counters can prevent UIAutomator from observing one second of idle time.
                return None
            raise Incomplete("Hiérarchie UIAutomator indisponible.")
        tree = ET.fromstring(xml.group())
        if not any(n.get("package") == PACKAGE for n in tree.iter("node")):
            raise Incomplete("Une fenêtre étrangère a recouvert AR Pet.")
        return tree

    def tap(self, activity, point):
        if not self.focused(activity):
            raise Incomplete("Changement de fenêtre avant le toucher.")
        self.shell("input", "tap", *map(str, point))

    def lite_available(self):
        user = self.shell("am", "get-current-user")
        sections = re.split(r"(?m)^\s*User (\d+):", self.shell("dumpsys", "package", PACKAGE))
        grants = "\n".join(rows for key, rows in zip(sections[1::2], sections[2::2]) if key == user)
        if "android.permission.CAMERA: granted=true" not in grants:
            return "caméra non autorisée ou autorisation inconnue"
        features = self.shell("pm", "list", "features")
        if ("android.hardware.sensor.stepdetector" in features
                and int(self.shell("getprop", "ro.build.version.sdk")) >= 29
                and "android.permission.ACTIVITY_RECOGNITION: granted=true" not in grants):
            return "dialogue d’autorisation des pas possible"
        return None

    def menu_target(self, label):
        tree = self.screen(MENU)
        point = button(tree, label)
        if point:
            return point
        # The illustrated home page scrolls on small displays. Confine swipes
        # to its own scroll view, including when returning from Simulation.
        box = next((node.get("bounds") for node in tree.iter("node")
                    if node.get("package") == PACKAGE and node.get("class") == "android.widget.ScrollView"), None)
        if not box:
            return None
        left, top, right, bottom = map(int, re.findall(r"\d+", box))
        x = left + (right-left) // 2
        y1, y2 = top + (bottom-top)//4, bottom - (bottom-top)//4
        for start, end in [(y1, y2), (y1, y2), (y2, y1), (y2, y1), (y2, y1)]:
            if not self.focused(MENU):
                raise Incomplete("La page d’accueil a perdu le premier plan.")
            self.shell("input", "swipe", str(x), str(start), str(x), str(end), "445")
            time.sleep(.65)
            point = button(self.screen(MENU), label)
            if point:
                return point
        return None

    def clear_view(self, tree):
        point = button(tree, "Dégager la vue")
        if not point:
            raise RuntimeError("Commande de vue dégagée introuvable.")
        self.tap(LITE, point)
        time.sleep(.45)
        clear = self.screen(LITE)
        if clear is None:
            raise Incomplete("Vue dégagée non observée.")
        if (button(clear, "Menu") or button(clear, "Réglages")
                or not button(clear, "Rétablir les commandes")
                or not button(clear, "Enregistrer l’écran sans son")):
            raise RuntimeError("Commandes inattendues en vue dégagée.")
        if not self.focused(LITE):
            raise Incomplete("Changement de fenêtre en vue dégagée.")
        self.shell("input", "keyevent", "KEYCODE_BACK")
        time.sleep(.45)
        restored = self.screen(LITE)
        if restored is None:
            raise Incomplete("Retour de la vue dégagée non observé.")
        if not all(button(restored, label) for label in ("Menu", "Dégager la vue", "Réglages")):
            raise RuntimeError("Commandes non rétablies après Retour.")
        print("Vue dégagée vérifiée, accès à la vidéo conservé, retour aux commandes.")
        return button(restored, "Menu")

    def visit(self, label, activity):
        point = self.menu_target(label)
        if point is None:
            raise Incomplete("Bouton indisponible ou hors champ " + label)
        self.tap(MENU, point)
        time.sleep(3)  # Let the first rendered frames and counters reach the UI.
        tree = self.screen(activity)
        note = None
        if tree is None:
            # One more chance if a live counter prevented the idle-state check.
            tree = self.screen(activity)
        if tree is None:
            if not self.focused(activity):
                raise RuntimeError("Le mode a quitté le premier plan.")
            self.shell("input", "keyevent", "KEYCODE_BACK")
            note = "activité ouverte, compteurs animés, contenu non vérifié"
        else:
            labels = " ".join(n.get("text", "") for n in tree.iter("node") if n.get("package") == PACKAGE)
            back = button(tree, "Menu")
            if not back:
                raise RuntimeError("Retour Menu introuvable.")
            if activity == SIM and "rendus/s" not in labels:
                note = "cadence du rendu simulation non observée"
            if activity == LITE and not (any(t in labels for t in (
                    "Vise le sol", "Vise un sol", "Sol reconnu", "Suivi rapide", "Suivi actif", "VPS", "Pose estimée",
                    "Emplacement", "Nouvelle session", "Capteurs", "hors champ", "Téléphone immobile · compagnon à"
                    )) or re.search(r"\b\d+ obstacles?\b", labels)):
                note = "état de caméra ou d’orientation non confirmé"
            if activity == LITE and not note:
                back = self.clear_view(tree)
            self.tap(activity, back)
        if not self.menu_target(label):
            raise RuntimeError("Retour au tableau de bord non confirmé.")
        print("Navigation vérifiée", label, "puis retour.")
        if note:
            print("Contrôle partiel", note)
        return note is None


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--serial", required=True)
    args = parser.parse_args()
    emulator = Emulator(args.adb, args.serial)
    emulator.shell("am", "start", "-W", "-n", PACKAGE + "/" + MENU)
    sim = emulator.visit("Simulation", SIM)
    skip = emulator.lite_available()
    if skip:
        print("Lite non testé", skip)
        return 2
    lite = emulator.visit("Ouvrir AR Lite", LITE)
    return 0 if sim and lite else 2


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Incomplete as reason:
        print("Recette incomplète", reason, file=sys.stderr)
        sys.exit(2)
    except RuntimeError as error:
        print("Échec", error, file=sys.stderr)
        sys.exit(1)
    except (OSError, ValueError, ET.ParseError, subprocess.SubprocessError):
        print("Échec de la communication adb ou de la lecture de l’interface.", file=sys.stderr)
        sys.exit(1)
