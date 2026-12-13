# Développer AR Pet sur Android

## Mise à jour privée du 13 décembre 2026

Sur `develop`, l’[application unifiée](UNIFIED.md) vise la [première version Android](VERSION_1.md). Voir [les commandes de construction](../README.md#construire-et-vérifier), [les essais V1](ESSAIS_V1.md) et [l’exploitation du service](RECALAGE_DISTANT.md). Les contrats Android et serveur n’utilisent pas le VPS réel en CI. Le test de retard lance le solveur réel par un tube local. Le module `core` reste indépendant des SDK. La navigation automatisée vise un émulateur isolé dont on indique le numéro de série.

~~~sh
python -B tools/check-android.py --serial "$SERIAL_EMULATEUR"
~~~

La compilation publique fonctionne sans fichier de configuration. Le paquet privé destiné à la ligne de test existante doit conserver le signataire historique. Le type de construction `release` désactive le débogage et le paramètre explicite `privateUpdate` réemploie le signataire de test sur le poste de livraison. Vérifier la clé par comparaison avec l’APK installé précédemment. Pour une publication sur une boutique, préparer une stratégie de [signature et de mise à jour Android](https://developer.android.com/studio/publish/app-signing) avant toute diffusion. Le dépôt ne contient aucune clé.

Placer hors Git le fichier `pose.properties`. Il comporte une adresse privée sous `address` et le certificat **public** du service en DER encodé en base64, sur une ligne sous `certificate`. La clé privée demeure exclusivement sur le serveur. Dans les commandes suivantes, `CONFIG_AR_PET` est le chemin absolu de ce fichier et `APK_PRECEDENT` celui du dernier APK privé livré.

~~~sh
gradle --no-daemon --max-workers=1 -PprivateUpdate=true -PposeConfig="$CONFIG_AR_PET" :core:check :app:lintRelease :app:assembleRelease
python -B tools/check-package.py app/build/outputs/apk/release/app-release.apk --previous "$APK_PRECEDENT" --pose-config "$CONFIG_AR_PET"
~~~

Le [contrôle de paquet](../tools/check-package.py) lit le manifeste, vérifie le lanceur, les activités, la capture, la déclaration ARCore facultative, la signature et l’alignement. Avec les deux paramètres privés, il vérifie aussi le signataire commun, la progression du code de version, la configuration attendue et l’absence du drapeau de débogage. Le hachage correspond aux octets signés. Un APK de même version reconstruit ailleurs peut présenter une autre empreinte.

1. Consigner le commit de construction, la date et l’empreinte. Installer le paquet antérieur puis la mise à jour avec conservation des données sur un émulateur de test.
2. Contrôler le parcours sur profil vierge, le profil existant, le mode avion, le retour du service, les trois modes selon compatibilité, les gestes et l’export groupé. Les contrôles [d’accessibilité des vues personnalisées](https://developer.android.com/guide/topics/ui/accessibility/views/custom-views) incluent une activation sans coordonnées de toucher et une vérification à grande police.
3. Attendre la réussite de la CI. Identifier le paquet privé précédent par son nom, sa signature et son empreinte. Préférer le remplacement du contenu et du nom sur le même fichier pour préserver le lien. Vérifier ensuite le hachage, la taille et l’absence de partage public. Mettre à la corbeille uniquement les anciens APK AR Pet encore visibles et vérifiés dans ce même emplacement. Laisser les médias, journaux et autres applications intacts. Conserver le lien de téléchargement exclusivement dans l’échange privé.

La sauvegarde automatique des préférences est désactivée. Les [règles Android de transfert et de sauvegarde](https://developer.android.com/identity/data/autobackup) sont complétées par les exclusions de `private_data.xml`. Les fichiers publiés dans Téléchargements et Films ont leur propre cycle de vie.

## Rejouer les essais de perception du 13 décembre 2026

[Résultats, interprétation et versions de code](ESSAIS_RC6.md) · [Données du journal technique](DIAGNOSTIC.md#campagne-100-rc6-du-13-décembre-2026)

Le premier assemblage récupère les poids [DeepLab V3](https://huggingface.co/litert-community/MediaPipe-ImageSegmenter-DeepLab-V3) en dehors de Git. La tâche `prepareScene` vérifie la taille et l’empreinte des octets mis en cache et de la copie embarquée. La construction hors connexion nécessite de préparer une première fois le cache Gradle. Seul l’APK de test d’instrumentation peut intégrer le dossier `sceneFixtures`. Ne jamais le faire pointer sur des données utilisateur. Les commandes ci-dessous supposent Bash, JDK 17, Android SDK 35, Gradle 8.11.1 et un émulateur jetable à caméra virtuelle. Réserver un répertoire vide `LAB` hors du dépôt et indiquer son chemin absolu.

### Géométrie sans Android

Installer Pillow et NumPy dans un environnement de test. Utiliser les archives publiques intactes du [banc RGB-D de la TUM](https://cvg.cit.tum.de/data/datasets/rgbd-dataset/download) et les nommer comme ci-dessous. Le convertisseur lit directement chaque archive. Il ouvre la sortie en création exclusive. Pour une nouvelle préparation, utiliser un nouveau répertoire ou un autre nom. Les fichiers `apd`, les images et les masques restent privés au poste de test.

Les [empreintes SHA-256 des neuf archives](audit/rgbd.sha256) identifient les octets effectivement testés. Les comparer avant la conversion.

~~~sh
controle="$PWD/docs/audit/rgbd.sha256"
(cd "$LAB" && sha256sum --check "$controle") || exit 1
mkdir -p "$LAB/test"
python -B tools/scene-fixtures.py "$LAB/test"
for seq in freiburg1_desk freiburg1_desk2
do
  python -B tools/prepare-rgbd.py "$LAB/rgbd_dataset_$seq.tgz" \
    --width 216 --spacing-ms 160 --output "$LAB/$seq.apd"
done
convertir() {
  python -B tools/prepare-rgbd.py "$LAB/rgbd_dataset_$1.tgz" \
    --width "$2" --spacing-ms "$3" --chroma --output "$LAB/$4.apd"
}
convertir freiburg1_floor 216 160 test/floor
convertir freiburg1_desk2 320 160 test/desk
convertir freiburg3_long_office_household 270 190 test/office
convertir freiburg2_desk 270 190 test/verification
convertir freiburg3_cabinet 270 160 test/cabinet
convertir freiburg3_large_cabinet 270 160 test/large
convertir freiburg3_walking_xyz 270 350 test/walk
convertir freiburg3_walking_halfsphere 270 350 test/arc
convertir freiburg3_walking_xyz 270 65 fast
convertir freiburg3_walking_halfsphere 270 65 arcfast

bash tools/check-core.sh --rgbd "$LAB/freiburg1_desk.apd" "$LAB/freiburg1_desk2.apd" "$LAB/test/walk.apd"
bash tools/check-core.sh --relief "$LAB/test/floor.apd"
bash tools/check-core.sh --relief "$LAB/test/office.apd"
~~~

**Lire les mesures.** `--rgbd` reçoit une séquence, puis éventuellement une seconde du même lieu et une troisième d’un autre lieu. Le premier argument suffit pour mesurer la profondeur. `--relief` additionne les réussites et erreurs de masquage, y compris les images sans résultat. Les positions caméra de référence isolent le calcul du relief. Les profondeurs de référence ne participent ni à la triangulation ni à la segmentation. Elles servent à la notation et à estimer le recouvrement réel des vues pour évaluer la reconnaissance.

### Segmentation sur Android et décalage temporel

Utiliser un profil propre pour l’APK de développement. Le contrôle de mise à jour signé doit être réalisé séparément. Ne jamais désinstaller une application utilisateur pour faire ces essais. Le répertoire `test` ne doit contenir que les exemples de cette section. Sans ces exemples, les essais optionnels sur photos et séquence sont ignorés explicitement.

~~~sh
gradle --max-workers=1 -PsceneFixtures="$LAB/test" :app:assembleDebug :app:assembleDebugAndroidTest
cible() { adb -s "$SERIAL_EMULATEUR" "$@"; }
cible install -r -t app/build/outputs/apk/debug/app-debug.apk
cible install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
runner=fr.arpet.app.test/androidx.test.runner.AndroidJUnitRunner
cible shell am instrument -w "$runner"
masques() {
  cible shell am instrument -w -e class fr.arpet.app.lite.WalkingSceneTest \
    -e sceneArchive "$1.apd" -e sceneKind "$2" -e walkDiagnostics true "$runner"
  cible logcat -d -s ARPet-test:I
  cible pull /sdcard/Android/data/fr.arpet.app/files/walkdiag.bin "$LAB/$1.bin"
}
masques walk person
masques arc person
masques desk room
masques office room
masques verification room
masques cabinet room
masques large room
bash tools/check-core.sh --matte "$LAB/test/walk.apd" "$LAB/walk.bin" "$LAB/fast.apd"
bash tools/check-core.sh --matte "$LAB/test/arc.apd" "$LAB/arc.bin" "$LAB/arcfast.apd"
bash tools/check-core.sh --relief "$LAB/test/desk.apd" "$LAB/desk.bin"
bash tools/check-core.sh --relief "$LAB/test/office.apd" "$LAB/office.bin"
bash tools/check-core.sh --relief "$LAB/test/verification.apd" "$LAB/verification.bin"
bash tools/check-core.sh --relief "$LAB/test/cabinet.apd" "$LAB/cabinet.bin"
bash tools/check-core.sh --relief "$LAB/test/large.apd" "$LAB/large.bin"
for pas in 2 4 8
do
  bash tools/check-core.sh --relief "$LAB/test/office.apd" "$LAB/office.bin" --stride=$pas
done
~~~

Vérifier `OK` à chaque lancement. L’export des classes est propre au test, limité aux fichiers statiques de son APK. Le lecteur vérifie les temps et le condensat de la luminance de chaque vue contre la séquence. `--matte` isole uniquement les personnes. `--relief` avec un second argument combine silhouettes et géométrie. Pour comparer une révision historique, conserver les outils d’évaluation de la RC6 et substituer les seules classes de production correspondant au point de départ indiqué dans le bilan. Les séquences ont contribué au réglage, sauf celles expressément réservées au contrôle final.

### Marche, prédiction et réseau

Le premier segment Libre est rejoué à caméra imposée par `python -B tools/replay-walk.py "$SESSION_PRIVEE" | bash tools/check-core.sh --walk`. La sortie intermédiaire contient une trajectoire et ne doit pas être publiée. Voir [le protocole de prédiction et d’assistance](RECALAGE_DISTANT.md) pour les groupes de sessions, le modèle, les délais, la comparaison locale et le service déployé. Le service distant n’est nécessaire à aucun des essais ci-dessus.

## Historique du POC

## Version du 12 décembre 2026

Sur `develop`, l’[application unifiée](UNIFIED.md) 0.9.7-dev donne la priorité à Lite. Voir [Tracés, export et marche en Libre](ESSAIS_097.md) et [l’étude du retard de correction](RECALAGE_DISTANT.md). Voir [le bilan des prises, les essais de copie et la livraison](ESSAIS_096.md). Tester le lecteur avec `python -B tools/tests/test_session_version.py`. Voir [la carte locale et le rejeu des observations](CARTE_LITE.md). Voir les [contrôles des arêtes, du suivi et du coût CPU](SCENE_LITE.md). Les [tests de rotation et de reprise](ORBITE_LITE.md) comparent les poses mesurées à l’appui projeté et permettent de rejouer un journal local. Les [essais de descente et de remontée](HAUTEUR_LITE.md) contrôlent le diamètre et la tenue de l’appui pendant le trajet. La [mémoire visuelle](MEMOIRE_LITE.md) et la relecture des mesures d’exposition font suite à la recette de la 0.9.0. Consulter le [guide de construction](../README.md#construire-et-vérifier) et le [protocole de diagnostic](DIAGNOSTIC.md). Les [preuves de reprise](REPRISE.md) concernent la 0.8. Les procédures par branche et par variante des sections antérieures sont archivées.

## Première implémentation

9 décembre 2026. Branche `feat/poc-foundation`, cible de PR `develop`. Ne pas confondre code présent, build réussi et recette physique.

## Réalisation

| Bloc | Fichiers / modules | État |
| --- | --- | --- |
| Architecture | architecture/ADR-001.md ; Gradle multi-module | Choix initial révisable : Java 17, ARCore, OpenGL ES ; aucune dépendance serveur |
| Modèle de comportement | core/PetController, PetTuning, Ground, Vec2 | Quatre états, rayon 2 m, annulus 0,9 à 1,65 m, rattrapage 1,75→1,25 m, blocage sur sol non fiable, rebase de repère |
| Animations | core/PetPose, app/render/PetRenderer | Respiration, clignement, rebonds deux allures, tassement/aplatissement |
| AR | app/ar/ArRenderer, FloorTracker, render/CameraBackground | Flux OES, pose 6DoF, surfaces horizontales, ancre locale, changement d'ancre, masquage/reprise |
| GPS | app/location/ForegroundLocation, core/GeoFix | Acquisition premier plan, fraîcheur/qualité comme contexte ; aucune injection de coordonnées GPS dans la pose locale |
| Cycle Android | MainActivity, manifest | Installation ARCore, permissions, pause/reprise, session en mémoire uniquement, messages minimaux |
| Rendu de travail | app/render/Mesh, PetRenderer, Gl | Créature procédurale noire, yeux, poils géométriques, ombre, lumière ; modèle final non validé |
| Diagnostics | ArRenderer | Cadence approximative des callbacks et disponibilité GPS, sans coordonnées ni image ; pas une mesure GPU |
| Tests / build | tools/check-core.sh, CoreContractTest, .github/workflows/ci.yml | Contrats JVM, lint/build Android et artefact debug conditionnel |

## Preuves disponibles

- [Exécution initiale](https://github.com/goldaj/arpet/actions/runs/48338737271) : 14 contrats JVM réussis ; Android bloqué avant compilation par paquet SDK déprécié.
- [Exécution intermédiaire](https://github.com/goldaj/arpet/actions/runs/48339005462) : core réussi ; SDK non trouvé sur PATH Android.
- [Exécution corrigée](https://github.com/goldaj/arpet/actions/runs/48339171733), commit 07d505bb : 16 contrats JVM réussis, dont dix minutes de déplacement simulé, hystérésis, absence de sol, pause/reprise, réinitialisation et confidentialité GPS. Configuration SDK corrigée avec setup-android v4. L'état de compilation Android est à vérifier dans la CI ; ne pas déduire un APK de la présence du workflow.
- Aucun SDK Android disponible dans l'environnement local de cette session ; aucun essai d'émulateur ni téléphone réalisé. Les vérifications CI sont rattachées à leurs commits.

- [Build AR initial réussi](https://github.com/goldaj/arpet/actions/runs/48340035702), commit `900b16c` : tests, lint, compilation, artefact debug. Cela ne démontre ni fonctionnement sur téléphone ni qualité artistique.

## Variantes installables

Le propriétaire a demandé deux APK, dont un utilisable sur un appareil non certifié ARCore. Gradle isole maintenant `ar` et `simulation` : les classes AR et la dépendance ARCore sont exclusives à `ar` ; `core`, le rendu OpenGL et l'adaptateur GPS sont partagés. La simulation possède son propre package, un sol synthétique et des commandes de recette. [Mode d'emploi](SIMULATION.md). Les résultats de CI des deux variantes doivent être vérifiés avant de déclarer les APK disponibles.

## Risques et travaux suivants

1. Confirmer build Android/lint, corriger tout échec, produire et installer l'artefact debug. L'absence de téléphone n'empêche pas les travaux logiciels mais interdit une validation réelle.
2. Tester un émulateur AR compatible si disponible ; contrôler d'abord caméra, permissions, repère, sol, cycle de vie, stabilité et erreurs.
3. Sur Pixel 8a : mesurer la stabilité d'ancre et le suivi pendant dix minutes. Le choix du sol parmi les plans horizontaux est heuristique ; table/sol et absence de plan au-delà de la zone observée peuvent empêcher le suivi. En cas de perte, masquage et suspension ; la politique expérimentale de réapparition n'est pas une garantie de continuité.
4. Qualifier le rendu du pelage et la fluidité ; le candidat actuel n'est pas l'asset final et n'a pas été comparé sur téléphone à la maquette. L'image de référence originale n'est pas encore dans le dépôt. Ne pas imposer les chiffres de performance de la planche.
5. Affiner paramètres de rebond, pose initiale, relocalisation, distances et seuils de recette selon résultats. Les distances approuvées restent centralisées dans PetTuning ; pas d'IA, d'arrière-plan, d'interaction, de stockage ou de multijoueur.
6. Maintenir les tickets de la backlog ouverts jusqu'aux preuves adaptées ; revue du propriétaire et CI avant fusion de la branche, aucune livraison publique.

Les essais de recette sont dans [RECETTE_POC.md](RECETTE_POC.md).

## Itération V2 — rendu

Demande utilisateur : augmenter le réalisme des poils après essai du premier APK. La géométrie pure Java `FurGeometry` et les budgets `FurQuality` sont séparés du rendu GL. Deux couches de rubans croisés, courbure, tonalités et éclairage dédiés ; géométrie générée à la sélection du niveau et réutilisée. Les deux APK partagent PetRenderer ; le sélecteur est exclusif à la simulation. Les tests JVM vérifient les budgets croissants, la reproductibilité, les normales, la variation de teinte et l'enveloppe nominale des poils. Aucun achat, asset externe, changement de gameplay ou prétention de validation physique. La V2 est identifiée par versionCode 2 / versionName 0.2.0-dev.

La recette doit comparer visuellement les trois niveaux, vérifier les transitions et la fluidité sur Redmi puis refaire les mesures en AR sur Pixel. La qualité finale reste ouverte.

## AR Lite V2 et dimension partagée

V1 approuvée par le propriétaire ; V2 autorisée. Branche empilée `feat/ar-lite-v2`, trois APK, diamètre 48 cm dans PetTuning (contre 24 cm dans les builds antérieurs). Odométrie piétonne locale, source de pas matérielle ou accéléromètre filtré, interpolation sans extrapolation, intégration avec le contrôleur existant. Tests et limites dans [AR_LITE.md](AR_LITE.md). Pas de preuve de promenade physique ni correction visuelle en V2.

## AR Lite V3 et locomotion partagée

Retour utilisateur V2 : rebonds trop rapides et passages sur le propriétaire. Nouveau rayon autonome/cible 2 m ; dépassement transitoire visible, rattrapage anticipé, zone personnelle estimée et contrôle des segments. Correction visuelle locale avec capture GL basse résolution, traitement asynchrone, compensation orientation et fusion des pas. Les 50 tests synthétiques sont réussis sur cd6c615 ; voir AR_LITE.md pour les preuves et limites. Pas de validation sur Redmi de V3 ni sur Pixel.

## AR Lite V4 — navigation et mode fixe (10 décembre 2026)

Branche `feat/ar-lite-v4`, empilée sur V3. Contrat `Ground.canOccupy`, contrôle du trajet entier, détour local et temporisation en blocage, verrou de locomotion dans `PetController`. `ObstacleInference` et `ObstacleMemory` réutilisent les matches du correcteur visuel existant, avec confirmations et expiration. Interface Lite : Vision et Mode libre/fixe. Voir [AR_LITE.md](AR_LITE.md). Aucun test réel V4, aucune carte sémantique du décor ni détection d'obstacle fournie par le backend ARCore.

## Correctif Lite V4.1 (10 décembre 2026)

Incident de déplacement apparent au repos en mode fixe, cause exacte non instrumentée. Correctifs limités au backend Lite : confirmation de pas et indices d'immobilité, historique d'odométrie, rejet de dérive visuelle non corroborée et lissage borné, synchronisation approximative de la pose avec la texture caméra, préservation de l'ancre lors de calibration/contexte GL, diagnostics distincts. AP-LITE-006 reste en validation physique. Voir [AR_LITE.md](AR_LITE.md).

## Correctif Lite V4.2 (10 décembre 2026)

AP-LITE-007 : remplacer la correction fractionnaire cumulative dans le cas où une référence locale est reconnue, par une pose relative à cette référence (translation horizontale et variation de hauteur). Modules LocalGroundAnchor, AnchorTrack, AnchoredPose ; suivi asynchrone borné, transfert de référence et repli continu. Conserver les protections V4.1 en secours. Aucun changement de comportement, diamètre 48 cm, rayon 2 m. Validation physique ouverte ; détails dans AR_LITE.md.

## Lite V5 — monde et placement tactile

AP-LITE-008 : `PlanarPatchMatcher`, références visuelles retenues, registre de poses monde, `MatchedPreview` synchronise acquisition et pose résolue ; `FixedPlacement` applique le toucher seulement en Fixe. Aucun changement de rayon 2 m ou diamètre 48 cm. Tests JVM : 80 réussis sur 7364694 ; validation matérielle ouverte. Voir AR_LITE.md.

## Révision unifiée du 10 décembre 2026

La référence de développement est désormais `develop` et le livrable unique `arpet-unified.apk`, avec menu ARCore / Simulation / Lite. Les procédures par APK/branche précédentes sont historiques. ARCore optionnel au niveau de l'installation ; sélection et permissions propres à chaque mode. La correction Lite V5.1 rend Vision facultative et conserve caméra/ancre lors d'une perte de repères. Voir [UNIFIED.md](UNIFIED.md) et [AR_LITE.md](AR_LITE.md). Recettes matérielles ouvertes.
