# AR Lite — mode expérimental pour appareil non certifié ARCore

Décision du 9 décembre 2026 : réaliser par incréments, sans remplacer ni dégrader l'APK ARCore et sans prétendre valider le POC principal sur l'ancien appareil. Partager l'avatar, le rendu et les comportements existants. Branche `feat/ar-lite-v1` issue de `feat/poc-foundation`, PR empilée vers cette dernière.

## Trois étapes de référence

| ID | Étape | Périmètre | État |
| --- | --- | --- | --- |
| AP-LITE-001 | V1 | Caméra arrière réelle, orientation Android fusionnée, plan horizontal artificiel et compagnon V2 animé, position du propriétaire fixe | Implémenté ; compilation/recette physique à vérifier |
| AP-LITE-002 | V2 | Estimation des déplacements, promenade et rattrapage du propriétaire (capteurs, éventuellement contexte GPS) | À faire après validation V1 |
| AP-LITE-003 | V3 | Analyse visuelle et correction de dérive, suivi d'images/points à qualifier | À faire après V2 |

## Architecture V1

- Variante Gradle `lite`, applicationId `fr.arpet.app.lite`, aucun SDK ARCore. Caméra seule comme permission runtime ; aucune localisation ni reconnaissance d'activité à ce stade. Les deux autres variantes gardent leur fonctionnement.
- `LiteCamera` : Camera2, caméra arrière, preview SurfaceTexture directe vers OpenGL ES, pas de capture, stockage ou réseau. Optique approximative déduite des caractéristiques caméra, recadrage centre.
- `LitePoseSource` : point de remplacement pour V2/V3. `OrientationPoseSource` utilise le vecteur de rotation jeu (gyroscope/accéléromètre fusionnés) ou le vecteur de rotation standard en repli ; aucune intégration d'accélération, position horizontale fixée à (0,0).
- `LiteGeometry` : matrices caméra/projection, correction du recadrage et de la rotation déjà appliquée par SurfaceTexture, intersection du rayon central avec y=0. L'optique est approximative ; centre optique, distorsion, décalage entre capteur et caméra, dérive et synchronisation réelle restent à éprouver.
- `LiteWorld` : placement initial dans l'anneau 0,7–2 m en visant le sol, puis même PetController (24 cm, comportements et rayons inchangés). Le sol artificiel est considéré plat et infini ; aucun obstacle ni mesure de profondeur. Le rattrapage du propriétaire ne peut pas être validé en V1 (position du propriétaire fixe).
- `LiteRenderer` et `LiteCameraTexture` composent l'image réelle et le même PetRenderer, PetPose et pelage V2. Niveau Léger par défaut pour ce mode de test, sans modifier le niveau Détaillé de l'APK ARCore. Le mouvement est indépendant des rotations de la caméra.
- Cycle premier plan seulement : arrêt caméra/capteurs/rendu en arrière-plan, nouvelle pose fixe et replacement au retour. Aucune sauvegarde de caméra ou coordonnées. Perte de flux ou orientation périmée : animal masqué, simulation suspendue.

## Installation et recette V1 sur Redmi

Télécharger l'artefact `arpet-lite-v1` de la CI et extraire l'APK. Trois packages indépendants peuvent coexister. Autoriser ponctuellement l'installation de cette application de test et la caméra ; aucune demande ARCore.

1. Rester sur place, au-dessus d'un sol plat bien éclairé et sans obstacle. Tenir le téléphone à hauteur confortable ; régler le curseur de hauteur (0,65–1,85 m, défaut 1,25 m).
2. Viser un point du sol à environ 1 à 2 m devant soi ; l'animal apparaît automatiquement à l'intersection du regard avec le plan estimé, si la distance entre dans l'anneau prévu. Au besoin, toucher **Replacer** pour recommencer.
3. En restant à la même position et à hauteur constante, tourner et incliner doucement le téléphone. Vérifier que la caméra est orientée normalement et que le personnage se comporte comme un objet dans un repère horizontal, non comme un autocollant à l'écran. Il peut aussi sortir du champ de vue en se promenant.
4. Observer respiration, clignement, rebonds normaux et repos ; rebond rapide partagé mais non provoqué par marche physique en V1. Vérifier la lisibilité, le sol apparent et les ombres.
5. Mettre l'application en arrière-plan et vérifier le retour propre, la demande de placement et l'arrêt du flux. Refuser la permission caméra puis réessayer. Noter écran noir, image tournée, artefacts de perspective ou de rendu, chauffe, crashs.

**Limites attendues :** aucune détection réelle du sol ; si l'utilisateur avance ou bouge son centre de caméra, le rendu glisse par rapport au monde réel. Le sol ne s'adapte ni à sa hauteur réelle automatiquement ni au relief. Pas de SLAM, suivi visuel, géolocalisation, mesure de translation, correction de dérive, suivi des pas ou validation de promenade. Les tests JVM vérifient les maths, pas la synchronisation caméra/capteurs ni le fonctionnement matériel. V2 et V3 restent à développer explicitement après retour V1.

Références : [Camera preview](https://developer.android.com/media/camera/camera2/camera-preview), [SensorManager](https://developer.android.com/reference/android/hardware/SensorManager), [CameraCharacteristics](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics), [SurfaceTexture](https://developer.android.com/reference/android/graphics/SurfaceTexture).
