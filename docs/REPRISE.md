# Reprise du POC · 12 décembre 2026

> **Historique.** Le retour du 12 décembre sur le téléphone signale que l’appui ne suit toujours pas le monde réel. La [nouvelle campagne de diagnostic](DIAGNOSTIC.md) remplace cet essai pour les vérifications courantes.

**Candidat précédent** · 0.8.0-dev (10) · [Code 5af4309](https://github.com/goldaj/arpet/commit/5af4309fc282a76b23b0ce60415900b3b11c3885) · [Contrôles complémentaires 99e8b0c](https://github.com/goldaj/arpet/commit/99e8b0c91a7c768dc55e1252d122f5882cfb651e) · [État des 28 tickets](BACKLOG.md#backlog-prioritaire-de-reprise-du-poc) · [Audit initial](audit/README.md)

La priorité reste Lite. Garder la position et le cap du compagnon dans le repère logiciel est nécessaire. Pour que son appui coïncide avec le même détail du sol, il faut aussi retrouver la caméra dans ce repère à chaque image. Seule la comparaison sur téléphone peut valider les deux ensemble. Le périmètre, le diamètre de 48 cm, les quatre comportements, le rayon de promenade de 2 m et le premier plan sont conservés.

## Mesures comparées

Exécution Java 17 sur PC. Base de l’[audit figé](https://github.com/goldaj/arpet/tree/b7f1d81ac852cbbd0ebbb81a02d385a15b6a4414/docs/audit) puis [sonde de suivi](audit/Suivi.java), [sonde de présence](audit/Presence.java) et [tests JVM](../tools/check-core.sh). Les trajectoires, délais et éclairages sont synthétiques. Le premier point des parcours optiques est l’origine. Une vue reconnue ne garantit ni une image fluide ni un ancrage sans erreur.

| Même scénario | Base 0.7.0-dev | Candidat |
| --- | --- | --- |
| Deux pics confirmés ensemble, à +220 ms | Caméra avancée de 1,40 m | 0,70 m brut, 0,301 m après fusion sans vision, centre de marche à 0,191 m |
| Correction reçue 1,5 s après capture | Acceptée, encore fraîche à 2,7 s | Rejetée, déplacement nul |
| Approche et recul de 15 cm par vue à 150 ms | 2/9 | 9/9, erreur maximale des solutions 3 mm |
| Tour à 4° par vue à 150 ms | 91/91 | 91/91 |
| Tour à 8° par vue à 300 ms | 2/46 | 46/46, écart horizontal maximal des solutions 7 mm |
| Tour à 12° par vue à 450 ms | 2/31 | 31/31, puis 31/31 en sens inverse, écarts maximaux 9 et 20 mm |
| Tour à 4° par vue à 150 ms, contraste × 0,12 | 2/91 | 91/91 |
| Retour à la deuxième référence conservée | 0/20 | 20/20 |
| Passage devant la barrière probable, hauteur +20 % | Zone libre bloquée | Zone libre accessible, barrière conservée |
| Détour à 60 Hz en 8 s | 477/480 images bloquées, distance finale 2,49 m | 0/480, distance finale 1,29 m |
| Superposition imposée à 60 Hz | 23 images masquées, réapparition à 90 cm | 9 images masquées, réapparition à 37,5 cm |
| Arrêts avec perte d’élévation > 5 cm en une image, 10 min à 60 Hz | 64/74, maximum 11 cm | 0/74, maximum 7,42 mm |
| Changement de cap maximal par image sur ce trajet | 178° | 4,58° |
| Obstacle soudain pendant le bond | Chute de 15,99 cm | Perte de 0,63 mm, translation arrêtée |
| Sol et pelage neutre | Vide de 23 à 26 mm | Appui au sol, enveloppe de 48 cm sur chaque axe aux trois niveaux |

**Contrôle de la pose affichée.** [LitePipelineTest](../tools/tests/fr/arpet/app/lite/LitePipelineTest.java) appelle le calcul asynchrone, la validation des références, la fusion, le centre de marche, le moteur et la projection. Pour chaque sens, tour par pas de 4° à 150 ms, délai simulé de 50 ms, pas bruts volontairement dans la mauvaise direction. Aux instants échantillonnés, erreur horizontale maximale de caméra de 3,8 cm, décalage horizontal maximal du point projeté de 1,98 % et 1,97 % de la largeur. Position et cap du compagnon inchangés. Cette erreur inclut le lissage. Les mesures millimétriques de la table portent sur les seules solutions optiques.

## Ce qui a changé

- **AP-R01 à 06, 12 et 14.** [LiteRenderer](../app/src/lite/java/fr/arpet/app/lite/LiteRenderer.java) utilise la focale et le recadrage lorsqu’ils sont disponibles. La pose est interpolée autour de l’image, avec une horloge estimée si nécessaire. Un toucher garde sa vue pendant 300 ms au maximum et expire au changement de flux. [TrackingLoop](../app/src/lite/java/fr/arpet/app/lite/TrackingLoop.java) conserve jusqu’à quatre références avec leur pose, dont l’origine. Une interruption annule le calcul en cours. Les références ne sont renouvelées qu’après validation des deux éléments.
- **AP-R02 à 06 et 22.** [LivePoseFusion](../app/src/lite/java/fr/arpet/app/lite/LivePoseFusion.java) écarte les poses reçues après 350 ms et cesse de considérer une pose comme fraîche à 470 ms de la capture. Une grande correction peu étayée doit être confirmée. Seule une direction visuellement établie sert à anticiper le mouvement. Les pas déjà couverts sont déduits. En perte prolongée, le mouvement guidé par la visée reste réduit à 58 % et borné. Cela peut sous-estimer une marche réelle et ne résout pas un recul sans aucun indice visuel.
- **AP-R07 à 11 et 21.** [PetController](../core/src/main/java/fr/arpet/core/PetController.java) dissocie cap et regard, anticipe le retrait et mémorise le côté du détour. Le masque en Libre reste possible sous 36 cm de séparation estimée. Un passage fermé provoque une attente. L’obstacle probable dépend des deux hauteurs corrigées. Le [bond](../core/src/main/java/fr/arpet/core/PetMotion.java) peut terminer sa réception après le freinage.
- **AP-R13, 15, 16 et 24.** ARCore vérifie une empreinte entière sur un plan stable et visible. L’ancre est transférée avec la pose ou la scène est suspendue. Une perte définitive exige une relance explicite. La fermeture native est déportée après pause. La localisation optionnelle distingue réseau, GPS, disponibilité et âge. Elle ne pilote jamais la pose.
- **AP-R17 à 23.** L’appui est calculé sur le maillage. Les yeux conservent leur volume sous les paupières. Les mèches, le regard en plongée, les reflets, l’ombre et les transitions ont été revus. Lite garde le niveau Léger. Les sommets sont envoyés une fois au GPU par niveau et contexte. Le calcul des correspondances réutilise ses tampons et les coefficients de chaque déformation. Le rythme de lecture s’adapte à son coût. La lecture GPU reste synchrone. **Mesures** affiche médianes et p95 sur 64 échantillons, cadence des images distinctes, âge, temps de lecture et de pose, appels GL, échecs et masquages. Le temps GL ne représente pas le temps GPU complet.
- **AP-R25, 27 et 28.** L’[outil de test](../tools/check-core.sh) inclut la boucle livrée. Les anciens correcteurs visuels sont réservés aux tests historiques. La caméra de simulation a son propre angle, le parcours est reproductible et les aperçus ne modifient plus la promenade. Le test compare aussi l’entrée progressive en repos à sa forme stabilisée.

## Vérifications et reproductibilité

1. `bash tools/check-core.sh --audit` a réussi avec Java 17. Les quinze groupes de résultats totalisent **121 contrôles**, y compris les comparaisons historiques. Les sondes descriptives s’ajoutent à ceux-ci.
2. `gradle --no-daemon :core:check :app:lintDebug :app:assembleDebug` a réussi avec le SDK 35. Lint local signale 0 erreur et 29 avertissements, notamment orientation portrait, textes français en dur, accessibilité des surfaces tactiles et métadonnées Android. Signature v2 vérifiée avec apksigner. Le manifeste ne requiert ni Internet ni microphone. L’APK debug local de cette compilation a pour SHA-256 `9e96b9ec5e5e3bacaade6c91aa0b564ba47361be95bb85f6beed4deb22d2cce17`. La CI reconstruit et signe son propre APK.
3. `node tools/planche.mjs` produit le fichier HTML temporaire à ouvrir dans un navigateur WebGL. Quinze vues vérifiées sur PC, dont les trois qualités, les paupières, les profils et les angles de prise de vue du téléphone. La silhouette légère garde des pointes plus visibles. Les poses imposées ne suffisent pas à juger du naturel en mouvement.
4. `python -X utf8 tools/check-android.py --serial emulator-5554` avec le numéro de l’émulateur de test dédié et déverrouillé, APK déjà installé, adb dans le PATH ou précisé par `--adb`. Le script évite d’ouvrir Lite si les autorisations nécessaires au test n’ont pas été accordées. Lancer Lite avant le parcours pour traiter les permissions. Sorties 0 pour les deux parcours contrôlés, 1 pour un échec et 2 pour un contrôle partiel. Les compteurs animés peuvent empêcher une lecture UIAutomator. L’exécution finale a confirmé Simulation et Lite avec retour au menu.

### Observations Android

Émulateur Android 13, 540 × 960, rendu logiciel, mire animée, caméra et capteurs virtuels. La première configuration à un cœur a rencontré une alerte système et un flux caméra trop lent. Les contrôles ont été poursuivis à deux cœurs avec une caméra émulée plus simple. Ces mesures ne caractérisent pas le Redmi.

- Refus de la caméra puis nouvel essai et accès accordé lors du premier passage. Sur le candidat final, placement tactile, repli sans Vision, menu, retours, reprise après passage dans les réglages Android et affichage à 140 % de taille de police vérifiés. Vingt touchers envoyés en série, dernier placement volontaire visible. Le nombre exact de gestes acceptés n’a pas été mesuré.
- Lors d’une reprise avant le dernier filtre, l’intervalle entre l’emplacement initial de la caméra et sa position estimée atteignait 10 cm sur une mire animée à téléphone virtuel immobile. Sur un relevé du candidat après reprise, session 1, référence 1, point et cap inchangés, écart de caméra de 4 cm. Les deux séquences diffèrent. Aucune réduction chiffrée de la dérive réelle ne peut en être déduite. La mire mobile peut encore tromper le suivi.
- En simulation, refus de localisation puis autorisation approximative, désactivation et réactivation du service vérifiés. Le diagnostic passe de l’attente à la désactivation puis revient en attente. La réception d’une position effective, le réseau mobile et le changement de fournisseur restent à éprouver.

## Décision de recette · AP-R26

Aucun téléphone physique connecté. **Validation en attente**. Renseigner une fiche par version, appareil, mode et éclairage selon les [parcours A à F](audit/README.md#recette-sur-appareil). Priorité A à D sur Redmi, puis E pour les interruptions et F pour l’endurance. Reprendre E et F séparément sur l’appareil ARCore. Tester au même endroit et avec la même hauteur de caméra. Consigner les échecs, y compris les pertes sans reprise. Aucune donnée personnelle de caméra ou de localisation dans Git.

| Critère du POC | Preuve disponible | Décision restante |
| --- | --- | --- |
| V01 · Présence | Appui calculé, éclairage, quinze vues, rendu Android émulé | Avis du propriétaire en intérieur et extérieur |
| V02 · Animations | Arrêts, transitions, profils, comparaison du repos avec l’aperçu | Naturel des six intentions sur téléphone |
| V03 · Marche de dix minutes | Trajectoires simulées et détours à diverses cadences | Promenade réelle chronométrée, distances et incidents |
| V04 · Stabilité | Deux rotations, retours, pauses et essais de perte contrôlés | Écart au même détail réel du sol, dérive et sauts en approche, en recul et sur le tour |
| V05 · Fluidité | Compilation, parcours Android et instrumentation | Cadence, pertes, mémoire et chauffe à froid puis à chaud sur les appareils cibles |
