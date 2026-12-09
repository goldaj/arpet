# AR Lite — mode expérimental pour appareil non certifié ARCore

Décision du 9 décembre 2026 : réaliser par incréments, sans remplacer ni dégrader l'APK ARCore et sans prétendre valider le POC principal sur l'ancien appareil. Partager l'avatar, le rendu et les comportements existants. V1 : branche `feat/ar-lite-v1` et PR #2. V2 : branche `feat/ar-lite-v2` empilée sur V1, sans modifier son APK de référence.

## Trois étapes de référence

| ID | Étape | Périmètre | État |
| --- | --- | --- | --- |
| AP-LITE-001 | V1 | Caméra arrière réelle, orientation Android fusionnée, plan horizontal artificiel et compagnon V2 animé, position du propriétaire fixe | Validé par le propriétaire sur son téléphone |
| AP-LITE-002 | V2 | Estimation des déplacements, promenade et rattrapage du propriétaire (capteurs, éventuellement contexte GPS) | Implémenté ; CI et recette sur téléphone à confirmer |
| AP-LITE-003 | V3 | Analyse visuelle et correction de dérive, suivi d'images/points à qualifier | À faire après V2 |

## Architecture V1 (historique)

- Variante Gradle `lite`, applicationId `fr.arpet.app.lite`, aucun SDK ARCore. Caméra seule comme permission runtime ; aucune localisation ni reconnaissance d'activité à ce stade. Les deux autres variantes gardent leur fonctionnement.
- `LiteCamera` : Camera2, caméra arrière, preview SurfaceTexture directe vers OpenGL ES, pas de capture, stockage ou réseau. Optique approximative déduite des caractéristiques caméra, recadrage centre.
- `LitePoseSource` : point de remplacement pour V2/V3. `OrientationPoseSource` utilise le vecteur de rotation jeu (gyroscope/accéléromètre fusionnés) ou le vecteur de rotation standard en repli ; aucune intégration d'accélération, position horizontale fixée à (0,0).
- `LiteGeometry` : matrices caméra/projection, correction du recadrage et de la rotation déjà appliquée par SurfaceTexture, intersection du rayon central avec y=0. L'optique est approximative ; centre optique, distorsion, décalage entre capteur et caméra, dérive et synchronisation réelle restent à éprouver.
- `LiteWorld` : placement initial dans l'anneau 0,7–2 m en visant le sol, puis même PetController (24 cm, comportements et rayons inchangés). Le sol artificiel est considéré plat et infini ; aucun obstacle ni mesure de profondeur. Le rattrapage du propriétaire ne peut pas être validé en V1 (position du propriétaire fixe).
- `LiteRenderer` et `LiteCameraTexture` composent l'image réelle et le même PetRenderer, PetPose et pelage V2. Niveau Léger par défaut pour ce mode de test, sans modifier le niveau Détaillé de l'APK ARCore. Le mouvement est indépendant des rotations de la caméra.
- Cycle premier plan seulement : arrêt caméra/capteurs/rendu en arrière-plan, nouvelle pose fixe et replacement au retour. Aucune sauvegarde de caméra ou coordonnées. Perte de flux ou orientation périmée : animal masqué, simulation suspendue.

## Installation et recette V1 sur Redmi (historique)

Télécharger l'artefact `arpet-lite-v1` de la CI et extraire l'APK. Trois packages indépendants peuvent coexister. Autoriser ponctuellement l'installation de cette application de test et la caméra ; aucune demande ARCore.

1. Rester sur place, au-dessus d'un sol plat bien éclairé et sans obstacle. Tenir le téléphone à hauteur confortable ; régler le curseur de hauteur (0,65–1,85 m, défaut 1,25 m).
2. Viser un point du sol à environ 1 à 2 m devant soi ; l'animal apparaît automatiquement à l'intersection du regard avec le plan estimé, si la distance entre dans l'anneau prévu. Au besoin, toucher **Replacer** pour recommencer.
3. En restant à la même position et à hauteur constante, tourner et incliner doucement le téléphone. Vérifier que la caméra est orientée normalement et que le personnage se comporte comme un objet dans un repère horizontal, non comme un autocollant à l'écran. Il peut aussi sortir du champ de vue en se promenant.
4. Observer respiration, clignement, rebonds normaux et repos ; rebond rapide partagé mais non provoqué par marche physique en V1. Vérifier la lisibilité, le sol apparent et les ombres.
5. Mettre l'application en arrière-plan et vérifier le retour propre, la demande de placement et l'arrêt du flux. Refuser la permission caméra puis réessayer. Noter écran noir, image tournée, artefacts de perspective ou de rendu, chauffe, crashs.

**Limites attendues :** aucune détection réelle du sol ; si l'utilisateur avance ou bouge son centre de caméra, le rendu glisse par rapport au monde réel. Le sol ne s'adapte ni à sa hauteur réelle automatiquement ni au relief. Pas de SLAM, suivi visuel, géolocalisation, mesure de translation, correction de dérive, suivi des pas ou validation de promenade. Les tests JVM vérifient les maths, pas la synchronisation caméra/capteurs ni le fonctionnement matériel. Ces limites concernent V1 ; V2 ajoute l'estimation des déplacements, V3 demeure à faire.

Références : [Camera preview](https://developer.android.com/media/camera/camera2/camera-preview), [SensorManager](https://developer.android.com/reference/android/hardware/SensorManager), [CameraCharacteristics](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics), [SurfaceTexture](https://developer.android.com/reference/android/graphics/SurfaceTexture).

## Architecture et recette V2 — après validation de V1

Le propriétaire a validé V1 et autorisé V2 le 9 décembre 2026. Il a également demandé de doubler le diamètre du compagnon partagé de 24 à **48 cm**, pelage compris, sans modifier le rayon de 3 m, ni les seuils et vitesses de locomotion. Les trois APK issus de la branche V2 utilisent désormais ce diamètre via PetTuning.DIAMETER ; les anciens APK restent inchangés.

- `StepPoseSource` compose le capteur d'orientation de V1 et une odométrie piétonne. Il privilégie le détecteur de pas matériel (autorisation facultative d'activité physique sur Android 10+), sinon utilise l'accéléromètre avec filtrage de la gravité, hystérésis, cadence minimale et confirmation de deux impulsions. Les deux sources ne sont jamais intégrées simultanément.
- `StepOdometer` transforme chaque pas accepté en translation horizontale de longueur réglable (défaut 0,70 m ; plage 0,35–1,05 m) selon l'orientation de la caméra à la date du pas, grâce à l'historique court des orientations. Interpolation jusqu'à l'extrémité du pas sur 220 ms ; aucun mouvement extrapolé entre deux pas. Il suppose que l'utilisateur avance dans la direction du téléphone. Regarder de côté en marchant, marcher en crabe ou à reculons n'est pas correctement pris en compte.
- Les rotations sans pas ne changent pas la position estimée. Le repère du sol est toujours artificiel ; le rattrapage utilise le même contrôleur, seuil 2,5 m, reprise vers 1,5 m, cible 3 m, pas de téléportation systématique.
- L'écran montre la source de pas, le compteur, le trajet cumulé et la distance estimée au compagnon, son état et une indication s'il sort du champ. La hauteur du téléphone reste réglable. Le bouton Replacer fait réapparaître le compagnon à un nouveau point du sol dans la zone préférentielle autour de la position courante estimée ; il ne corrige pas la position réelle.
- Sans GPS, caméra de suivi visuel, réseau ou stockage : aucun besoin d'autorisation de localisation. Un nouvel accès caméra/activité physique peut suspendre puis réinitialiser la session conformément au cycle premier plan. Si le détecteur matériel est absent ou refusé, l'accéléromètre prend le relais ; sans capteur exploitable le mode orientation seule demeure disponible.
- La direction absolue du game rotation vector est arbitraire et dérive ; les pas ne mesurent ni une distance exacte ni une translation du téléphone sans pas. Pas de correction de dérive, de synchronisation visuelle ou de SLAM en V2. V3 doit corriger ces limites ; ne pas annoncer un suivi 6DoF.

### Test utilisateur V2

1. Installer `arpet-lite-v2.apk` (même package Lite, versionCode 3). Autoriser caméra et, si proposé, activité physique. L'accéléromètre est le repli en cas de refus. Si la clé de signature debug a changé, désinstaller uniquement l'ancien Lite.
2. Sur un sol plat, dégagé et sûr, régler la hauteur et viser le sol. Vérifier la taille de 48 cm.
3. Tourner sur place sans marcher : le compteur devrait rester stable, hormis faux positifs éventuels du détecteur. L'animal peut se déplacer de façon autonome.
4. Avancer de quelques pas en tenant le téléphone dans la direction de marche, puis s'arrêter pour regarder le compagnon. Tester la promenade et le rattrapage ; noter les distances affichées et l'absence de mouvement extrapolé après arrêt.
5. Pour calibrer le pas, marcher sur 10 m mesurés et diviser 10 par le nombre de pas détectés ; régler la longueur du pas. Observer un retour en sens inverse (se retourner avant de marcher), les erreurs de position et le placement de l'avatar.
6. Tester refus de permission, pause/reprise et bouton Replacer. Ne pas marcher dans la circulation ni regarder l'écran en continu pendant un déplacement.

Ne pas confondre les tests synthétiques avec la recette V2 réelle. AP-LITE-003 reste à faire après validation V2.

Références : [capteurs de mouvement et détection de pas](https://developer.android.com/develop/sensors-and-location/sensors/sensors_motion), [vecteur de rotation jeu](https://developer.android.com/develop/sensors-and-location/sensors/sensors_position).
