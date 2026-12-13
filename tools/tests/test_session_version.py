"""Lecture de sessions synthétiques, sans appareil ni données de capture."""
from argparse import ArgumentParser, Namespace
from contextlib import redirect_stdout
import gzip
import io
import json
from pathlib import Path
import runpy
from tempfile import TemporaryDirectory
import unittest


reader = runpy.run_path(str(Path(__file__).resolve().parents[1]/"read-session.py"))
VERSION = {"versionName": "2.3.4-dev", "versionCode": 2**32+7}
KEY = "v2.3.4-dev-c4294967303-20000101-000000-000-123abc"


def event(seq, name, data, **extra):
    return dict(seq=seq, elapsedMs=50*seq, event=name, data=data, dropped=0, **extra)


def member(*rows):
    return gzip.compress("".join(json.dumps(row)+"\n" for row in rows).encode())


class SessionVersionTest(unittest.TestCase):
    def test_inertial_plane_is_distinct_from_mapped_surface(self):
        mode = reader["Mode"]("lite")
        for i, data in enumerate((dict(shallow=True, decision="NO_SCALE", applied=False),
                                  dict(shallow=True, confirmed=True, depthM=.64, decision="SCALED", applied=True,
                                       dispersionM=.02, votes=4, ageNs=30000000),
                                  dict(decision="ESTABLISHED", applied=False))):
            mode.observe(event(i, "lite.metricPlane", data), i, None)
        mode.observe(event(3, "lite.rangePlane", dict(heightM=.68, accepted=False)), 3, None)
        mode.observe(event(4, "lite.rangePlane", dict(heightM=.73, factor=.5, accepted=True)), 4, None)
        mode.observe(event(5, "lite.foregroundMotion", dict(source="metric")), 5, None)
        self.assertEqual(mode.states["paires proches de l’horizon"], 2)
        self.assertEqual(mode.states["pentes et mouvements concordants"], 1)
        self.assertEqual(mode.states["échelles rapides retenues"], 1)
        self.assertEqual(mode.states["échelle rapide · ESTABLISHED"], 1)
        self.assertEqual(mode.states["paires à échelle mesurée par blocs"], 1)
        self.assertEqual(mode.states["poses locales à échelle mesurée"], 1)
        self.assertEqual(mode.states["poses acceptées sur un plateau reconnu"], 0)
        self.assertEqual(list(mode.metrics["Échelle locale par mouvement (%)"]), [50.])
        self.assertEqual(list(mode.metrics["Distance groupée au plan (cm)"]), [64.])
        self.assertEqual(list(mode.metrics["Âge des votes (ms)"]), [30.])

    def test_support_plane_requires_acceptance(self):
        mode = reader["Mode"]("lite")
        for i, data in enumerate((dict(heightM=.76, factor=.5, accepted=True, verified=10, ageNs=352000000),
                                  dict(rapidConflict=True, accepted=False))):
            mode.observe(event(i, "lite.supportPlane", data), i, None)
        self.assertEqual(mode.states["mesures sur un plateau reconnu"], 2)
        self.assertEqual(mode.states["poses acceptées sur un plateau reconnu"], 1)
        self.assertEqual(mode.states["plateaux contredits par le mouvement"], 1)
        self.assertEqual(list(mode.metrics["Élévation du plateau (cm)"]), [76.])
        self.assertEqual(list(mode.metrics["Échelle optique du plateau (%)"]), [50.])
        self.assertEqual(list(mode.metrics["Appuis vérifiés sur le plateau"]), [10])
        self.assertEqual(list(mode.metrics["Âge des appuis du plateau (ms)"]), [352.])

    def test_floor_band_reports_search_solution_and_revisit_separately(self):
        mode = reader["Mode"]("lite")
        for i, data in enumerate(({}, {"bandCoarse": -1, "bandSelected": -1, "bandLimited": True},
                {"bandCoarse": 5, "bandSelected": 9}, {"bandCoarse": 6, "bandSelected": 28, "bandFit": True},
                {"bandFit": True, "accepted": True, "bandReturn": True},
                {"accepted": True, "bandReturn": True, "revisited": True})):
            mode.observe(event(i, "lite.analysis", data), i, None)
        self.assertEqual(list(mode.metrics["Coins de la grille initiale"]), [5, 6])
        self.assertEqual(list(mode.metrics["Coins dans la bande de sol"]), [9, 28])
        self.assertEqual(mode.states["recherches dans la bande de sol"], 2)
        self.assertEqual(mode.states["recherches de sol limitées par le temps"], 1)
        self.assertEqual(mode.states["solutions de la bande de sol"], 2)
        self.assertEqual(mode.states["poses acceptées de la bande de sol"], 1)
        self.assertEqual(mode.states["vérifications de retour sur une bande de sol"], 2)
        self.assertEqual(mode.states["retours confirmés sur une bande de sol"], 1)

    def test_only_anchored_camera_and_in_frame_projections_are_counted(self):
        mode = reader["Mode"]("lite")
        for i, delta in enumerate((None, 0, None)):
            mode.observe(event(i, "lite.world", dict(cameraDeltaM=1+i, anchorDeltaM=delta,
                               yawDeltaDeg=12+i, headingDeltaRad=0)), i, None)
        self.assertEqual(list(mode.metrics["Fixe, écart caméra (cm)"]), [200])
        self.assertEqual(list(mode.metrics["Fixe, rotation caméra (°)"]), [13])
        for i, x in enumerate((.1, .2, 77, .2, .4, .5)):
            if i in (4, 5):
                mode.observe(event(i, "lite.replace", dict(placed=i == 4)), i, None)
            mode.observe(event(i, "pet.draw", dict(groundUvDepthM=[x, .4, .8]), frame=i), i, None)
            mode.observe(event(i, "lite.frame", dict(width=100, height=200, active=True, free=True,
                               placementReady=True, pet=[1, 0]), frame=i), i, None)
        self.assertEqual(len(mode.metrics["Déplacement appui projeté, hors cadre inclus (px)"]), 4)
        self.assertEqual([round(x) for x in mode.metrics["Déplacement appui dans le cadre (px)"]], [10, 10])
        for i, pet in enumerate((None, None, [1, 0]), start=6):
            mode.observe(event(i, "lite.frame", dict(active=True, free=True, placementReady=True, pet=pet),
                               frame=i), i, None)
        self.assertEqual(mode.periods["Libre sans premier appui"], [[6, 7]])

    def test_refused_replacements_do_not_count_as_disappearance(self):
        mode = reader["Mode"]("lite")
        for i, (name, data) in enumerate((
                ("spawn", {"placed": False}), ("spawn", {"placed": False, "candidate": [1., 0.]}),
                ("spawn", {"placed": True, "adjusted": True}), ("replace", {"placed": False, "preserved": True}),
                ("replace", {"placed": True, "distanceM": 1.4}),
                ("aim", {"reason": "DOWN", "tiltDeg": 25, "suggestedRadiusM": 4}),
                ("aim", {"reason": "NomPrivé", "tiltDeg": 0, "suggestedRadiusM": None}))):
            mode.observe(event(i, "lite."+name, data), 1., None)
        self.assertEqual(mode.states["images en attente de placement Libre"], 2)
        for key in ("images sans appui proposé en Libre", "placement décalé", "replacements en Libre",
                    "replacements refusés, position préservée", "conseil de cadrage DOWN"):
            self.assertEqual(mode.states[key], 1)
        self.assertNotIn("NomPrivé", str(mode.states))
        self.assertEqual(list(mode.metrics["Nouvel appui, distance au marcheur (m)"]), [1.4])
        self.assertEqual(list(mode.metrics["Cadrage, autre rayon possible (m)"]), [4])

    def test_async_labels_do_not_duplicate_geometry(self):
        mode = reader["Mode"]("lite")
        for i, inference in enumerate((0, 1000000000)):
            mode.observe(event(i, "lite.spatial", {"captureNs": 22, "measured": i == 0, "maskPending": i == 0,
                "asyncMask": i == 1, "labelledKey": i == 1, "inferenceNs": inference, "retained": 42,
                "mobileCleared": 63, "tentativeRemoved": 2, "mesh": 126, "latencyNs": 1100000000}), 1., None)
        for state in ("reliefs calculés pendant la reconnaissance", "résultats du modèle publiés séparément",
                      "vues de référence enrichies après mesure", "perceptions avec pose mesurée"):
            self.assertEqual(mode.states[state], 1)
        self.assertEqual(list(mode.metrics["Relief, pixels géométriques"]), [126])
        self.assertEqual(list(mode.metrics["Relief, pixels mobiles retirés"]), [63])
        self.assertEqual(list(mode.metrics["Carte, cellules provisoires retirées"]), [2])
        self.assertEqual(list(mode.metrics["Carte, points retenus"]), [42])
        self.assertEqual(list(mode.metrics["Segmentation (ms)"]), [1000])
        self.assertEqual(mode.mask_delays["static"], 1)

    def test_stereo_deadline_is_relative_to_capture_and_only_measured_once(self):
        mode = reader["Mode"]("lite")
        t = 14_000_000_000_000_001
        timing = {"captureNs": t, "exposureToStartNs": 44_000_000, "nextMeasurementNs": t + 920_000_000}
        for i, data in enumerate((dict(timing, measured=True), dict(timing, measured=False, asyncMask=True),
                                  {"measured": True, "captureNs": t, "intervalNs": 930_000_000},
                                  {"measured": True, "captureNs": t, "nextMeasurementNs": 0},
                                  {"measured": True, "captureNs": t, "nextMeasurementNs": str(t)})):
            mode.observe(event(i, "lite.spatial", data), 1., None)
        self.assertEqual(list(mode.metrics["Relief, attente depuis la capture (ms)"]), [44.])
        self.assertEqual(list(mode.metrics["Relief, délai de régulation depuis la capture (ms)"]), [920.])

    def test_inference_detail_only_when_model_ran(self):
        mode = reader["Mode"]("lite")
        for i, inference in enumerate((0, 100000000)):
            mode.observe(event(i, "lite.spatial", {"measured": i == 0, "depthNs": 16000000,
                "surfacesNs": 1000000, "inferenceNs": inference, "prepareNs": 3000000,
                "modelRunNs": 82000000, "decodeNs": 5000000}), 1., None)
        for key, ms in [("Relief, recherche et vérification", 16), ("Relief, surfaces et composition", 1),
                        ("Segmentation, préparation", 3), ("Segmentation, modèle", 82),
                        ("Segmentation, lecture des classes", 5)]:
            self.assertEqual(list(mode.metrics[key+" (ms)"]), [ms])

    def test_motion_checks_and_recent_floor(self):
        mode = reader["Mode"]("lite")
        for i, why in enumerate(("IMPULSE", "CONFLICT", "CONTINUATION", "NONE", "secret", None)):
            mode.observe(event(i, "lite.direct", {"usable": True, "verticalGuard": why,
                "verticalRateMps": -.4, "verticalInnovationMps": -.9 if i == 0 else None}), 1., None)
        mode.observe(event(6, "lite.world", {"seenViews": 12, "walkerDistanceM": 1.5, "seenScore": .7,
            "walking": True, "passing": True, "landing": True}), 1., None)
        self.assertEqual(mode.states["paires optiques résolues"], 6)
        for label in ("ruptures de vitesse verticale", "contradictions verticales persistantes",
                      "prolongements verticaux écartés", "images avec point de chute fixé",
                      "images de marche cohérente", "images de dépassement"):
            self.assertEqual(mode.states[label], 1)
        self.assertEqual(list(mode.metrics["Écart de vitesse verticale (m/s)"]), [-.9])
        self.assertEqual(list(mode.metrics["Libre, distance au centre de marche (m)"]), [1.5])
        with redirect_stdout(io.StringIO()) as out:
            mode.report(0)
        self.assertNotIn("secret", out.getvalue())

    def test_attention_uses_elapsed_time_and_excludes_locked_or_unknown_states(self):
        mode = reader["Mode"]("lite")
        for i, (focus, dt) in enumerate((("USER", .075), ("SURVEY", .1), ("SURVEY", .05),
                                         ("FIXED", .07), ("REST", -1), ("NomPrivé", .03), ([], .1),
                                         ("TRAIL", True), ("TRAIL", .11), ("DISCOVERY", None))):
            mode.observe(event(i, "lite.world", {"focus": focus, "dt": dt}), 1., None)
        self.assertEqual(set(mode.focus_seconds), {"utilisateur", "observation"})
        self.assertAlmostEqual(mode.focus_seconds["observation"], .15)
        with redirect_stdout(io.StringIO()) as out:
            mode.report(0)
        self.assertIn("(33.3%)", out.getvalue())
        self.assertNotIn("NomPrivé", out.getvalue())

    def test_mask_delay_is_by_new_analysis_and_distinct_from_rejection(self):
        mode = reader["Mode"]("lite")
        person = [15] + [0]*10 + [1]
        for i, (model, age, boxes) in enumerate(((500, 510, person), (500, 850, person*2),
                                                (852, 870, []), (0, 900, person), (600, 51, []))):
            mode.observe(event(i, "lite.spatial", {"latencyNs": age*1_000_000, "objectData": boxes,
                "inferenceNs": model*1_000_000, "elapsedNs": (model+5)*1_000_000}), 1., None)
        mode.observe(event(6, "lite.spatial", {"inferenceNs": 15, "objectData": person}), 1., None)
        self.assertEqual(mode.mask_delays, {"total": 3, "mobile": 2, "static": 1, "model": 1,
                                           "people": 2, "people_late": 1})
        self.assertEqual(list(mode.metrics["Âge avant traitement (ms)"]), [5., 345., 13.])
        self.assertEqual(list(mode.metrics["Calcul après segmentation (ms)"]), [5., 5., 5.])
        with redirect_stdout(io.StringIO()) as out:
            mode.report(0)
        self.assertIn("Avec personne · > 510 ms 1/2 analyses", out.getvalue())
        self.assertNotIn("Attention en Libre", out.getvalue())

    def test_delayed_camera_and_perception_errors(self):
        mode = reader["Mode"]("lite")
        for i, key in enumerate(("lite.readError", "lite.spatialError", "lite.lumaError", "lite.segmentError")):
            mode.observe(event(i, key, {}), 1., None)
        mode.observe(event(4, "lite.read", {"path": "camera", "secondRead": True, "color": True}), 2., None)
        mode.observe(event(5, "lite.read", {"path": "camera"}), 3., None)
        self.assertEqual(mode.states["interruptions de perception"], 4)
        self.assertEqual(mode.states["images caméra réutilisées"], 1)
        self.assertEqual(mode.states["lectures monochromes"], 0)

    def test_stationary_rechecks_are_not_new_measurements(self):
        mode = reader["Mode"]("lite")
        for i, stride in enumerate((1, 2, 4, 8, 0, None, "8")):
            mode.observe(event(i, "lite.spatial", {"measured": True, "stereoStride": stride}), 1., None)
        mode.observe(event(8, "lite.spatial", {"supportedView": True, "measured": False, "mesh": 0,
                     "revalidated": 0, "sourceAgeNs": 0}), 1., None)
        mode.observe(event(9, "lite.recheck", {"mesh": 167, "elapsedNs": 4_000_000,
                     "revalidated": 167, "sourceAgeNs": 2_500_000_000}), 1., None)
        mode.observe(event(10, "lite.recheck", {"mesh": 0, "revalidated": 0, "sourceAgeNs": 0}), 1., None)
        self.assertEqual(list(mode.metrics["Relief, grille demandée (%)"]), [100., 50., 25., 12.5])
        self.assertEqual(list(mode.metrics["Relief, âge de la source revalidée (ms)"]), [2500.])
        self.assertEqual(list(mode.metrics["Relief, pixels revalidés"]), [167, 0])
        self.assertEqual(list(mode.metrics["Contrôle du relief, durée (ms)"]), [4.])
        self.assertEqual(mode.states["contrôles du relief au repos"], 2)
        self.assertEqual(mode.states["reliefs abandonnés au repos"], 1)
        self.assertEqual(mode.states["reliefs revérifiés au repos"], 1)
        self.assertEqual(mode.states["perceptions avec pose mesurée"], 7)

    def test_rc6_spatial_metrics_do_not_echo_places(self):
        mode = reader["Mode"]("lite")
        mode.observe(event(1, "lite.spatial", {"captureNs": 22, "measured": True, "cpuNs": 5_000_000,
                     "verticals": 6, "verticalData": [0]*8, "panels": 1, "panelPixels": 240,
                     "baseTrials": 57, "baseColumns": 4, "basePixels": 320, "baseChecks": 781,
                     "baseNs": 2500000, "baseLimited": True, "baseSpans": [0]*24,
                     "inferenceNs": 60_000_000, "known": True, "name": "TextePrivé", "mesh": 321, "revalidated": 123,
                     "objectData": [15] + [0]*10 + [1]}), 1., None)
        mode.observe(event(2, "lite.spatial", {"inferenceNs": 0, "maskReused": True}), 2., None)
        mode.observe(event(3, "lite.occlusion", {"captureNs": 80_000_000, "sourceNs": 2_000_000,
                     "secondSourceNs": 52_000_000, "partialCandidates": 2, "partialBlocks": 18,
                     "partialPixels": 309}), 3., None)
        self.assertEqual(list(mode.metrics["Occultation, silhouettes à vérifier par zones"]), [2])
        self.assertEqual(list(mode.metrics["Occultation, zones confirmées"]), [18])
        self.assertEqual(list(mode.metrics["Occultation, échantillons de ces zones"]), [309])
        mode.observe(event(4, "lite.remoteDeferred", {"innovationM": .014}), 4., None)
        mode.observe(event(5, "lite.placeError", {"read": True}), 5., None)
        self.assertEqual(mode.states["échecs de lecture des lieux"], 1)
        self.assertEqual(list(mode.metrics["Relief, pixels géométriques"]), [321])
        self.assertEqual(list(mode.metrics["Relief, verticales triangulées"]), [2])
        self.assertEqual(list(mode.metrics["Relief, façades retenues"]), [1])
        self.assertEqual(list(mode.metrics["Relief, pixels de façade"]), [240])
        self.assertEqual(list(mode.metrics["Relief, pixels ajoutés par contact"]), [320])
        self.assertEqual(list(mode.metrics["Relief, durée des tests de contact (ms)"]), [2.5])
        self.assertEqual(list(mode.metrics["Relief, segments de contact tracés"]), [4])
        self.assertEqual(mode.states["calculs du contact plafonnés"], 1)
        self.assertEqual(list(mode.metrics["Relief, pixels revalidés"]), [123])
        self.assertEqual(list(mode.metrics["Occultation, âge du second masque (ms)"]), [28.])
        self.assertEqual(list(mode.metrics["Segmentation (ms)"]), [60.])
        self.assertEqual(list(mode.metrics["Occultation, âge du masque (ms)"]), [78.])
        self.assertEqual(mode.states["silhouettes avec distance"], 1)
        self.assertEqual(mode.states["requêtes VPS économisées"], 1)
        with redirect_stdout(io.StringIO()) as out:
            mode.report(0)
        self.assertNotIn("TextePrivé", out.getvalue())

    def report(self, stream, filename="session.gz", video=None):
        with TemporaryDirectory() as directory:
            path = Path(directory)/filename
            path.write_bytes(stream)
            output = io.StringIO()
            args = Namespace(path=path, at=None, window=1, video=video, svg=None)
            with redirect_stdout(output):
                reader["analyse"](args, ArgumentParser())
            text = output.getvalue()
            self.assertNotIn(KEY, text)
            return text

    def setUp(self):
        filename = "ARPet-"+KEY+"-100.mp4"
        self.first = member(event(1, "session.start", dict(VERSION, version="2.3.4-dev", session=KEY)))
        self.last = member(event(2, "video.start", {"file": filename, "startMs": 100}, apk=VERSION),
                           event(3, "video.result", {"file": filename, "saved": True, "bytes": 1}),
                           event(4, "session.end", {}))

    def test_installed_version_once_and_video_link(self):
        text = self.report(self.first+self.last, video=1)
        self.assertIn("versionName 2.3.4-dev · versionCode 4294967303 · session.start", text)
        self.assertEqual(text.count("versionName"), 1)
        self.assertIn("enregistrée", text)
        self.assertIn("trous de seq 0", text)
        self.assertNotIn("Lecture partielle", text)

    def test_delay_uses_continuous_segments_and_time_tolerance(self):
        delay = runpy.run_path(str(Path(__file__).resolve().parents[1]/"check-delay.py"))
        poses = [(0, 0, (0, 1, 0), (0, 0, 1)), (300_000_000, 0, (.25, 1, 0), (1, 0, 0)),
                 (600_000_000, 1, (5, 1, 0), (1, 0, 0)), (960_000_000, 1, (6, 1, 0), (1, 0, 0))]
        self.assertEqual(delay["measure"](poses, 300), ([25.0], [90.0]))

    def test_new_lite_counters(self):
        text = self.report(self.first+member(
            event(2, "lite.spawn", {"placed": True, "adjusted": True}),
            event(3, "lite.frame", {"offscreen": True, "behind": True}, frame=1),
            event(4, "lite.analysis", {"latePairNs": 321, "accepted": True, "relative": True}),
            event(5, "lite.analysis", {"latePairNs": -1, "accepted": True, "relative": True}),
            event(6, "session.end", {})))
        for key in ("centre hors champ", "centre derrière", "placement décalé",
                    "tentatives après retard", "paires retenues après retard"):
            self.assertIn(key+" ×1", text)

    def test_new_lite_observations(self):
        text = self.report(self.first+member(
            event(2, "lite.read", {"path": "camera", "durationNs": 375000, "pairDelayNs": 800000}),
            event(3, "lite.direct", {"usable": True, "costNs": 2600000, "skipped": 2}),
            event(4, "lite.rapid", {"ageNs": 17000000, "quality": .87}),
            event(5, "lite.remoteRequest", {"queued": True, "bytes": 560, "samples": 12}),
            event(6, "lite.remoteResult", {"accepted": False, "reason": "PRIVATE_LABEL", "roundtripNs": 43000000}),
            event(7, "lite.pose", {"supported": True, "remoteAppliedM": [.003, 0], "remoteAppliedHeightM": .004}),
            event(8, "lite.star", {"complete": True}),
            event(9, "lite.edges", {"jointCount": 8, "patternNs": 1150000}),
            event(10, "lite.analysis", {"floorPitchM": .12, "floorHeightM": 1.15, "directBase": True}),
            event(11, "lite.frame", {"free": False}, frame=1),
            event(12, "session.end", {})))
        self.assertNotIn("Lecture GL (ms)", text)
        self.assertNotIn("PRIVATE_LABEL", text)
        for label in ("lectures caméra directe ×1", "images rapides remplacées ×2",
                      "fenêtres VPS soumises ×1", "réponses VPS écartées ×1", "Calcul rapide (ms)",
                      "Décalage du VPS avant A4", "parties réussies ×1", "poses sur support ×1",
                      "motifs confirmés ×1", "motifs candidats ×1", "relais par vision rapide ×1"):
            self.assertIn(label, text)

    def test_motion_direction_and_bridge(self):
        text = self.report(self.first+member(
            event(2, "lite.direction", {"costNs": 450000, "supported": True, "patches": 23, "residual": .016,
                                        "directionGain": .25, "turnSamples": 17, "turnSpanNs": 616000000,
                                        "turnRank": .03, "turnResidualMps": .012, "turnGain": .056}),
            event(3, "lite.direction", {"costNs": 0, "closeAligned": True, "closeMotion": [.112, .02]}),
            event(4, "lite.direction", {"costNs": 310000, "supported": False, "directionGain": 0}),
            event(5, "lite.direction", {"supported": False, "turnGain": 0, "axis": "PRIVATE_LABEL"}),
            event(6, "lite.rapid", {"parallaxExtension": True}),
            event(7, "session.end", {})))
        self.assertNotIn("PRIVATE_LABEL", text)
        for label in ("recherches de direction 3D ×2", "directions proches concordantes ×1",
                      "directions 3D mesurées ×1", "directions 3D utilisées ×1",
                      "vitesses estimées en virage ×1", "corrections de vitesse en virage ×1",
                      "images prolongées par parallaxe ×1", "Coût de la direction (ms)"):
            self.assertIn(label, text)

    def test_motion_layers(self):
        text = self.report(self.first+member(
            event(2, "lite.direct", {"usable": True, "profileNs": 340000, "layerFactor": .65,
                                       "mainSupport": 15, "layerSupport": 8, "layerCells": "PRIVATE_LABEL",
                                       "layerDelta": [.012, -.01], "layerRise": .02}),
            event(3, "lite.foregroundMotion", {"layerUsed": True, "layerGain": .27, "layerRefined": True,
                                              "layerMismatchMps": .032}),
            event(4, "lite.analysis", {"raisedRejected": True}),
            event(5, "lite.direct", {"profileDeferred": True, "profileNs": 0, "layerFactor": None}),
            event(6, "lite.direct", {"usable": True, "profileNs": 350000, "layerFactor": None}),
            event(7, "lite.foregroundMotion", {"layerUsed": False, "layerMismatchMps": None}),
            event(8, "session.end", {})))
        self.assertNotIn("PRIVATE_LABEL", text)
        for label in ("recherches de parallaxe ×2", "recherches de parallaxe différées ×1",
                      "paires à deux vitesses ×1", "mouvements secondaires affinés ×1",
                      "corrections à deux vitesses ×1", "corrections avec direction affinée ×1",
                      "raccords écartés sur une surface proche probable ×1",
                      "Vitesse relative de la zone lente", "Coût de la parallaxe (ms)"):
            self.assertIn(label, text)

    def test_foreground_and_wide_recovery(self):
        text = self.report(self.first+member(
            event(2, "lite.contact", {"decision": "recovered", "searched": True, "broad": True,
                                       "grain": .75, "agreements": 3, "appliedM": [.21, -.17]}),
            event(3, "lite.foregroundMotion", {"source": "plane", "scaleM": .63, "mismatchMps": .5,
                                               "scaleUsed": True, "clearanceM": .72, "gravityMps2": 9.81}),
            event(4, "lite.foregroundMotion", {"source": "PRIVATE_LABEL"}),
            event(5, "lite.rapid", {"filtered": 2, "links": 5}),
            event(6, "session.end", {})))
        self.assertNotIn("PRIVATE_LABEL", text)
        for label in ("appuis retrouvés après dérive ×1", "recherches élargies ×1", "Accord du grain",
                      "appuis corrigés ×1", "paires sur une surface surélevée ×1", "échelles utilisées ×1",
                      "images sous contrôle inertiel ×1", "Distance au plan estimée (cm)", "Désaccord de vitesse"):
            self.assertIn(label, text)

    def test_scan_compensation_on_distinct_frames(self):
        image = {"scan": True, "scanNs": 15000000, "scanXY": .01, "scanXZ": .002, "scanYZ": 0}
        text = self.report(self.first+member(
            event(2, "lite.capture", {"rollingSkewNs": 23000000, "previewSkewNs": 17000000}),
            event(3, "lite.image", {**image, "distinct": True}),
            event(4, "lite.image", {**image, "distinct": False}),
            event(5, "lite.luma", {"scan": True, "readNs": 1900000, "sampleNs": 1000000}),
            event(6, "lite.luma", {"scan": False, "scanPaused": True, "sampleNs": 300000}),
            event(7, "lite.image", {"scan": False, "scanPaused": True, "distinct": True}),
            event(8, "lite.image", {"scan": False, "scanPaused": True, "distinct": False}),
            event(9, "lite.clearView", {"enabled": True}),
            event(10, "lite.clearView", {"enabled": False}),
            event(11, "session.end", {})))
        for key in ("aperçus corrigés du balayage ×1", "images Y corrigées du balayage ×1",
                    "Angle appliqué au bord", "Balayage capteur (ms)", "Balayage visible (ms)",
                    "Balayage aperçu (ms)", "Copie Y avec correction (ms)", "Filtre Y corrigé (ms)",
                    "Filtre Y simple (ms)", "aperçus sans correction pour charge élevée ×1",
                    "images Y sans correction pour charge élevée ×1", "vues dégagées ×1", "retours aux commandes ×1"):
            self.assertIn(key, text)

    def test_motion_blur_and_first_pose(self):
        text = self.report(self.first+member(
            event(2, "lite.contact", {"decision": "blur"}),
            event(3, "lite.analysis", {"blurRisk": True, "accepted": False,
                                        "bridgeOverlap": .16, "bridgeTurn": True}),
            event(4, "lite.contact", {"decision": "unstable"}),
            event(5, "lite.image", {"smearPx2176": 50, "distinct": True}),
            event(6, "lite.analysis", {"blurRisk": True, "accepted": True}),
            event(7, "lite.contact", {"decision": "learned", "keyOffsetM": [.03, .04], "keyRatio": 1.02}),
            event(8, "lite.mapSide", {"end": True}),
            event(9, "session.end", {})))
        for key in ("appuis différés pour flou ×1", "appuis différés pour écart de pose ×1",
                    "analyses à risque de flou ×2", "solutions malgré le flou ×1", "Origine de zone XZ",
                    "Écart d’échelle initial", "Flou de rotation (px à 2176)", "changements de côté de la carte ×1",
                    "Sol restant après rotation (%)", "relais verticaux interrompus en rotation ×1"):
            self.assertIn(key, text)

    def test_imu_without_new_optical_evidence(self):
        text = self.report(self.first+member(
            event(2, "lite.rapidGap", {"ageNs": 103000000, "historyNs": 99000000, "samples": 3,
                                       "advanceM": [0, .04], "riseM": -.03}),
            event(3, "session.end", {})))
        for key in ("relais inertiels courts ×1", "Temps sans paire (ms)", "Histoire optique (ms)",
                    "Relais inertiel 3D (cm)", "Relais vertical (cm)"):
            self.assertIn(key, text)
        self.assertNotIn("images avec suivi rapide", text)

    def test_contact_decisions(self):
        def contact(i, choice):
            return event(i, "lite.contact", {"decision": choice, "costNs": 3500000, "pixels": 2000,
                                             "gapM": [.03, .04], "riseGapM": -.1,
                                             "appliedM": [.003, .004], "appliedRiseM": .007})
        text = self.report(self.first+member(
            contact(2, "learned"), contact(3, "pending"), contact(4, "ambiguous"),
            contact(5, "corrected"), contact(6, "aligned"), contact(7, "hold"), contact(8, "absent"),
            event(9, "session.end", {})))
        for key in ("zones d’appui mémorisées ×1", "appuis reconnus ×2", "appuis corrigés ×1",
                    "zones ambiguës ou contradictoires ×1", "zones sans correspondance ×1",
                    "Correction de zone XZ", "Comparaison de zone (ms)"):
            self.assertIn(key, text)

    def test_rapid_disagreement(self):
        text = self.report(self.first+member(
            event(2, "lite.analysis", {"rapidGapM": .41, "rapidRiseGapM": .009,
                                        "rapidLimitM": .10, "rapidConflict": True}),
            event(3, "lite.analysis", {"rapidGapM": .02, "rapidConflict": False}),
            event(4, "lite.analysis", {"rapidGapM": None, "rapidConflict": False}),
            event(5, "lite.analysis", {"rapidGapM": .42, "rapidConflict": True, "rapidReference": True}),
            event(6, "lite.analysis", {"rapidGapM": .24, "rapidConflict": True, "accepted": True}),
            event(7, "session.end", {})))
        for label in ("retours confirmés malgré désaccord ×1", "retours en attente de confirmation ×1",
                      "comparaisons avec le suivi rapide ×4", "raccords locaux contradictoires ×1",
                      "Écart entre suivis XZ", "Écart entre suivis Y", "Seuil de désaccord"):
            self.assertIn(label, text)

    def test_floor_proposal_is_not_a_correction(self):
        pattern = {"floorHeightM": 1.65, "floorDeltaM": -.05, "floorShiftM": [.008, .015]}
        text = self.report(self.first+member(
            event(2, "lite.analysis", {**pattern, "floorUse": "none"}),
            event(3, "lite.analysis", {**pattern, "floorUse": "height"}),
            event(4, "session.end", {})))
        self.assertIn("motifs confirmés ×2", text)
        self.assertIn("motifs utilisés ×1", text)
        self.assertIn("Ajustement vertical sol", text)
        self.assertNotIn("Ajustement XZ sol", text)

    def test_floor_rescales_recent_motion(self):
        pattern = {"floorHeightM": 1.03, "floorDeltaM": .058, "floorShiftM": [.017, .066]}
        text = self.report(self.first+member(
            event(2, "lite.analysis", {**pattern, "floorUse": "trajectory"}),
            event(3, "session.end", {})))
        for label in ("motifs utilisés ×1", "trajets raccourcis par la mesure des joints ×1",
                      "Ajustement vertical sol", "Ajustement XZ sol"):
            self.assertIn(label, text)

    def test_remote_residual(self):
        text = self.report(self.first+member(
            event(2, "lite.direct", {"usable": True, "early": True}),
            event(3, "lite.remoteResult", {"accepted": True, "reason": "neutral",
                                           "velocityMs": [.2, -.05], "riseMs": .71}),
            event(4, "lite.pose", {"remoteCompared": True, "remoteRemaining": 0.}),
            event(5, "session.end", {})))
        for label in ("Vitesse VPS", "Part VPS encore utile", "réponses VPS sous le seuil de bruit ×1",
                      "poses déjà recalées localement ×1", "calculs lancés avant le rendu ×1"):
            self.assertIn(label, text)

    def test_accel_stream_and_foreground_limits(self):
        text = self.report(self.first+member(
            event(2, "lite.accel", {"sensorNs": 10000000, "receivedNs": 12000000,
                                    "eastMs2": .079, "southMs2": -.023, "verticalMs2": 9.883}),
            event(3, "lite.accel", {"sensorNs": 66000000, "receivedNs": 87000000}),
            event(4, "lite.stream", {}),
            event(5, "lite.accel", {"sensorNs": 166000000, "receivedNs": 193000000}),
            event(6, "lite.direct", {"usable": False, "biasMps2": [.05, -.031], "quietSeconds": .31,
                                     "driftLimited": True, "directionOnly": True, "blindNs": 495000000}),
            event(7, "lite.frame", {"free": False}, frame=1),
            event(8, "session.end", {})))
        for k in ("Retard accéléromètre", "Accélération horizontale", "intervalles inertiels trop longs ×1",
                  "mesures sans projection inertielle ×2", "Biais horizontal estimé", "Temps calme cumulé",
                  "relais interrompus par limite inertielle ×1", "Depuis le dernier appui visuel",
                  "confirmations de direction seule"):
            self.assertIn(k, text)

    def test_optional_sheet(self):
        text = self.report(self.first+member(
            event(2, "lite.paperMode", {"enabled": True}),
            event(3, "lite.paper", {"found": True, "heightM": 1.35, "reason": "placed", "costNs": 470000}),
            event(4, "lite.paperPose", {"locked": True, "recent": True, "scale": 1.1,
                                         "projected": True, "naturalWeight": 0.12, "samples": 5, "velocityErrorMps": 0.24,
                                         "appliedM": [.03, .04], "appliedHeightM": 0.}),
            event(5, "lite.paper", {"found": False, "reason": "PRIVATE_LABEL"}),
            event(6, "lite.paperPose", {"locked": True, "recent": False, "scale": 1.1}),
            event(7, "lite.frame", {"free": False}, frame=1),
            event(8, "session.end", {})))
        for k in ("activations A4 ×1", "placements A4 ×1", "Correction A4 affichée", "appuis A4 récents ×1",
                  "projections inertielles A4 ×1", "Poids du suivi naturel A4", "relais local A4 ×1", "recherches A4 sans résultat ×1", "Hauteur optique A4"):
            self.assertIn(k, text)
        self.assertNotIn("PRIVATE_LABEL", text)

    def test_idle_and_rapid_do_not_inflate_outages(self):
        state = {"active": True, "visual": True, "fresh": False}
        text = self.report(self.first+member(
            event(2, "lite.frame", {**state, "supported": True}, frame=1),
            event(3, "lite.frame", {**state, "rapid": True}, frame=2),
            event(4, "lite.frame", {**state, "rapid": True, "suspended": True}, frame=3),
            event(5, "lite.frame", state, frame=4),
            event(5, "lite.frame", {**state, "paperRecent": True}, frame=5),
            event(6, "session.end", {})))
        self.assertIn("sans suivi ×2", text)

    def test_snapshot_matches_last_recording_only(self):
        rows = []
        for i in range(2):
            name = f"clip{i}.mp4"
            rows.extend([event(2+3*i, "video.start", {"file": name}),
                         event(3+3*i, "video.stop", {"file": name}),
                         event(4+3*i, "video.result", {"file": name, "bytes": 11, "saved": True,
                                                     "snapshot": True})])
        text = self.report(self.first+member(*rows))
        self.assertIn("Export de la vidéo 2", text)
        self.assertIn("Origine des temps · video.start 2", text)
        self.assertNotIn("session.end absent", text)
        continued = self.first+member(*rows, event(8, "app.resume", {}))
        self.assertIn("session.end absent", self.report(continued))
        self.assertNotIn("Export de la vidéo", self.report(continued+member(event(9, "session.end", {}))))
        self.assertIn("session.end absent", self.report(self.first+member(*rows[:-1])))

    def test_legacy(self):
        text = self.report(member(event(1, "session.start", {"version": "0.1-dev"}), event(2, "session.end", {})))
        self.assertIn("versionName 0.1-dev · versionCode inconnu", text)

    def test_missing_first_block_or_partial_header(self):
        for prefix in (b"", self.first[15:], b"\x00"*65535, b"\x00\x1f\x8b\x08broken"):
            with self.subTest(prefix_length=len(prefix)):
                text = self.report(prefix+self.last, video=1)
                self.assertIn("versionName 2.3.4-dev · versionCode 4294967303 · bloc gzip", text)
                self.assertIn("session.start absent", text)
                self.assertIn("trous de seq 1", text)
                self.assertIn("enregistrée", text)

    def test_filename_fallback_is_unverified(self):
        text = self.report(member(event(4, "session.end", {})), "ARPet-"+KEY+".jsonl.gz")
        self.assertIn("versionCode 4294967303 · nom du fichier, non vérifié", text)
        self.assertIn("APK · version inconnue", self.report(member(event(4, "session.end", {}))))

    def test_conflict_and_invalid_fields(self):
        data = {"versionName": "4.5", "versionCode": 15}
        text = self.report(self.first+member(event(2, "session.end", {}, apk=data)))
        self.assertIn("versions APK contradictoires", text)
        self.assertIn("4294967303 · session.start", text)
        self.assertEqual((None, None), reader["apk_version"]({"version": "a\nb", "versionCode": True}))


if __name__ == "__main__":
    unittest.main()
