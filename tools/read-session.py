#!/usr/bin/env python3
"""Résume localement un journal AR Pet sans afficher de positions ni d’identifiants.

python tools/read-session.py journal.jsonl.gz
python tools/read-session.py journal.jsonl.gz --at 12.5 --window 1
python tools/read-session.py journal.jsonl.gz --at 12.5 --svg reperes.svg

Par défaut, le premier enregistrement confirmé sert d’origine. Si le journal
est incomplet, une prise au résultat inconnu peut servir de repli.
Les numéros de --video incluent les échecs. Les temps proviennent du journal.
Les déplacements sont ceux du rendu. Ils ne mesurent pas la dérive physique.
"""
import argparse
from array import array
from collections import Counter, defaultdict
import gzip
import json
import math
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET
import zlib


def seek_member(raw, warnings):
    """Un transfert amputé au début peut encore contenir des blocs complets."""
    magic = b"\x1f\x8b\x08"
    if raw.peek(3).startswith(magic):
        return
    warnings["début gzip manquant"] += 1
    while True:
        part = raw.read(65536)
        if len(part) < 3:
            return
        i = part.find(magic)
        if i < 0:
            raw.seek(-2, 1)
            continue
        position = raw.tell()-len(part)+i
        raw.seek(position)
        try:
            with gzip.GzipFile(fileobj=raw) as member:
                member.read(1)
            raw.seek(position)
            return
        except (EOFError, gzip.BadGzipFile, zlib.error):
            raw.seek(position+1)


def events(path, warnings):
    """GzipFile enchaîne les membres. Garder les lignes lues avant une coupure."""
    try:
        with open(path, "rb") as raw:
            seek_member(raw, warnings)
            yield from read_members(raw, warnings)
    except (EOFError, gzip.BadGzipFile, zlib.error):
        warnings["gzip tronqué ou endommagé"] += 1


def read_members(raw, warnings):
    with gzip.GzipFile(fileobj=raw) as stream:
        for line in stream:
            try:
                row = json.loads(line)
                if (not isinstance(row, dict) or not isinstance(row.get("data"), dict)
                        or not isinstance(row.get("event"), str)
                        or not all(isinstance(row.get(k), int) for k in ("elapsedMs", "seq", "dropped"))
                        or (row["event"].endswith(".frame") and not isinstance(row.get("frame"), int))):
                    raise ValueError
                yield row
            except ValueError:
                warnings["lignes illisibles"] += 1


def apk_version(data):
    """Ancien champ version, ou versionName et code 64 bits du paquet installé."""
    if not isinstance(data, dict):
        return None, None
    name = data.get("versionName") or data.get("version")
    if not isinstance(name, str) or not re.fullmatch(r"[A-Za-z0-9._+-]{1,96}", name):
        name = None
    code = data.get("versionCode")
    if type(code) is not int or not 0 <= code < 2**63:
        code = None
    return name, code


def print_apk(version, source, path):
    name, code = version
    if not source:
        # Le nom est modifiable. Préférer les métadonnées du flux dès qu’elles existent.
        match = re.fullmatch(r"ARPet-v([A-Za-z0-9._+-]{1,48})-c([0-9]{1,19})-"
                             r"[0-9]{8}-[0-9]{6}-[0-9]{3}-[0-9a-f]{6}(?:-[0-9]+)?\.jsonl\.gz", Path(path).name)
        if match:
            name, code = match.groups()
            source = "nom du fichier, non vérifié"
    if source:
        print(f"APK · versionName {name or 'inconnue'} · versionCode {code if code is not None else 'inconnu'}"
              f" · {source}")
    else:
        print("APK · version inconnue")


def counts(counter):
    return ", ".join(f"{key} ×{n}" for key, n in counter.most_common()) or "aucun"


def finite(x):
    return isinstance(x, (int, float)) and math.isfinite(x)


def vector(v, n):
    return isinstance(v, list) and len(v) == n and all(map(finite, v))


def clock(t):
    return f"{t:+.3f} s"


def layers(data):
    """Valide les groupes de Guides.end sans tronquer les segments hors champ."""
    spec, uv = data.get("layers"), data.get("uv1e4")
    if not isinstance(spec, str) or not isinstance(uv, list) or not isinstance(data.get("visible"), bool):
        return None
    if not all(type(data.get(k)) is int and data[k] > 0 for k in ("width", "height")):
        return None
    result = []
    total = 0
    for token in spec.split():
        if not re.fullmatch(r"[\w.-]+/[LP]/[0-9a-fA-F]{1,8}/[0-9]{1,10}", token):
            return None
        name, kind, color, count = token.split("/")
        count = int(count)
        if not count or (kind == "L" and count % 2):
            return None
        result.append((name, kind, int(color, 16), count))
        total += count
    if total * 2 != len(uv) or not all(type(x) is int for x in uv):
        return None
    return result


def export_svg(path, data, groups, visible_only=False):
    w, h = data["width"], data["height"]
    scale = max(1, min(w, h)/540)
    root = ET.Element("svg", xmlns="http://www.w3.org/2000/svg", width=str(w), height=str(h),
                      viewBox=f"0 0 {w} {h}", overflow="hidden")
    ET.SubElement(root, "rect", width="100%", height="100%", fill="#0c1521", opacity=".9")
    uv = iter(data["uv1e4"])
    hidden = set(str(data.get("hidden", "")).split())
    for name, kind, argb, count in groups:
        if visible_only and (not data["visible"] or name in hidden):
            for _ in range(2 * count):
                next(uv)
            continue
        rgb = f"#{argb & 0xffffff:06x}"
        group = ET.SubElement(root, "g", {"data-layer": name})
        ET.SubElement(group, "title").text = name
        # GL_LINES consomme des paires disjointes. GL_POINTS dessine des carrés.
        if kind == "L":
            group.set("stroke", rgb)
            group.set("stroke-opacity", f"{(argb >> 24)/255:.4f}")
            thickness = 1.7 if name == "edge.image" else 2.7 if name.startswith("edge.") else 1.6
            group.set("stroke-width", f"{thickness*scale:g}")
            for _ in range(count//2):
                ET.SubElement(group, "line", x1=str(next(uv)*w/10000), y1=str(next(uv)*h/10000),
                              x2=str(next(uv)*w/10000), y2=str(next(uv)*h/10000))
        else:
            group.set("fill", rgb)
            group.set("fill-opacity", f"{(argb >> 24)/255:.4f}")
            side = 5.5*scale
            for _ in range(count):
                ET.SubElement(group, "rect", x=f"{next(uv)*w/10000-side/2:.4f}",
                              y=f"{next(uv)*h/10000-side/2:.4f}", width=f"{side:g}", height=f"{side:g}")
    ET.ElementTree(root).write(path, encoding="utf-8", xml_declaration=True)
    return len(root.findall("g"))


class Mode:
    # Valeurs fermées. Ne pas recopier une chaîne arbitraire du journal.
    FOCUS = {"USER": "utilisateur", "TRAIL": "trajet", "SURVEY": "observation",
             "DISCOVERY": "découverte", "REST": "repos"}
    # DepthMatte.accumulate compare les instants des images. Le temps
    # écoulé jusqu’à la fin du calcul est un indice de charge, jamais un rejet observé.
    MOBILE_NS = 510_000_000
    STATIC_NS = 850_000_000

    def __init__(self, mode):
        self.mode = mode
        self.events = Counter()
        self.states = Counter()
        self.focus_seconds = Counter()
        self.mask_delays = Counter()
        self.causes = Counter()
        self.geometry = Counter()
        self.metrics = defaultdict(lambda: array("d"))
        self.peaks = {}
        self.draw = self.previous = self.last_accel = None
        self.periods = defaultdict(list)
        self.t = 0

    def add(self, label, value, scale=1):
        if finite(value):
            v = value * scale
            self.metrics[label].append(v)
            if label not in self.peaks or v > self.peaks[label][0]:
                self.peaks[label] = v, self.t

    def compare(self, prev, draw, size):
        # Le point au sol reste indépendant de la respiration et du bond.
        for key, name in (("cameraWorldM", "caméra"), ("groundWorldM", "compagnon")):
            a, b = prev.get(key), draw.get(key)
            if vector(a, 3) and vector(b, 3):
                self.add(f"Déplacement {name} XZ (cm)", math.hypot(a[0]-b[0], a[2]-b[2]), 100)
                if key == "cameraWorldM":
                    self.add("Écart de hauteur caméra (cm)", abs(a[1]-b[1]), 100)
        a, b = prev.get("groundUvDepthM"), draw.get("groundUvDepthM")
        if vector(a, 3) and vector(b, 3) and min(a[2], b[2]) > 0 and all(size):
            shift = math.hypot((a[0]-b[0])*size[0], (a[1]-b[1])*size[1])
            self.add("Déplacement appui projeté, hors cadre inclus (px)", shift)
            if all(0 <= v <= 1 for v in (*a[:2], *b[:2])):
                self.add("Déplacement appui dans le cadre (px)", shift)
        a, b = prev.get("view"), draw.get("view")
        if vector(a, 16) and vector(b, 16):
            # ||R1 - R2||² = 8 sin²(angle/2), translation exclue.
            diff = sum((a[i]-b[i])**2 for i in (0, 1, 2, 4, 5, 6, 8, 9, 10))
            self.add("Rotation caméra (°)", math.degrees(2*math.asin(min(1, math.sqrt(diff/8)))))

    def frame(self, number, d):
        lite = self.mode == "lite"
        size = (d.get("width"), d.get("height")) if lite else (d.get("widthPx"), d.get("heightPx"))
        draw = self.draw[1] if self.draw and self.draw[0] == number else None
        self.draw = None
        group = (d.get("stream"), d.get("session"), size, d.get("free"), d.get("preview"))
        consecutive = self.previous and self.previous[0]+1 == number and group == self.previous[1]
        if consecutive:
            self.add("Intervalle des rendus (ms)", self.t-self.previous[2], 1000)
            if draw and self.previous[3]:
                self.compare(self.previous[3], draw, size)
        for key in ("moving", "proximityHidden", "suspended", "repeated"):
            if d.get(key):
                self.states[key] += 1
        if lite:
            self.states["libre" if d.get("free") else "fixe"] += 1
            self.add("Carte, appuis confirmés", d.get("mapPosts"))
            self.add("Carte, candidats", d.get("mapPending"))
            self.add("Carte, contrôles bloquants", d.get("mapBlockedChecks"))
            self.add("Carte, sorties de marge", d.get("mapExits"))
            self.add("Carte, pas de sortie", d.get("mapExitSteps"))
            self.add("Carte, attentes en marge", d.get("mapExitWaits"))
            self.add("Flanc, débuts de trajet", d.get("flankStarts"))
            self.add("Flanc, cibles proposées", d.get("flankProposals"))
            if d.get("mapActive") and d.get("mapPosts"):
                self.states["rendus libres avec carte"] += 1
            if d.get("visual") is False:
                self.states["vision désactivée"] += 1
            available = d.get("fresh") or d.get("supported") or d.get("rapid") or d.get("paperRecent")
            lost = d.get("active") and d.get("visual") and (not available or d.get("suspended"))
        else:
            lost = self.mode == "ar" and d.get("outcome") not in ("drawn", "proximity", "inactive")
        flags = {"sans suivi": lost, "bloqué": d.get("blocked")}
        if lite:
            flags.update({"centre hors champ": d.get("offscreen"), "centre derrière": d.get("behind")})
            flags["Libre sans premier appui"] = (d.get("active") and d.get("free") and d.get("placementReady")
                                               and "pet" in d and d["pet"] is None)
        for label, active in flags.items():
            if active:
                self.states[label] += 1
                if not consecutive or not self.previous[4][label]:
                    self.periods[label].append([self.t, self.t])
                self.periods[label][-1][1] = self.t
        self.previous = number, group, self.t, draw, flags
        for key in ("outcome", "trackingFailure", "cause", "error"):
            self.reason(d.get(key))
        self.add("Rendu complet (ms)", d.get("drawNs" if lite else "totalNs"), 1e-6)
        for key, label in (("updateNs", "Mise à jour AR"), ("floorNs", "Sol"), ("backgroundNs", "Fond"),
                           ("tickNs", "Moteur"), ("worldNs", "Simulation"), ("stageNs", "Scène")):
            if d.get(key):
                self.add(label+" (ms)", d[key], 1e-6)

    def reason(self, value):
        # Ne jamais reprendre les statuts libres, les chemins ou le contenu brut.
        if isinstance(value, str) and re.fullmatch(r"[a-zA-ZÀ-ÿ_ ]{1,48}", value):
            self.causes[value] += 1

    def observe(self, row, t, groups):
        self.t = t
        name, d = row["event"], row["data"]
        if re.fullmatch(r"[a-z]+\.[a-zA-Z]+", name):
            self.events[name.split(".")[1] if name != "pet.draw" else name] += 1
        if name in ("geometry.error", self.mode+".guides.error"):
            self.geometry["erreurs de dessin"] += 1
        elif name == "geometry":
            self.events[name] += 1
            if groups is None:
                self.geometry["invalide"] += 1
            elif not groups:
                self.geometry["vide"] += 1
            else:
                self.geometry["affichée" if d["visible"] else "masquée"] += 1
                for _, kind, _, n in groups:
                    self.geometry["segments" if kind == "L" else "points"] += n//2 if kind == "L" else n
        elif name == "pet.draw":
            self.draw = row.get("frame"), d
            self.add("Dessin compagnon (ms)", d.get("drawNs"), 1e-6)
            self.add("Ombre de contact (ms)", d.get("shadowNs"), 1e-6)
            self.add("Éclairage local du sol", d.get("floorAmbient"))
            self.add("Contraste de la pièce", d.get("roomContrast"))
            self.add("Attention vers le marcheur (%)", d.get("observerWeight"), 100)
            if finite(d.get("lidLeft")) and finite(d.get("lidRight")):
                self.add("Asymétrie des paupières (%)", abs(d["lidLeft"] - d["lidRight"]), 100)
        elif name == self.mode+".frame":
            self.frame(row["frame"], d)
        elif name in ("lite.anchor", "lite.reset", "lite.stream", "lite.movement") or (
                name == "simulation.control" and d.get("action") in ("preview", "reset", "overview")):
            self.previous = None
            if name in ("lite.reset", "lite.stream"):
                self.last_accel = None
        elif name == "lite.accel":
            sample, received = d.get("sensorNs"), d.get("receivedNs")
            if finite(sample) and sample > 0:
                if finite(received) and received >= sample:
                    self.add("Retard accéléromètre (ms)", received-sample, 1e-6)
                if self.last_accel is not None and sample > self.last_accel:
                    spacing = sample-self.last_accel
                    self.add("Intervalle accéléromètre (ms)", spacing, 1e-6)
                    if spacing > 55_000_000:
                        self.states["intervalles inertiels trop longs"] += 1
                self.last_accel = sample
            if all(finite(d.get(k)) for k in ("eastMs2", "southMs2", "verticalMs2")):
                self.add("Accélération horizontale (m/s²)", math.hypot(d["eastMs2"], d["southMs2"]))
                self.add("Verticale avec gravité (m/s²)", d["verticalMs2"])
            else:
                self.states["mesures sans projection inertielle"] += 1
        elif name == "lite.spawn":
            if d.get("placed"):
                self.states["placement décalé" if d.get("adjusted") else "placement centré"] += 1
            else:
                self.states["images en attente de placement Libre"] += 1
                if d.get("candidate") is None:
                    self.states["images sans appui proposé en Libre"] += 1
        elif name == "lite.replace":
            if d.get("placed"):
                self.previous = None
                self.states["replacements en Libre"] += 1
                self.add("Nouvel appui, distance au marcheur (m)", d.get("distanceM"))
            elif d.get("preserved"):
                self.states["replacements refusés, position préservée"] += 1
            else:
                self.states["demandes sans premier appui"] += 1
        elif name == "lite.aim":
            if d.get("reason") in ("PANEL", "DOWN", "UP", "WAIT", "BLOCKED", "ROLL", "CLEAR"):
                self.states["conseil de cadrage "+d["reason"]] += 1
            self.add("Cadrage, inclinaison proposée (°)", d.get("tiltDeg"))
            self.add("Cadrage, autre rayon possible (m)", d.get("suggestedRadiusM"))
        elif name == "lite.world":
            self.add("Rayon choisi (m)", d.get("roamM"))
            self.add("Libre, distance au centre de marche (m)", d.get("walkerDistanceM"))
            self.add("Libre, vues récentes du sol", d.get("seenViews"))
            self.add("Libre, part du sol cadrée à cet endroit", d.get("seenScore"))
            if d.get("walking") is True:
                self.states["images de marche cohérente"] += 1
            if d.get("passing") is True:
                self.states["images de dépassement"] += 1
            if d.get("landing") is True:
                self.states["images avec point de chute fixé"] += 1
            focus, dt = d.get("focus"), d.get("dt")
            # LiteRenderer limite le pas du moteur à 100 ms. Ne pas attribuer
            # au regard un long saut d’horloge ou le temps passé hors scène.
            if isinstance(focus, str) and focus in self.FOCUS and type(dt) in (float, int) and 0 < dt <= .1:
                self.focus_seconds[self.FOCUS[focus]] += dt
            self.add("Vitesse de Moka (m/s)", d.get("speedMps"))
            self.add("Découvertes cumulées", d.get("discoveries"))
            self.add("Détours cumulés", d.get("diversions"))
            self.add("Visites du mobilier cumulées", d.get("refugeVisits"))
            if d.get("refuge") in ("UNDER_TABLE", "BY_SEAT"):
                self.states["images avec intention d’abri"] += 1
            self.add("Sol, distance horizontale (m)", d.get("distanceM"))
            self.add("Distance objectif-centre (m)", d.get("lensToCentreM"))
            self.add("Diamètre projeté de 48 cm (px)", d.get("nominalDiameterPx"))
            # Les anciennes versions pouvaient conserver une origine caméra
            # au retour en Libre, même sans position verrouillée.
            if finite(d.get("anchorDeltaM")):
                for key, label in (("cameraDeltaM", "caméra"), ("anchorDeltaM", "compagnon")):
                    self.add("Fixe, écart "+label+" (cm)", d.get(key), 100)
                if finite(d.get("yawDeltaDeg")):
                    self.add("Fixe, rotation caméra (°)", abs(d["yawDeltaDeg"]))
                if finite(d.get("headingDeltaRad")):
                    self.add("Fixe, rotation corps (°)", abs(math.degrees(d["headingDeltaRad"])))
        elif name == "lite.recheck":
            self.states["contrôles du relief au repos"] += 1
            self.add("Contrôle du relief, durée (ms)", d.get("elapsedNs"), 1e-6)
            self.add("Contrôle du relief, temps CPU (ms)", d.get("cpuNs"), 1e-6)
            self.add("Contrôle du relief, âge à la fin (ms)", d.get("latencyNs"), 1e-6)
            self.add("Relief, pixels géométriques", d.get("mesh"))
            self.add("Relief, pixels revalidés", d.get("revalidated"))
            if finite(d.get("sourceAgeNs")) and d["sourceAgeNs"] > 0:
                self.add("Relief, âge de la source revalidée (ms)", d["sourceAgeNs"], 1e-6)
                self.states["reliefs revérifiés au repos"] += 1
            else:
                self.states["reliefs abandonnés au repos"] += 1
        elif name == "lite.spatial":
            if d.get("asyncMask") is True:
                self.states["résultats du modèle publiés séparément"] += 1
                if d.get("labelledKey") is True:
                    self.states["vues de référence enrichies après mesure"] += 1
                self.add("Relief, pixels mobiles retirés", d.get("mobileCleared"))
                self.add("Carte, cellules provisoires retirées", d.get("tentativeRemoved"))
            if d.get("measured") is True and d.get("maskPending") is True:
                self.states["reliefs calculés pendant la reconnaissance"] += 1
            if d.get("supportedView"):
                self.states["vues fixes confirmées"] += 1
            self.add("Perception, durée (ms)", d.get("elapsedNs"), 1e-6)
            self.add("Perception, temps CPU (ms)", d.get("cpuNs"), 1e-6)
            self.add("Perception, âge à la fin (ms)", d.get("latencyNs"), 1e-6)
            self.add("Perception, images écartées", d.get("skipped"))
            if d.get("measured"):
                self.states["perceptions avec pose mesurée"] += 1
                self.add("Relief, attente depuis la capture (ms)", d.get("exposureToStartNs"), 1e-6)
                capture, due = d.get("captureNs"), d.get("nextMeasurementNs")
                if type(capture) is int and type(due) is int and due >= capture > 0:
                    self.add("Relief, délai de régulation depuis la capture (ms)", due - capture, 1e-6)
                self.add("Relief, durée (ms)", d.get("stereoNs"), 1e-6)
                self.add("Relief, recherche et vérification (ms)", d.get("depthNs"), 1e-6)
                self.add("Relief, surfaces et composition (ms)", d.get("surfacesNs"), 1e-6)
                self.add("Relief, base (cm)", d.get("baselineM"), 100)
                self.add("Relief, points vérifiés", d.get("checked"))
                self.add("Relief, verticales observées", d.get("verticals"))
                if isinstance(d.get("verticalData"), list):
                    self.add("Relief, verticales triangulées", len(d["verticalData"]) // 4)
                self.add("Relief, façades retenues", d.get("panels"))
                self.add("Relief, pixels de façade", d.get("panelPixels"))
                self.add("Relief, pieds de meuble examinés", d.get("baseTrials"))
                self.add("Relief, colonnes au contact du sol", d.get("baseColumns"))
                self.add("Relief, pixels ajoutés par contact", d.get("basePixels"))
                self.add("Relief, pixels revérifiés par contact", d.get("baseChecks"))
                if finite(d.get("baseNs")) and d["baseNs"] > 0:
                    self.add("Relief, durée des tests de contact (ms)", d["baseNs"], 1e-6)
                if d.get("baseLimited") is True:
                    self.states["calculs du contact plafonnés"] += 1
                if isinstance(d.get("baseSpans"), list):
                    self.add("Relief, segments de contact tracés", len(d["baseSpans"]) // 6)
                if d.get("stereoStride") in (1, 2, 4, 8) and finite(d.get("stereoStride")):
                    self.add("Relief, grille demandée (%)", 100 / d["stereoStride"])
                self.add("Relief, pixels géométriques", d.get("mesh"))
                self.add("Relief, pixels revalidés", d.get("revalidated"))
                if finite(d.get("sourceAgeNs")) and d["sourceAgeNs"] > 0:
                    self.add("Relief, âge de la source revalidée (ms)", d["sourceAgeNs"], 1e-6)
            if type(d.get("inferenceNs")) in (int, float) and finite(d["inferenceNs"]) and d["inferenceNs"] > 0:
                self.add("Segmentation (ms)", d["inferenceNs"], 1e-6)
                self.add("Segmentation, préparation (ms)", d.get("prepareNs"), 1e-6)
                self.add("Segmentation, modèle (ms)", d.get("modelRunNs"), 1e-6)
                self.add("Segmentation, lecture des classes (ms)", d.get("decodeNs"), 1e-6)
                self.add("Pixels du masque proposé", d.get("matte"))
                age = d.get("latencyNs")
                timed = type(age) in (int, float) and finite(age) and age >= d["inferenceNs"]
                if timed:
                    self.add("Segmentation, âge du résultat (ms)", age, 1e-6)
                    self.mask_delays["total"] += 1
                    self.mask_delays["mobile"] += age > self.MOBILE_NS
                    self.mask_delays["static"] += age > self.STATIC_NS
                    self.mask_delays["model"] += d["inferenceNs"] > self.MOBILE_NS
                    elapsed = d.get("elapsedNs")
                    if type(elapsed) in (int, float) and d["inferenceNs"] <= elapsed <= age:
                        self.add("Âge avant traitement (ms)", age - elapsed, 1e-6)
                        self.add("Calcul après segmentation (ms)", elapsed - d["inferenceNs"], 1e-6)
                if isinstance(d.get("objectData"), list):
                    objects = d["objectData"]
                    self.add("Silhouettes par segmentation", len(objects) // 12)
                    person = False
                    for start in range(0, len(objects) - 11, 12):
                        if objects[start] == 15:
                            person = True
                            self.states["silhouettes humaines estimées"] += 1
                        if objects[start + 11] == 1:
                            self.states["silhouettes avec distance"] += 1
                    if person and timed:
                        self.mask_delays["people"] += 1
                        self.mask_delays["people_late"] += age > self.MOBILE_NS
            if d.get("asyncMask") is not True:
                for key, title in (("retained", "points retenus"), ("floor", "points au sol"),
                                   ("blocks", "obstacles"), ("shelves", "plateaux")):
                    self.add("Carte, " + title, d.get(key))
            for key, title in (("views", "vues des lieux"), ("agreement", "accord du lieu")):
                self.add("Carte, " + title, d.get(key))
            if d.get("known"):
                self.states["analyses en lieu familier"] += 1
            if d.get("placeTimeout"):
                self.states["mémorisations non abouties"] += 1
        elif name == "lite.occlusion":
            self.add("Occultation, projection (ms)", d.get("projectNs"), 1e-6)
            self.add("Pixels du masque projeté", d.get("pixels"))
            self.add("Silhouettes mobiles rejetées", d.get("rejected"))
            self.add("Occultation, silhouettes à vérifier par zones", d.get("partialCandidates"))
            self.add("Occultation, zones confirmées", d.get("partialBlocks"))
            self.add("Occultation, échantillons de ces zones", d.get("partialPixels"))
            if finite(d.get("captureNs")) and finite(d.get("sourceNs")):
                self.add("Occultation, âge du masque (ms)", d["captureNs"] - d["sourceNs"], 1e-6)
            if finite(d.get("captureNs")) and finite(d.get("secondSourceNs")):
                self.add("Occultation, âge du second masque (ms)", d["captureNs"] - d["secondSourceNs"], 1e-6)
        elif name == "lite.mapSide":
            self.states["changements de côté de la carte"] += 1
        elif name == "lite.clearView":
            self.states["vues dégagées" if d.get("enabled") else "retours aux commandes"] += 1
        elif name == "lite.image":
            self.states["images distinctes" if d.get("distinct") else "images répétées"] += 1
            if not d.get("recent"):
                self.states["images périmées"] += 1
            self.add("Âge image (ms)", d.get("ageNs"), 1e-6)
            if d.get("edgePreview"):
                self.states["aperçus avec contours GPU"] += 1
            if d.get("distinct"):
                self.add("Milieu exposition (ms)", d.get("midpointShiftNs"), 1e-6)
                self.add("Flou de rotation (px à 2176)", d.get("smearPx2176"))
                if d.get("scanPaused"):
                    self.states["aperçus sans correction pour charge élevée"] += 1
                if d.get("scan"):
                    self.states["aperçus corrigés du balayage"] += 1
                    self.add("Balayage visible (ms)", d.get("scanNs"), 1e-6)
                    a = [d.get(k) for k in ("scanXY", "scanXZ", "scanYZ")]
                    if all(map(finite, a)):
                        self.add("Angle appliqué au bord (°)", math.degrees(math.hypot(*a)))
        elif name == "lite.capture":
            self.add("Exposition (ms)", d.get("exposureNs"), 1e-6)
            self.add("Balayage capteur (ms)", d.get("rollingSkewNs"), 1e-6)
            self.add("Balayage aperçu (ms)", d.get("previewSkewNs"), 1e-6)
            self.add("Mise au point (unité caméra)", d.get("focusDioptres"))
        elif name == "lite.optics":
            self.states["horloge commune" if d.get("realtime") else "horloge estimée"] += 1
        elif name == "lite.construction":
            self.add("Carte, appuis ajoutés", d.get("mapAdded"))
            self.add("Carte, appuis contredits", d.get("mapRemoved"))
            self.add("Carte, appuis expirés", d.get("mapExpired"))
        elif name == "lite.edges.preview":
            self.add("Âge des premiers traits (ms)", d.get("latencyNs"), 1e-6)
        elif name == "lite.edges.error":
            self.states["erreurs de détection"] += 1
        elif name == "lite.edges":
            self.add("Recherche des joints (ms)", d.get("patternNs"), 1e-6)
            if finite(d.get("jointCount")) and d["jointCount"] > 0:
                self.states["motifs candidats"] += 1
                self.add("Joints distincts", d["jointCount"])
                self.add("Résidu en fraction de joint", d.get("patternRms"))
            for key, label in (("detectNs", "Contours et aide"), ("triangulationNs", "Pistes et triangulation"),
                               ("latencyNs", "Âge du résultat complet")):
                self.add(label+" (ms)", d.get(key), 1e-6)
            for key, label in (("segments", "Lignes image"), ("corners", "Sommets, T inclus"), ("tees", "Jonctions en T"),
                               ("reused", "Pistes retrouvées"), ("vertical", "Verticales 3D"),
                               ("horizontal", "Horizontales 3D"), ("oblique", "Obliques 3D")):
                self.add(label, d.get(key))
            self.add("Alternatives de contour", d.get("alternatives"))
            self.add("Lignes diversifiées", d.get("promoted"))
            kinds = d.get("class")
            if isinstance(kinds, list):
                count = sum(k in (1, 2, 3) for k in kinds)
                self.add("Arêtes 3D", count)
                if count:
                    self.states["images avec profondeur"] += 1
            if d.get("chainReset"):
                self.states["ruptures de pistes"] += 1
            if d.get("supportUsed"):
                self.states["aides des arêtes appliquées"] += 1
            if d.get("supportMatches"):
                self.states["aides proposées"] += 1
                self.add("Lignes d’appui", d["supportMatches"])
                self.add("Écart avant aide (px)", d.get("supportBeforePx"))
                self.add("Écart après aide (px)", d.get("supportAfterPx"))
            if finite(d.get("skipped")) and d["skipped"] > 0:
                self.states["détections sautées"] += d["skipped"]
        elif name == "lite.pose":
            self.add("Hauteur locale (m)", d.get("localHeightM"))
            self.add("Hauteur affichée (m)", d.get("heightM"))
            self.add("Dispersion accéléro (m/s²)", d.get("noiseMs2"))
            if d.get("supported"):
                self.states["poses sur support"] += 1
            if finite(d.get("floorYawDeg")):
                self.add("Recalage angulaire (°)", abs(d["floorYawDeg"]))
            if d.get("remoteCompared") and finite(d.get("remoteRemaining")):
                self.states["contrôles inertiels du VPS"] += 1
                self.add("Part VPS encore utile (%)", d["remoteRemaining"], 100)
                if d["remoteRemaining"] < .01:
                    self.states["poses déjà recalées localement"] += 1
            if vector(d.get("remoteAppliedM"), 2) and finite(d.get("remoteAppliedHeightM")):
                compensation = math.hypot(*d["remoteAppliedM"], d["remoteAppliedHeightM"])
                self.add("Décalage du VPS avant A4 (cm)", compensation, 100)
                if compensation >= .001:
                    self.states["poses décalées par le VPS avant A4 ≥ 1 mm"] += 1
            if d.get("fallbackLimited"):
                self.states["poses en repli freiné"] += 1
            if d.get("fallbackTravelM"):
                self.add("Parcours en repli (cm)", d["fallbackTravelM"], 100)
            self.states["poses alignées" if d.get("aligned") else "poses de repli"] += 1
            if vector(d.get("horizontalLeadM"), 2):
                self.add("Anticipation XZ (cm)", math.hypot(*d["horizontalLeadM"]), 100)
                self.add("Horizon XZ (ms)", d.get("horizontalLeadS"), 1000)
            if vector(d.get("imuAdjustmentM"), 2):
                self.add("Correction inertielle XZ (cm)", math.hypot(*d["imuAdjustmentM"]), 100)
            if finite(d.get("sensorNs")) and finite(d.get("captureNs")):
                self.add("Écart capteur/image (ms)", abs(d["sensorNs"]-d["captureNs"]), 1e-6)
        elif name == "lite.revisitProbe":
            self.states["vues comparées"] += 1
            if d.get("qualified") and not d.get("confirmed"):
                self.states["candidates sans confirmation"] += 1
        elif name == "lite.contact":
            decision = d.get("decision")
            if decision == "blur":
                self.states["appuis différés pour flou"] += 1
            if decision == "unstable":
                self.states["appuis différés pour écart de pose"] += 1
            self.add("Comparaison de zone (ms)", d.get("costNs"), 1e-6)
            self.add("Zone visible (%)", d.get("pixels"), 100/(48*48))
            self.add("Contraste de zone", d.get("contrast"))
            self.add("Corrélation de zone", d.get("support"))
            self.add("Marge de corrélation", d.get("margin"))
            if decision == "learned":
                self.states["zones d’appui mémorisées"] += 1
                if vector(d.get("keyOffsetM"), 2):
                    self.add("Origine de zone XZ (cm)", math.hypot(*d["keyOffsetM"]), 100)
                if finite(d.get("keyRatio")):
                    self.add("Écart d’échelle initial (%)", abs(d["keyRatio"]-1), 100)
            if d.get("searched"):
                self.states["recherches élargies"] += 1
            if d.get("broad"):
                self.states["zones retrouvées candidates"] += 1
                self.add("Accord du grain", d.get("grain"))
                self.add("Confirmations élargies", d.get("agreements"))
            if decision == "recovered":
                self.states["appuis retrouvés après dérive"] += 1
            if decision in ("aligned", "corrected", "recovered"):
                self.states["appuis reconnus"] += 1
                if vector(d.get("gapM"), 2):
                    self.add("Écart de zone XZ (cm)", math.hypot(*d["gapM"]), 100)
                if finite(d.get("riseGapM")):
                    self.add("Écart de zone Y (cm)", abs(d["riseGapM"]), 100)
            if decision in ("corrected", "recovered"):
                self.states["appuis corrigés"] += 1
                if vector(d.get("appliedM"), 2):
                    self.add("Correction de zone XZ (cm)", math.hypot(*d["appliedM"]), 100)
                if finite(d.get("appliedRiseM")):
                    self.add("Correction de zone Y (cm)", abs(d["appliedRiseM"]), 100)
            if decision in ("conflict", "ambiguous"):
                self.states["zones ambiguës ou contradictoires"] += 1
            if decision in ("absent", "waiting"):
                self.states["zones sans correspondance"] += 1
        elif name == "lite.metricPlane":
            if d.get("shallow") is True:
                self.states["paires proches de l’horizon"] += 1
                if d.get("confirmed") is True:
                    self.states["pentes et mouvements concordants"] += 1
                self.add("Écart à une surface horizontale", d.get("slope"))
                self.add("Information sur la pente", d.get("information"))
            if d.get("applied") is True:
                self.states["échelles rapides retenues"] += 1
            if str(d.get("decision")) in {"NO_SENSOR", "NO_SCALE", "UNCONFIRMED", "ESTABLISHED", "NOMINAL",
                                     "INVALID", "OUTSIDE", "SCALED"}:
                self.states["échelle rapide · " + d["decision"]] += 1
            self.add("Distance groupée au plan (cm)", d.get("depthM"), 100)
            self.add("Votes sur la distance", d.get("votes"))
            self.add("Dispersion des distances (cm)", d.get("dispersionM"), 100)
            self.add("Âge des votes (ms)", d.get("ageNs"), 1e-6)
            self.add("Accord des blocs de vitesse", d.get("correlation"))
        elif name == "lite.rangePlane":
            self.states["hypothèses locales de hauteur par mouvement"] += 1
            if d.get("accepted") is True:
                self.states["poses locales à échelle mesurée"] += 1
            self.add("Hauteur locale estimée par mouvement (cm)", d.get("heightM"), 100)
            self.add("Échelle locale par mouvement (%)", d.get("factor"), 100)
            self.add("Désaccord des deux mesures optiques", d.get("difference"))
        elif name == "lite.supportPlane":
            self.states["mesures sur un plateau reconnu"] += 1
            if d.get("accepted") is True:
                self.states["poses acceptées sur un plateau reconnu"] += 1
            if d.get("rapidConflict") is True:
                self.states["plateaux contredits par le mouvement"] += 1
            self.add("Élévation du plateau (cm)", d.get("heightM"), 100)
            self.add("Échelle optique du plateau (%)", d.get("factor"), 100)
            self.add("Appuis vérifiés sur le plateau", d.get("verified"))
            self.add("Âge des appuis du plateau (ms)", d.get("ageNs"), 1e-6)
        elif name == "lite.analysis":
            if finite(d.get("bandCoarse")) and d["bandCoarse"] >= 0:
                self.states["recherches dans la bande de sol"] += 1
                self.add("Coins de la grille initiale", d["bandCoarse"])
                self.add("Coins dans la bande de sol", d.get("bandSelected"))
            if d.get("bandLimited") is True:
                self.states["recherches de sol limitées par le temps"] += 1
            if d.get("bandFit") is True:
                self.states["solutions de la bande de sol"] += 1
                if d.get("accepted") is True:
                    self.states["poses acceptées de la bande de sol"] += 1
            if d.get("bandReturn") is True:
                self.states["vérifications de retour sur une bande de sol"] += 1
                if d.get("revisited") is True:
                    self.states["retours confirmés sur une bande de sol"] += 1
            self.add("Risque du prochain rejet (%)", d.get("riskNext"), 100)
            self.add("Prédicteur brut (%)", d.get("riskModel"), 100)
            if d.get("raisedRejected"):
                self.states["raccords écartés sur une surface proche probable"] += 1
            if d.get("blurRisk"):
                self.states["analyses à risque de flou"] += 1
                if d.get("accepted"):
                    self.states["solutions malgré le flou"] += 1
            if finite(d.get("rapidGapM")):
                self.states["comparaisons avec le suivi rapide"] += 1
                self.add("Écart entre suivis XZ (cm)", d["rapidGapM"], 100)
                self.add("Écart entre suivis Y (cm)", d.get("rapidRiseGapM"), 100)
                self.add("Seuil de désaccord (cm)", d.get("rapidLimitM"), 100)
                if d.get("rapidConflict"):
                    if d.get("accepted"):
                        self.states["retours confirmés malgré désaccord"] += 1
                    elif d.get("rapidReference"):
                        self.states["retours en attente de confirmation"] += 1
                    else:
                        self.states["raccords locaux contradictoires"] += 1
            if d.get("directBase"):
                self.states["relais par vision rapide"] += 1
            if finite(d.get("floorPitchM")) and d["floorPitchM"] > 0:
                self.add("Espacement appris (cm)", d["floorPitchM"], 100)
            if finite(d.get("floorHeightM")):
                self.states["motifs confirmés"] += 1
                self.add("Hauteur par répétitions (m)", d["floorHeightM"])
                use = d.get("floorUse")
                if use in ("pose", "height", "trajectory"):
                    self.states["motifs utilisés"] += 1
                    if finite(d.get("floorDeltaM")):
                        self.add("Ajustement vertical sol (cm)", abs(d["floorDeltaM"]), 100)
                if use == "trajectory":
                    self.states["trajets raccourcis par la mesure des joints"] += 1
                if use in ("pose", "trajectory") and vector(d.get("floorShiftM"), 2):
                    self.add("Ajustement XZ sol (cm)", math.hypot(*d["floorShiftM"]), 100)
            if finite(d.get("latePairNs")) and d["latePairNs"] > 0:
                self.states["tentatives après retard"] += 1
                if d.get("accepted") and d.get("relative"):
                    self.states["paires retenues après retard"] += 1
            self.states["origine" if d.get("seed") else "solutions" if d.get("accepted") else "rejets"] += 1
            self.add("Sol restant après rotation (%)", d.get("bridgeOverlap"), 100)
            if d.get("bridgeTurn"):
                self.states["relais verticaux interrompus en rotation"] += 1
            if d.get("bridge"):
                self.states["relais verticaux"] += 1
                if finite(d.get("lateRiseNs")) and d["lateRiseNs"] > 0:
                    self.states["relais de montée après retard"] += 1
                self.add("Écart vertical depuis la dernière pose (cm)", d.get("bridgeDisplacementM"), 100)
                self.add("Vitesse verticale estimée (m/s)", d.get("bridgeSpeedMps"))
                self.add("Référence de gravité (m/s²)", d.get("gravityMs2"))
            if d.get("inertialSupport") and d.get("accepted"):
                self.states["variations confirmées par inertie"] += 1
            if vector(d.get("recoveredDelta"), 2):
                self.states["paires recomposées"] += 1
                self.add("Base récupérée XZ (cm)", math.hypot(*d["recoveredDelta"]), 100)
            if d.get("continued"):
                self.states["mouvements corroborés"] += 1
            if d.get("edgeConfirmed"):
                self.states["poses confirmées par arêtes"] += 1
            if d.get("oldAgreement"):
                self.states["accords angulaires"] += 1
            if d.get("oldChecks"):
                self.add("Angle résiduel (°)", d.get("oldAngleDeg"))
                self.add("Gain angulaire (%)", d.get("oldGain"), 100)
            if d.get("deferred"):
                self.states["essais alternatifs différés"] += 1
            if d.get("protectedReturn"):
                self.states["retours sur référence protégée"] += 1
            if d.get("revisited") or d.get("protectedReturn"):
                self.states["retours confirmés"] += 1
                delta = d.get("correction")
                if isinstance(delta, list) and len(delta) == 2 and all(map(finite, delta)):
                    self.add("Recalage au retour (cm)", math.hypot(*delta), 100)
            if d.get("localSaved"):
                self.states["références locales retenues"] += 1
            if d.get("localKeyNs", -1) != -1 and d.get("accepted"):
                self.states["références locales réutilisées"] += 1
            self.add("Vues en mémoire", d.get("memorySize"))
            self.add("Résidu après correction (cm)", d.get("filteredResidualM"), 100)
            if finite(d.get("inertialCorrectionM")) and d["inertialCorrectionM"]:
                self.add("Correction verticale IMU (cm)", abs(d["inertialCorrectionM"]), 100)
            self.add("Points cohérents", d.get("inliers"))
            self.add("Résidu visuel (cm)", d.get("residualM"), 100)
            for key, label in (("latencyNs", "Latence"), ("searchNs", "Recherche"), ("flowNs", "Flux optique")):
                self.add(label+" (ms)", d.get(key), 1e-6)
        elif name == "lite.placeError":
            self.states["échecs de lecture des lieux" if d.get("read") else "échecs d’écriture des lieux"] += 1
        elif name in ("lite.readError", "lite.spatialError", "lite.lumaError", "lite.segmentError"):
            self.states["interruptions de perception"] += 1
        elif name == "lite.read":
            if d.get("secondRead"):
                self.states["images caméra réutilisées"] += 1
            if d.get("color") is False:
                self.states["lectures monochromes"] += 1
            if d.get("path") == "camera":
                self.states["lectures caméra directe"] += 1
                self.add("Appariement YUV (ms)", d.get("durationNs"), 1e-6)
                self.add("Décalage YUV (ms)", d.get("pairDelayNs"), 1e-6)
            else:
                self.states["lectures GL"] += 1
                self.add("Lecture GL (ms)", d.get("durationNs"), 1e-6)
        elif name == "lite.luma":
            self.add("Copie luminance (ms)", d.get("readNs"), 1e-6)
            if d.get("scan"):
                self.states["images Y corrigées du balayage"] += 1
                self.add("Copie Y avec correction (ms)", d.get("readNs"), 1e-6)
                self.add("Filtre Y corrigé (ms)", d.get("sampleNs"), 1e-6)
            else:
                self.add("Filtre Y simple (ms)", d.get("sampleNs"), 1e-6)
                if d.get("scanPaused"):
                    self.states["images Y sans correction pour charge élevée"] += 1
            self.add("Lumière (Y)", d.get("mean"))
            self.add("Zones neutres", d.get("neutral"))
        elif name == "lite.direct":
            guard = d.get("verticalGuard")
            if guard == "IMPULSE":
                self.states["ruptures de vitesse verticale"] += 1
            elif guard == "CONFLICT":
                self.states["contradictions verticales persistantes"] += 1
            elif guard == "CONTINUATION":
                self.states["prolongements verticaux écartés"] += 1
            self.add("Vitesse verticale proposée (m/s)", d.get("verticalRateMps"))
            self.add("Écart de vitesse verticale (m/s)", d.get("verticalInnovationMps"))
            if d.get("early"):
                self.states["calculs lancés avant le rendu"] += 1
            # « usable » décrit le solveur optique avant les contrôles de fusion.
            self.states["paires optiques résolues" if d.get("usable") else "paires optiques sans solution"] += 1
            if finite(d.get("skipped")) and d["skipped"] > 0:
                self.states["images rapides remplacées"] += d["skipped"]
            self.add("Calcul rapide (ms)", d.get("costNs"), 1e-6)
            if d.get("profileDeferred"):
                self.states["recherches de parallaxe différées"] += 1
            if finite(d.get("profileNs")) and d["profileNs"] > 0:
                self.states["recherches de parallaxe"] += 1
                self.add("Coût de la parallaxe (ms)", d["profileNs"], 1e-6)
            if finite(d.get("layerFactor")) and 0 < d["layerFactor"] < 1:
                self.states["paires à deux vitesses"] += 1
                self.add("Vitesse relative de la zone lente", d["layerFactor"])
                self.add("Appui du mouvement dominant", d.get("mainSupport"))
                self.add("Appui du second mouvement", d.get("layerSupport"))
                if vector(d.get("layerDelta"), 2) and finite(d.get("layerRise")):
                    self.states["mouvements secondaires affinés"] += 1
            self.add("Âge paire rapide (ms)", d.get("ageNs"), 1e-6)
            self.add("Corrélation directe", d.get("correlation"))
            self.add("Dispersion directe", d.get("spread"))
            self.add("Temps calme cumulé (s)", d.get("quietSeconds"))
            if vector(d.get("biasMps2"), 2):
                self.add("Biais horizontal estimé (m/s²)", math.hypot(*d["biasMps2"]))
            if finite(d.get("blindNs")):
                self.add("Depuis le dernier appui visuel (ms)", d["blindNs"], 1e-6)
            if d.get("directionOnly"):
                self.states["confirmations de direction seule"] += 1
            if d.get("driftLimited"):
                self.states["relais interrompus par limite inertielle"] += 1
        elif name == "lite.paperMode":
            self.states["activations A4" if d.get("enabled") else "sorties A4"] += 1
        elif name == "lite.paper":
            self.states["formes A4 trouvées" if d.get("found") else "recherches A4 sans résultat"] += 1
            if d.get("failed"):
                self.states["erreurs de détection A4"] += 1
            action = {"late": "A4 trop tardive", "unpaired": "A4 sans pose", "placed": "placements A4",
                      "recovered": "retours A4", "moved": "A4 déplacée", "angle": "angles A4 incompatibles",
                      "pending": "A4 à confirmer"}.get(str(d.get("reason")))
            if action:
                self.states[action] += 1
            self.add("Temps de calcul A4 (ms)", d.get("costNs"), 1e-6)
            self.add("Âge A4 (ms)", d.get("ageNs"), 1e-6)
            self.add("Intervalle demandé A4 (ms)", d.get("intervalNs"), 1e-6)
            self.add("Accords A4", d.get("agreements"))
            self.add("Résidu A4 (cm)", d.get("gapM"), 100)
            self.add("Hauteur optique A4 (m)", d.get("heightM"))
            self.add("Écart de proportions A4 (%)", d.get("aspectError"), 100)
            self.add("Erreur des bords A4 (px de travail)", d.get("edgeRms"))
            self.add("Contraste A4", d.get("contrast"))
            self.add("Points de contour A4", d.get("samples"))
        elif name == "lite.paperPose":
            if d.get("locked"):
                self.states["appuis A4 récents" if d.get("recent") else "relais local A4"] += 1
                self.add("Échelle A4", d.get("scale"))
                if d.get("projected"):
                    self.states["projections inertielles A4"] += 1
                    if d.get("bridging"):
                        self.states["reprises A4 amorties"] += 1
                    self.add("Poids du suivi naturel A4 (%)", d.get("naturalWeight"), 100)
                self.add("Mesures pour le mouvement A4", d.get("samples"))
                self.add("Désaccord de vitesse A4 (m/s)", d.get("velocityErrorMps"))
                if vector(d.get("appliedM"), 2) and finite(d.get("appliedHeightM")):
                    delta = math.hypot(*d["appliedM"], d["appliedHeightM"])
                    self.add("Correction A4 affichée (cm)", delta, 100)
        elif name == "lite.foregroundMotion":
            kind = {"plane": "paires sur une surface surélevée", "blend": "paires pondérées",
                    "metric": "paires à échelle mesurée par blocs",
                    "inertia": "paires remplacées par inertie"}.get(str(d.get("source")))
            if kind:
                self.states[kind] += 1
            self.add("Désaccord de vitesse (m/s)", d.get("mismatchMps"))
            self.add("Désaccord du second mouvement (m/s)", d.get("layerMismatchMps"))
            if d.get("layerUsed"):
                self.states["corrections à deux vitesses"] += 1
                self.add("Poids du second mouvement", d.get("layerGain"))
                if d.get("layerRefined"):
                    self.states["corrections avec direction affinée"] += 1
            self.add("Seuil de vitesse (m/s)", d.get("thresholdMps"))
            self.add("Âge du dernier accord (ms)", d.get("ageNs"), 1e-6)
            self.add("Gravité du relais (m/s²)", d.get("gravityMps2"))
            self.add("Distance au plan estimée (cm)", d.get("clearanceM"), 100)
            if finite(d.get("scaleM")):
                self.states["estimations d’échelle par mouvement"] += 1
                self.add("Distance par le mouvement (cm)", d["scaleM"], 100)
                self.add("Résidu de vitesse (m/s)", d.get("residualMps"))
                self.add("Durée mesure d’échelle (ms)", d.get("spanNs"), 1e-6)
                self.add("Accord des vitesses", d.get("correlation"))
                if d.get("scaleUsed"):
                    self.states["échelles utilisées"] += 1
        elif name == "lite.direction":
            if finite(d.get("costNs")) and d["costNs"] > 0:
                self.states["recherches de direction 3D"] += 1
                self.add("Coût de la direction (ms)", d["costNs"], 1e-6)
            if vector(d.get("closeMotion"), 2):
                self.states["mouvements trop proches pour une distance"] += 1
                if d.get("closeAligned"):
                    self.states["directions proches concordantes"] += 1
            if d.get("supported"):
                self.states["directions 3D mesurées"] += 1
                self.add("Zones de direction", d.get("patches"))
                self.add("Résidu de direction", d.get("residual"))
                self.add("Dispersion des directions", d.get("spread"))
            if finite(d.get("directionGain")) and d["directionGain"] > 0:
                self.states["directions 3D utilisées"] += 1
                self.add("Poids de la direction", d["directionGain"])
            if finite(d.get("turnSamples")):
                self.states["vitesses estimées en virage"] += 1
                self.add("Directions du virage", d["turnSamples"])
                self.add("Durée du virage mesuré (ms)", d.get("turnSpanNs"), 1e-6)
                self.add("Résidu du virage (m/s)", d.get("turnResidualMps"))
                self.add("Conditionnement du virage", d.get("turnRank"))
                if finite(d.get("turnGain")) and d["turnGain"] > 0:
                    self.states["corrections de vitesse en virage"] += 1
                    self.add("Poids du virage", d["turnGain"])
        elif name == "lite.rapidGap":
            self.states["relais inertiels courts"] += 1
            self.add("Temps sans paire (ms)", d.get("ageNs"), 1e-6)
            self.add("Histoire optique (ms)", d.get("historyNs"), 1e-6)
            self.add("Paires avant le trou", d.get("samples"))
            if vector(d.get("advanceM"), 2) and finite(d.get("riseM")):
                self.add("Relais inertiel 3D (cm)", math.hypot(*d["advanceM"], d["riseM"]), 100)
                self.add("Relais vertical (cm)", d["riseM"], 100)
        elif name == "lite.rapid":
            self.states["images avec suivi rapide"] += 1
            self.add("Paires enchaînées", d.get("links"))
            if d.get("parallaxExtension"):
                self.states["images prolongées par parallaxe"] += 1
            if finite(d.get("filtered")) and d["filtered"] > 0:
                self.states["images sous contrôle inertiel"] += 1
                self.add("Paires filtrées dans la chaîne", d["filtered"])
            self.add("Avance rapide (ms)", d.get("ageNs"), 1e-6)
            self.add("Qualité rapide", d.get("quality"))
        elif name == "lite.remoteDeferred":
            self.states["requêtes VPS économisées"] += 1
            self.add("Écart avant report VPS (cm)", d.get("innovationM"), 100)
        elif name == "lite.remoteRequest":
            self.add("Écart avant requête VPS (cm)", d.get("innovationM"), 100)
            self.states["fenêtres VPS soumises" if d.get("queued") else "fenêtres VPS ignorées"] += 1
            if d.get("queued"):
                self.add("Taille requête VPS (octets)", d.get("bytes"))
                self.add("Mesures par fenêtre VPS", d.get("samples"))
        elif name == "lite.remoteResult":
            self.states["réponses VPS retenues" if d.get("accepted") else "réponses VPS écartées"] += 1
            if d.get("accepted") and d.get("reason") == "neutral":
                self.states["réponses VPS sous le seuil de bruit"] += 1
            if vector(d.get("velocityMs"), 2) and finite(d.get("riseMs")):
                self.add("Vitesse VPS (m/s)", math.hypot(*d["velocityMs"], d["riseMs"]))
            if not d.get("accepted"):
                label = {"age": "hors délai", "generation": "ancien suivi", "order": "ordre",
                         "agreement": "désaccord"}.get(str(d.get("reason")), "autre")
                self.states["VPS, refus pour "+label] += 1
            self.add("Aller-retour VPS (ms)", d.get("roundtripNs"), 1e-6)
            self.add("Calcul VPS (ms)", d.get("computeUs"), .001)
            self.add("Âge réponse VPS (ms)", d.get("decisionAgeNs"), 1e-6)
            self.add("Résidu VPS (cm)", d.get("residualM"), 100)
            self.add("Confiance VPS", d.get("confidence"))
        elif name == "lite.remoteStatus":
            if finite(d.get("failures")):
                self.states["VPS, erreurs" if d["failures"] else "VPS, reprises"] += 1
        elif name == "lite.cuddle" and d.get("reward"):
            self.states["caresses récompensées"] += 1
        elif name == "lite.star":
            self.states["étoiles attrapées"] += 1
            if d.get("complete"):
                self.states["parties réussies"] += 1
        elif name == "lite.starTouch" and not d.get("success"):
            self.states["étoiles manquées"] += 1
        elif name == "lite.coat":
            self.add("Changement de pelage (ms)", d.get("changeNs"), 1e-6)
        elif name == "lite.step":
            self.states["pas acceptés" if d.get("accepted") else "pas ignorés"] += 1
            self.add("Retard du pas annoncé (ms)", d.get("delayNs"), 1e-6)
            if d.get("accepted") and d.get("trigger") == "live_pulse":
                self.states["impulsions corroborées"] += 1

    def report(self, origin):
        print(f"\n{self.mode.upper()} · {counts(self.events)}")
        print("  Géométrie ·", counts(self.geometry) if self.geometry else "aucun tracé enregistré")
        print("  États ·", counts(self.states))
        total = sum(self.focus_seconds.values())
        if total:
            print(f"  Attention en Libre · {total:.2f} s d’activité observée ·",
                  ", ".join(f"{key} {seconds:.2f} s ({seconds / total:.1%})"
                            for key, seconds in self.focus_seconds.most_common()))
        delay = self.mask_delays
        n = delay["total"]
        if n:
            print(f"  Âge en fin de traitement · > 510 ms {delay['mobile']}/{n}",
                  f"· > 850 ms {delay['static']}/{n} · segmentation seule > 510 ms {delay['model']}/{n}")
            if delay["people"]:
                print(f"  Avec personne · > 510 ms {delay['people_late']}/{delay['people']} analyses")
            print("  Repères de délai RC6, sans déduction de masquage ni de rejet à l’écran.")
        print("  Résultats et causes par rendu ·", counts(self.causes))
        for label, periods in self.periods.items():
            longest = sorted(periods, key=lambda x: x[1]-x[0], reverse=True)[:3]
            print(f"  {label.capitalize()} · {len(periods)} période(s) ·",
                  ", ".join(clock(a-origin) if a == b else f"{clock(a-origin)} à {clock(b-origin)}"
                            for a, b in longest))
        if self.metrics:
            print(f"  {'Mesure':32} {'n':>7} {'p50':>9} {'p95':>9} {'max':>9}   instant du max")
        for label, series in self.metrics.items():
            values = sorted(series)
            n = len(values)
            top, t = self.peaks[label]
            print(f"  {label:32} {n:7} {values[(n-1)//2]:9.3f} {values[math.ceil(.95*n)-1]:9.3f}"
                  f" {top:9.3f}   {clock(t-origin)}")


def snapshot_end(data, video):
    return (data.get("snapshot") is True and data.get("saved") is True and "stop" in video
            and isinstance(video.get("id"), str) and data.get("file") == video["id"]
            and type(data.get("bytes")) is int and data["bytes"] > 0)


def video_origin(videos):
    # Les numéros restent liés à video.start, même si la finalisation a échoué.
    for saved in (True, None):
        for i, video in enumerate(videos, 1):
            if video.get("saved") is saved:
                return i
    return 0


def analyse(args, parser):
    warnings = Counter()
    videos = []
    interrupted = Counter()
    checks = Counter()
    last_warm_ms = None
    modes = {name: Mode(name) for name in ("lite", "ar", "simulation")}
    seq = gaps = dropped = count = 0
    start = end = start_ns = None
    version, source = (None, None), None
    started = False
    complete = False
    snapshot = 0
    nearest = None

    def observe(row, origin=0):
        nonlocal nearest
        t = row["elapsedMs"]/1000
        if start_ns is not None and "frameNs" in row:
            t = (row["frameNs"]-start_ns)*1e-9
        distance = 0 if args.at is None else abs(t-origin-args.at)
        key = row.get("mode", row["event"].split(".")[0])
        groups = None
        if row["event"] == "geometry" and key in modes:
            groups = layers(row["data"])
            # La fenêtre filtre le bilan. L’export recherche le tracé le plus
            # proche dans tout le journal, même lorsque l’affichage était coupé.
            if args.svg and groups and (nearest is None or distance < nearest[0]):
                nearest = distance, key, t, row["data"], groups
        if distance > args.window + 1e-9:
            return
        if row["event"] == "app.pause":
            for mode in modes.values():
                mode.previous = None
        if key in modes:
            modes[key].observe(row, t, groups)

    for row in events(args.path, warnings):
        count += 1
        if row["seq"] <= seq:
            warnings["séquences en double ou en recul"] += 1
        gaps += max(0, row["seq"]-seq-1)
        seq = max(seq, row["seq"])
        dropped = max(dropped, row["dropped"])
        end = row["elapsedMs"]/1000
        if start is None:
            start = end
        name, d = row["event"], row["data"]
        snapshot = 0  # Only the very last closed video.result may mark an export.
        if name == "session.start" or "apk" in row:
            candidate = apk_version(d if name == "session.start" else row["apk"])
            if candidate != (None, None):
                if source and candidate != version:
                    warnings["versions APK contradictoires"] = 1
                if not source or name == "session.start":
                    version = candidate
                    source = "session.start" if name == "session.start" else "bloc gzip"
        if name == "session.start":
            started = True
            start_ns = d.get("startNs")
        elif name == "menu.poseCheck":
            if d.get("success") and d.get("warm") and finite(d.get("roundtripNs")):
                checks["réussis"] += 1
                last_warm_ms = d["roundtripNs"] * 1e-6
            elif not d.get("success"):
                checks["indisponibles ou invalides"] += 1
        elif name == "video.cancel" or (name == "video.stop" and d.get("startMs") == -1):
            reason = d.get("reason")
            interrupted[reason if reason in ("consent_denied", "storage_denied", "focus_lost", "content_hidden",
                                              "cancelled", "notification", "background", "system") else "autre"] += 1
        elif name == "video.start":
            videos.append({"start": d.get("startMs", row["elapsedMs"])/1000, "cuts": 0, "id": d.get("file")})
        elif name in ("video.detached", "video.stop", "video.result") and videos:
            # La finalisation asynchrone peut arriver après le début du clip suivant.
            video = next((v for v in reversed(videos) if v["id"] == d.get("file")), None)
            if video is not None:
                if name == "video.detached":
                    video["cuts"] += 1
                elif name == "video.stop":
                    video["stop"] = d.get("stopMs", row["elapsedMs"])/1000
                    if d.get("reason") in ("content_hidden", "focus_lost", "button", "background", "notification",
                                          "system", "encoder", "recorder_limit", "multi_window", "destroyed"):
                        video["reason"] = d["reason"]
                else:
                    video["saved"] = False if d.get("bytes") == 0 else d.get("saved")
                    if snapshot_end(d, video):
                        snapshot = videos.index(video) + 1
        elif name == "session.end":
            complete = True
        if args.at is None:
            observe(row)
    print_apk(version, source, args.path)
    if not count:
        parser.error("Aucun événement lisible dans ce journal.")
    if not started:
        warnings["session.start absent"] += 1
    if snapshot and not complete:
        print(f"Export de la vidéo {snapshot} · journal arrêté au dernier bloc de la prise")
    elif not complete:
        warnings["session.end absent"] += 1
    print(f"Session · {start:.3f} à {end:.3f} s · {count} événements · seq max {seq} · "
          f"trous de seq {gaps} · dropped {dropped} (compteurs non cumulables)")
    if warnings:
        print("Lecture partielle ou anomalies ·", counts(warnings))
    if checks:
        print("Test VPS depuis l’accueil, données synthétiques ·", counts(checks),
              f"· dernier succès à chaud {last_warm_ms:.1f} ms" if last_warm_ms is not None else "")
    if interrupted:
        print("Avant démarrage vidéo ·", counts(interrupted))
    for i, video in enumerate(videos, 1):
        stop = f"{video['stop']:.3f} s" if "stop" in video else "fin inconnue"
        saved = "sauvegarde inconnue" if video.get("saved") is None else "enregistrée" if video["saved"] else "échec"
        reason = " · "+video["reason"] if "reason" in video else ""
        print(f"Vidéo {i} · {video['start']:.3f} s à {stop} · {saved} · {video['cuts']} coupure(s){reason}")
    selected = args.video if args.video is not None else (snapshot or video_origin(videos))
    if not 0 <= selected <= len(videos):
        parser.error("Vidéo absente du journal.")
    origin = videos[selected-1]["start"] if selected else 0
    print("Origine des temps ·", f"video.start {selected}" if selected else "début de session")
    print("Déplacements entre rendus consécutifs, écarts Fixe depuis le verrouillage ou le placement.")
    print("Durées des appels, attente comprise. Temps GPU non mesuré. Trois périodes les plus longues affichées.")
    if args.at is not None:
        print(f"Fenêtre · {clock(args.at)} ± {args.window:g} s")
        # La fenêtre peut commencer avant video.start. Relire sans conserver le flux brut.
        for row in events(args.path, Counter()):
            observe(row, origin)
    if not any(m.events for m in modes.values()):
        print("Aucun événement de rendu dans cette plage.")
    for mode in modes.values():
        if mode.events:
            mode.report(origin)
    if args.svg:
        if nearest is None:
            parser.error("Aucun tracé exploitable dans ce journal.")
        distance, key, t, data, groups = nearest
        if args.svg.exists() and args.svg.samefile(args.path):
            parser.error("Choisir un fichier SVG distinct du journal.")
        try:
            exported = export_svg(args.svg, data, groups, args.visible_only)
        except OSError:
            parser.error("Impossible d’écrire le SVG.")
        state = "affichée" if data["visible"] else "masquée"
        unit = "groupe" if exported == 1 else "groupes"
        print(f"\nSVG · {key.upper()} · {clock(t-origin)} · géométrie {state} en session · {exported} {unit}")
        if distance > args.window + 1e-9:
            print("Le tracé le plus proche est hors de la fenêtre du bilan.")


if __name__ == "__main__":
    # Les redirections PowerShell peuvent hériter d’une page de codes locale.
    for output in (sys.stdout, sys.stderr):
        if not output.isatty():
            output.reconfigure(encoding="utf-8")
    cli = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    cli.add_argument("path", metavar="JOURNAL.jsonl.gz")
    cli.add_argument("--video", type=int, help="numéro de prise, échecs compris, ou 0 pour la session")
    cli.add_argument("--at", type=float, help="instant en secondes depuis l’origine choisie")
    cli.add_argument("--window", type=float, default=1, help="secondes de chaque côté de --at (1 par défaut)")
    cli.add_argument("--svg", type=Path, metavar="CHEMIN.svg",
                     help="exporter le tracé le plus proche de --at, ou le premier tracé disponible")
    cli.add_argument("--visible-only", action="store_true", help="limiter le SVG aux couches affichées au moment choisi")
    options = cli.parse_args()
    if options.visible_only and not options.svg:
        cli.error("--visible-only nécessite --svg.")
    if not finite(options.window) or options.window < 0 or (options.at is not None and not finite(options.at)):
        cli.error("Fenêtre ou instant invalide.")
    try:
        analyse(options, cli)
    except OSError:
        cli.error("Impossible de lire ce fichier local.")
