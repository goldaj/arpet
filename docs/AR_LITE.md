# AR Lite — mode expérimental pour appareil non certifié ARCore

## Version actuelle · 12 décembre 2026

[APK unifié 0.9.7-dev](UNIFIED.md) · [Mesures, vidéo et limites](DIAGNOSTIC.md) · [Reprise 0.8](REPRISE.md) · [Tickets](BACKLOG.md#backlog-prioritaire-de-reprise-du-poc)

Le travail se concentre sur le téléphone existant. Ouvrir **AR Lite** puis **Réglages** et ajuster la hauteur de l’objectif. Le curseur couvre 0,65 à 1,85 m. Régler la longueur des pas si elle est connue. Vision fonctionne sans autorisation de pas. Lite n’utilise ni localisation, ni service ARCore. Les références photographiques restent en mémoire pendant la scène. Le journal local conserve les mesures et la géométrie. Seule la commande vidéo explicite enregistre l’écran.

En **Fixe**, choisir un appui sur le sol en touchant l’image. Le corps garde sa position et son cap. Le regard, la respiration, les paupières et la fin d’un bond restent animés. Replacer vise le centre. Un changement de hauteur réétalonne le suivi et conserve le compagnon. En **Libre**, le toucher de la scène est inactif et Replacer demande explicitement une nouvelle apparition au sol. Une pause ou une reprise du flux conserve la session tant que l’activité existe. Menu ou recréation de l’activité ouvre une nouvelle session au prochain lancement.

**[Essai en Libre et correctifs 0.9.7](ESSAIS_097.md)**. **Tracés → Tout** affiche la carte avec les calculs et les traits 2D et 3D. Les boutons suivent l’ordre Tout, Contours, Calculs, Carte. Les mesures détaillées défilent indépendamment de la scène. Les [hypothèses de correction distante](RECALAGE_DISTANT.md) restent à évaluer.

**[Essais extérieurs et intérieurs 0.9.6](ESSAIS_096.md)**. Le chevron indique la direction du centre de la boule quand il sort du cadre. Il est double si le centre se trouve derrière la caméra. Il suit la projection estimée, y compris sans repères récents. À l’amorçage en Libre, un appui de remplacement proche du centre peut entrer dans la zone préférée. Aucune correction de position pour recentrer le compagnon.

**[Carte locale et navigation 0.9.5](CARTE_LITE.md)**. **Tracés → Carte** montre où sont estimés les montants confirmés. Le compagnon peut les contourner en mode Libre et attendre si le passage se ferme. Il reste sur son ancre en Fixe. Un retour validé, une perte longue ou une modification de la hauteur initiale invalident la carte. La reconnaissance des meubles, les volumes et l’occultation réelle restent ouverts.

**[Contours et vues successives 0.9.4](SCENE_LITE.md)**. La détection explore aussi le haut et les côtés de l’image, même si le sol manque. Les tracés distinguent les bords vus en 2D et les arêtes reconstruites à partir de trois points de vue ou plus. Des arêtes déjà triangulées peuvent aider la prochaine mesure locale lors d’un rejet. La caméra reste monoculaire, sans reconnaissance sémantique ou preuve de profondeur absolue. La recette physique est ouverte.

**[Tours et glissement 0.9.3](ORBITE_LITE.md)**. La position horizontale est estimée pour l’image affichée. Les accélérations selon les deux axes du sol corrigent brièvement une vitesse mesurée par la vision. En cas de rejet isolé, le suivi peut relier deux déplacements cohérents ou comparer à la dernière image résolue. Une ancienne référence protégée peut retrouver la caméra malgré des mesures locales intercalées. La position du compagnon en Fixe reste inchangée. Essai reçu le 12 décembre. Une dérive reste signalée et les bords visibles manquent au diagnostic.

**[Descente et remontée 0.9.2](HAUTEUR_LITE.md)**. Régler la hauteur de départ une fois, depuis le sol jusqu’à l’objectif. Garder ce réglage pendant le déplacement. Une recherche conjointe de déplacement et de changement d’échelle prend le relais quand la recherche simple est insuffisante. Une prédiction inertielle de la hauteur est possible pendant une seconde au maximum depuis le dernier suivi confirmé. La distance principale va de l’objectif au centre nominal du compagnon. Dans Mesures, Sol indique la séparation horizontale, h la hauteur calculée et « hauteur inertielle » un relais récent.

**[Mémoire locale 0.9.1](MEMOIRE_LITE.md)**. Après rupture du suivi initial, jusqu’à quatre vues confirmées servent de référence dans la scène. Deux correspondances successives doivent retrouver la même vue avec un déplacement compatible. « Vue retrouvée » indique la correction progressive de la caméra. Le flou et les changements de cadrage peuvent la retarder ou l’empêcher. Un changement de hauteur de référence vide ces vues. L’accélération verticale vérifie la variation de hauteur estimée par la vision. Le détecteur de pas tardif peut confirmer une impulsion récente pendant la marche.

**Mesures** indique le nombre de vues locales et de retours confirmés. Le panneau sépare déplacement brut, position corrigée, centre de marche, hauteur et âge. Les distances brutes et corrigées sont des normes depuis l’origine locale. Les variations d’ancre et de cap décrivent le compagnon dans cette scène. Pour vérifier le calage physique, comparer son point d’appui au même détail réel du sol. Le panneau se replie pour dégager la vue.

La caméra reste active en cas de perte visuelle. Sans texture ou sans variation observable, les pas seuls ne permettent pas de déduire le sens de marche. Le système privilégie la dernière direction observée pendant un court délai et limite ensuite le déplacement estimé. Revenir vers une vue connue peut restaurer la correction. La reprise de l’orientation du téléphone reste incertaine après une interruption. Une image périmée ne peut pas servir au placement.

**Retour sur 0.8**. L’appui ne suit pas le sol pendant une approche et un tour. La caméra peut rester à la même position virtuelle malgré le déplacement réel. Le diagnostic d’ancre seule ne suffit pas à vérifier l’immersion.

**Suivi 0.9**. Le calcul essaie un contraste local renforcé quand les détails distincts sont rares et dépassent le bruit. Les répétitions détectables, l’absence de texture et les correspondances insuffisantes restent des motifs de refus. Après un changement de vue hors des références protégées, une paire récente peut fournir un déplacement relatif. Le panneau indique « suivi local ». La paire est abandonnée à l’interruption. Elle ne modifie ni l’origine, ni les références protégées, ni le compagnon. Les déplacements sans image exploitable restent inconnus. Le retour dans une vue connue peut corriger une dérive.

**Tracés** montre en temps réel les mesures utilisées. Le temps affiché à gauche est celui du journal. Contrôler le glissement de la croix jaune sur un joint ou une marque physique. Comparer les périodes de calcul et les variations d’angle et de position dans [le journal de session](DIAGNOSTIC.md).

## Historique des versions V1 à V5.1

Décision du 9 décembre 2026 : réaliser par incréments, sans remplacer ni dégrader l'APK ARCore et sans prétendre valider le POC principal sur l'ancien appareil. Partager l'avatar, le rendu et les comportements existants. V1 : branche `feat/ar-lite-v1` et PR #2. V2 : branche `feat/ar-lite-v2` (PR #3) empilée sur V1. V3 : branche `feat/ar-lite-v3` empilée sur V2. V4 : branche `feat/ar-lite-v4` empilée sur V3, suite aux retours utilisateur du 10 décembre. Les APK historiques restent inchangés.

## Trois étapes initiales et itérations

| ID | Étape | Périmètre | État |
| --- | --- | --- | --- |
| AP-LITE-001 | V1 | Caméra arrière réelle, orientation Android fusionnée, plan horizontal artificiel et compagnon V2 animé, position du propriétaire fixe | Validé par le propriétaire sur son téléphone |
| AP-LITE-002 | V2 | Estimation des déplacements, promenade et rattrapage du propriétaire (capteurs, éventuellement contexte GPS) | Essayé par le propriétaire ; retours de locomotion repris en V3 (pas d'acceptation V2 globale déclarée) |
| AP-LITE-003 | V3 | Analyse visuelle et correction de dérive, suivi de points au sol estimé | Essayé par le propriétaire ; retours de navigation repris en V4 |
| AP-LITE-004 | V4 | Obstacle probable, marge de passage, contournement local et attente dans les espaces étroits | En validation logicielle/matérielle |
| AP-LITE-005 | V4 | Mode fixe/libre, temporaire pour les tests d'ancrage | En validation logicielle/matérielle |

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

**Limites attendues :** aucune détection réelle du sol ; si l'utilisateur avance ou bouge son centre de caméra, le rendu glisse par rapport au monde réel. Le sol ne s'adapte ni à sa hauteur réelle automatiquement ni au relief. Pas de SLAM, suivi visuel, géolocalisation, mesure de translation, correction de dérive, suivi des pas ou validation de promenade. Les tests JVM vérifient les maths, pas la synchronisation caméra/capteurs ni le fonctionnement matériel. Ces limites concernent V1 ; V2 ajoute l'estimation des déplacements, V3 ajoute le correcteur visuel décrit ci-dessous.

Références : [Camera preview](https://developer.android.com/media/camera/camera2/camera-preview), [SensorManager](https://developer.android.com/reference/android/hardware/SensorManager), [CameraCharacteristics](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics), [SurfaceTexture](https://developer.android.com/reference/android/graphics/SurfaceTexture).

## Architecture et recette V2 — historique, après validation de V1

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

Ne pas confondre les tests synthétiques avec la recette V2 réelle. Le propriétaire a essayé V2 puis autorisé V3 avec corrections ; aucune acceptation intégrale de V2 n'est présumée.

Références : [capteurs de mouvement et détection de pas](https://developer.android.com/develop/sensors-and-location/sensors/sensors_motion), [vecteur de rotation jeu](https://developer.android.com/develop/sensors-and-location/sensors/sensors_position).

## Architecture et recette V3 — retour utilisateur du 9 décembre 2026

**Décisions du propriétaire :** ralentir les rebonds trop rapides et les promenades difficiles à suivre ; éviter les passages sur/à travers le propriétaire ; rayon de promenade autonome ramené de 3 à **2 m**. En déplacement, le compagnon accélère pour anticiper ou corriger un dépassement ; **ne jamais le masquer uniquement parce qu'il dépasse 2 m**. Le diamètre reste 48 cm. Les réglages numériques ci-dessous sont une proposition de réalisation à valider sur téléphone, pas des valeurs supplémentaires arbitrées par le propriétaire.

### Moteur partagé

- `PetTuning` : rayon 2 m, zone privilégiée 0,90–1,65 m ; rattrapage à 1,75 m, anticipé dès 1,45 m lorsque le propriétaire s'éloigne ; retour vers 1,25 m. Promenade normale 0,45 m/s (au lieu de 0,72), période de rebond 0,95 s (au lieu de 0,48). Rattrapage jusqu'à 2,25 m/s, période 0,75 s (au lieu de 0,32). Excursions autonomes d'au plus 0,80 m par destination, pauses de 2,6–5,2 s et repos de 3–8 s.
- `PersonalSpace` teste toute la trajectoire, pas seulement la destination. Distance minimale centre-à-centre de 0,90 m, compte tenu du gabarit du compagnon ; anticipation de retrait à 1,25 m lorsque le propriétaire approche, avec préférence latérale si possible. Mémoire courte de direction de 0,55 s entre deux pas. En cas de chevauchement déjà subi (par exemple déplacement soudain du propriétaire), retrait progressif et masquage de proximité uniquement tant que le centre est dans la zone d'exclusion. Jamais de masquage à cause du rayon supérieur, jamais de téléportation systématique.
- Ces règles sont évaluées dans le repère estimé : elles ne garantissent pas une distance métrique ni une collision physique réelle. Le compagnon peut sortir du champ de caméra et, temporairement, dépasser 2 m lorsque le propriétaire avance plus vite que lui ; son rattrapage reste visible si la caméra le cadre et si le suivi/sol sont fiables.

### Correction visuelle locale

- `VisualFrameReader` prélève uniquement l'image réelle, avant dessin du compagnon, via une texture OpenGL de 128×192 pixels convertie en gris. Au plus un prélèvement tous les 140 ms, un calcul à la fois sur un worker dédié (`VisualWorker`), sans file d'attente d'images. Calcul interrompu et données transitoires libérées à la pause/réinitialisation. Aucune sauvegarde ni transmission des images.
- `GroundFlow` sélectionne des points texturés répartis sur l'image, les apparie entre deux images par comparaison locale, utilise l'orientation capteur et la géométrie du sol supposé pour compenser les rotations, rejette les correspondances ambiguës par contrôle inverse et consensus spatial. Repli si sol uniforme, images trop différentes, mouvement excessif ou données périmées.
- `VisualOdometry` corrige l'écart de translation entre vision et pas lorsque la mesure est fiable : gain expérimental 82 %, erreur par observation bornée à 0,65 m, correction affichée limitée à 0,80 m/s. Sans mesure fiable, les pas servent de secours ; aucune position absolue, carte, relocalisation persistante, fermeture de boucle ou SLAM. La hauteur du téléphone est supposée constante ; les changements de hauteur, obstacles, motifs répétés et éclairage peuvent fausser l'estimation. Synchronisation et performance matérielles à éprouver.
- `LiteRenderer` utilise le repère corrigé pour la caméra et le contrôleur. Diagnostic : distance estimée / 2 m, état, pas, nombre de repères visuels fiables ou indication de repli. Interrupteur Correction visuelle pour comparer avec les pas seuls. Pas de nouvelle permission, ni d'ARCore ou GPS.

### Vérification V3 sur le Redmi

1. Installer `arpet-lite-v3.apk` (package identique aux versions Lite précédentes, versionCode 4). Caméra et activité physique facultative comme V2. Si signature debug différente, désinstaller seulement l'ancien Lite.
2. Sur un sol plat texturé et dégagé, ajuster la hauteur ; rester immobile, observer la vitesse des rebonds et la distance. Viser initialement à environ 1–1,6 m.
3. Tourner sur place, puis marcher lentement quelques mètres dans une zone sûre en gardant la hauteur du téléphone stable. Observer les repères visuels et comparer la dérive avec correction activée/désactivée ; s'arrêter pour regarder l'écran.
4. S'approcher du compagnon : il doit préférer s'écarter et ne pas traverser le disque personnel estimé. Vérifier la réaction en cas de contact subi.
5. S'éloigner du compagnon : il accélère avant 2 m ; si temporairement au-delà, il reste dessiné lorsqu'il est dans le champ et le suivi est fiable, puis revient. Ne pas confondre hors champ, masquage de proximité et perte de suivi.
6. Tester une surface peu texturée, une interruption d'application et Replacer. Contrôler chauffe, fluidité et stabilité. Noter les éventuelles dérives, sans enregistrer ni partager de coordonnées/images de tiers.

### Preuve logicielle

[CI du commit cd6c615](https://github.com/goldaj/arpet/actions/runs/48415700160) : 50 contrats JVM réussis (20 core, 5 simulation, 4 pelage, 7 V1, 6 V2, 8 V3). Dans le scénario synthétique de marche de 60 s à pas de 0,70 m toutes les 0,50 s, 1 200/1 200 échantillons dans le rayon de 2 m ; séparation maximale 1,48 m. Un autre scénario force un dépassement et vérifie que le compagnon reste visible, revient et ne se téléporte pas. Les images synthétiques testent translation, rotation, points aberrants, absence de texture et correction progressive ; 31 repères cohérents sur le cas de translation. Ce ne sont pas des mesures du Redmi. AP-LITE-003 reste en validation physique ; POC ARCore toujours non validé sur Pixel 8a.

## V4 — retours du 10 décembre 2026 : obstacles et ancrage fixe

Le propriétaire observe des sauts au niveau d'obstacles et des difficultés en espace restreint. Il demande aussi une commande temporaire pour bloquer ou autoriser les déplacements du compagnon. Le rayon autonome reste 2 m, le diamètre 48 cm et le rattrapage reste visible au-delà de 2 m si le suivi est fiable. V4 est une itération expérimentale Lite ; la navigation commune peut exploiter des informations d'obstacles, mais le backend ARCore principal ne fournit pas encore de carte d'obstacles. Ne pas assimiler cette estimation monoculaire à une détection de profondeur ou à une reconstruction du décor.

### Obstacle probable et navigation

- `GroundFlow` réutilise les correspondances visuelles déjà calculées. Lorsque le déplacement horizontal du téléphone est suffisamment établi par un consensus du sol et que des points fiables se déplacent plus vite dans l'image, `ObstacleInference` estime leur hauteur et leur projection horizontale (parallaxe, caméra à hauteur supposée constante). Elle rejette les petites translations, incohérences latérales, mauvaises correspondances, points trop hauts/éloignés ou trop proches du plan de sol.
- `ObstacleMemory` confirme une zone après au moins deux paires d'images distinctes, fusionne les observations proches (0,30 m), conserve au maximum 64 pistes locales et expire les observations confirmées après 9 s sans nouvelle preuve (candidats : 2 s). Elle utilise une marge d'environ 0,57 m entre le centre du compagnon et le point estimé : 0,312 m d'enveloppe (diamètre × 0,65) + 0,20 m d'incertitude du point + 0,06 m de marge. Valeurs initiales de développement, non arbitrées. Une zone inconnue n'est pas déclarée libre : elle n'est simplement pas exclue par cette estimation. Pas de représentation persistante ni de détection de tous les meubles, murs, personnes ou obstacles fins.
- `Ground.canOccupy` distingue le support du sol et la place disponible pour le gabarit. Les trajets sont échantillonnés tous les 5 cm. En promenade, choix de petites destinations admissibles dès 0,16 m, toujours dans la zone préférentielle et sans traverser l'espace personnel. Si aucune trajectoire ne convient, attente de 3 à 7 s. Si un rattrapage est bloqué, recherche de courts détours locaux (0,18/0,32/0,55 m) maintenus d'une frame à l'autre ; sans passage valide, arrêt des rebonds et nouvelle tentative après 1,1 s. Si l'estimation d'obstacle chevauche la position actuelle, immobilisation plutôt que téléportation. Pas de pathfinding global ni d'occlusion visuelle.
- Diagnostic Lite : nombre de zones d'obstacles probables, état d'attente si passage bloqué. Le bouton Vision contrôle correction visuelle et obstacles ; désactiver efface les zones probables. Les données restent en RAM, sans nouvelle permission ni stockage/réseau. Replacer, modification de hauteur et reprise de session réinitialisent la mémoire d'obstacles.

### Mode fixe / libre (test seulement)

Le bouton `Mode : libre` / `Mode : fixe` (libre par défaut) active ou désactive le déplacement autonome et le rattrapage, sans réinitialiser la position existante. En fixe : plus de rebond de locomotion ; respiration et clignements conservés, caméra et estimation de pose toujours actives. L'animal reste à la même position dans le repère estimé même si le propriétaire dépasse 2 m ; ce mode de diagnostic neutralise volontairement l'évitement de proximité et le suivi du propriétaire. La rotation du modèle peut encore suivre le regard du propriétaire. En repassant en libre, le contrôleur reprend depuis le même emplacement, sans téléportation. Une perte de suivi peut toujours masquer l'animal et le cycle de vie ou Replacer réinitialiser la session conformément à V3 ; ce n'est pas une persistance de l'ancrage.

### Recette Redmi

1. Installer `arpet-lite-v4.apk`, même package Lite (versionCode 5). Si clé debug différente, désinstaller seulement le Lite précédent. Démarrer en libre.
2. Sur un sol bien éclairé et texturé, viser une zone dégagée près d'un carton ou d'un meuble bas. Déplacer doucement le téléphone de côté en gardant sa hauteur stable (parallaxe), sans se rapprocher physiquement d'un obstacle. Observer les zones probables. Tester passage large puis passage étroit : l'animal doit préférer un trajet clair ou attendre, sans rebonds sur place.
3. Activer Fixe. Observer l'animal depuis plusieurs angles en restant dans une zone sûre. La position estimée de l'animal ne doit pas changer du fait de sa locomotion. Si l'animal glisse malgré le verrou, le problème vient du suivi estimé ou de la projection, pas de l'IA de promenade.
4. Repasser en Libre après s'être éloigné. Vérifier la reprise et le rattrapage depuis la position conservée. Comparer Vision activée/désactivée ; en désactivé, aucune zone d'obstacle visuelle n'est conservée.
5. Tester une surface uniforme, l'absence de mouvement, une chaise fine, un objet mobile, une faible lumière. Ne pas interpréter zéro obstacle probable comme zéro obstacle réel. Noter les faux positifs, faux négatifs, dérive et fluidité. Les tests synthétiques ne démontrent pas la détection sur appareil.

Le POC ARCore conserve son périmètre antérieur de détection du sol ; l'évitement d'obstacles sur ce backend devra être qualifié séparément.

## V4.1 — correctif stationnarité / mode fixe (10 décembre 2026)

**Incident utilisateur V4 :** compagnon semblant sauter vers le propriétaire en mode fixe, Vision activée, longueur de pas 0,70 m, hauteur estimée 1,10 m, propriétaire assis immobile. Non reproduit sur appareil par le développeur ; pas de trace de capteurs de cette session disponible. AP-LITE-006 : traiter et diagnostiquer les fausses translations sans désactiver le suivi en mode fixe.

### Analyse du code

Le verrou de locomotion dans `PetController` préserve les coordonnées de l'animal et produit une pose sans élévation de rebond. Le rendu peut cependant changer lorsque la pose estimée du téléphone change. En V4, un événement matériel de pas pouvait directement déclencher une translation de longueur de pas, et le correcteur visuel intégrait des écarts de manière répétée même sans déplacement confirmé. Le calcul historique d'un pas utilisait uniquement le dernier segment d'interpolation, y compris pour un horodatage antérieur ; le rendu associait par ailleurs l'orientation de l'image à une translation plus récente. Un changement de hauteur ou une recréation de la surface GL pouvait aussi réinitialiser la position. Ces chemins sont des causes possibles, pas l'identification certaine de la cause du saut observé.

### Correctifs

- `MotionEvidence` : historique court des variations de norme de l'accéléromètre ; classification repos/mouvement/indéterminé, jamais intégration de l'accélération. `HardwareStepGate` rejette les événements au repos et les événements isolés, en exigeant une cadence plausible. Le premier pas d'une nouvelle séquence peut donc être ignoré ; pas de rattrapage artificiel de deux pas d'un coup par ce filtre. Le détecteur logiciel de secours conserve son propre filtre de cadence.
- `StepOdometer` : historique borné des segments d'interpolation, pour consulter une position à la date d'une image sans lui attribuer un pas futur.
- `VisualMotionGate` : si les images restent quasi identiques (variation d'exposition tolérée), aucune translation visuelle ne doit être intégrée en l'absence de pas. Sans mouvement corroboré par l'accéléromètre, les faibles translations apparentes sont ignorées et une translation visuelle seule doit être cohérente sur trois paires successives. Les corrections restantes sont bornées à 0,35 m en attente et 0,50 m/s d'application ; perte de fiabilité/désactivation ne poursuit pas une correction en attente. L'offset déjà appliqué est conservé pour éviter un saut. Les observations retenues comme immobiles ne créent pas de nouvelles zones d'obstacles.
- Le rendu utilise la translation estimée à la date de l'image, comme son orientation. Le contrôleur utilise toujours la pose courante. Une recréation du contexte GL ne redémarre plus à elle seule le monde. Un réglage de hauteur en mode fixe conserve la position virtuelle (la projection verticale peut changer) ; Replacer et une nouvelle session restent des réinitialisations explicites.
- Diagnostics en mode fixe : déplacement de l'ancre virtuelle depuis son verrouillage (cm), translation estimée du téléphone depuis ce verrouillage (cm), numéro de session, pas acceptés/ignorés. Vision indique notamment « stabilisation au repos » lorsqu'une translation non corroborée est rejetée. Pas de coordonnées GPS, d'image ou de journal externe.
- Ces garde-fous sont des réglages expérimentaux visant la stabilité ; des mouvements réels très lents ou le début d'une marche peuvent être sous-estimés. L'orientation, la projection approximative, les mouvements de caméra non détectés et les faux positifs cohérents peuvent toujours causer de la dérive. La position réelle n'est pas mesurée directement ; mode fixe n'est pas un mode caméra gelée.

### Recette de non-régression

1. Installer l'APK Lite V4.1 (versionCode 6), régler hauteur 1,10 m, pas 0,70 m et Vision activée, placer le compagnon puis choisir Fixe. Rester immobile 30 à 60 s dans un environnement sûr. Vérifier absence de rebond ou translation apparente, ancre fixe 0 cm et stabilité du compteur de pas/translation estimée.
2. Si le phénomène se reproduit, noter les trois diagnostics et l'état Vision avant/après. Ancre fixe non nulle = problème de locomotion/verrou ; ancre 0 cm et téléphone qui change = estimation de translation ; ancre et téléphone stables mais image du compagnon qui change = orientation/projection ou autre problème de rendu à investiguer. Si le numéro de session change, la session de pose a été redémarrée.
3. Refaire le même test Vision désactivée, sans toucher Replacer. La vision ne pilote plus les corrections ; l'orientation et l'odométrie à pas restent actives. Comparer les résultats.
4. En Fixe, déplacer doucement la caméra, puis revenir : vérifier que le suivi continue et que le compagnon reste fixé dans le repère estimé. Régler la hauteur sans replacement, puis repasser Libre et vérifier le rattrapage normal et le rayon 2 m. Vérifier l'évitement des obstacles en Libre.

Tests JVM de signaux synthétiques et d'images, non équivalents à une recette sur Redmi. Aucun changement de diamètre (48 cm), rayon (2 m), animations, règle d'affichage en rattrapage ni périmètre ARCore.

## V4.2 — recalage local de la caméra sur le décor (10 décembre 2026)

**Retour utilisateur** : même en mode fixe, de légers mouvements de la main entraînent un glissement du compagnon vers le téléphone, avec des traversées apparentes d'obstacles. AP-LITE-007, dépendant de AP-LITE-006. L'ancre de locomotion et l'estimation de la caméra sont deux problèmes distincts. Aucune mesure de capteurs de cette session n'est disponible ; les défauts ci-dessous sont identifiés dans le code, pas confirmés comme causes exclusives sur le Redmi.

### Analyse et nouvelle méthode

- V4.1 : seuil de 3,5 cm par paire d'images sans mouvement corroboré, gain de correction de 82 %, corrections cumulatives et hauteur de caméra constante. Ces choix peuvent sous-estimer les petits déplacements réels sans pas, et laisser dériver le repère même avec l'animal verrouillé.
- V4.2 : `LocalGroundAnchor` sélectionne des points texturés répartis sur le sol supposé. `AnchorTrack` conserve une image de référence et y apparie les images suivantes avec vérification inverse, raffinement sous-pixel et ajustement robuste de la translation horizontale et de l'échelle (variation estimée de hauteur). Les observations doivent être suffisamment nombreuses et spatialement réparties ; les points aberrants sont rejetés.
- `AnchoredPose` applique la pose locale estimée à partir de cette référence (pas une somme de corrections atténuées). Le lissage temporel ne réduit pas durablement l'amplitude mesurée ; rotation fournie par les capteurs. Le même repère sert au rendu et au comportement. Une référence peut être renouvelée après un appariement réussi, en transférant la pose correspondante ; une perte brève ne la remplace pas. Après perte prolongée, une nouvelle référence peut être acquise dans le repère estimé de secours. Pas de relocalisation globale.
- Le calcul reste borné à une tâche visuelle simultanée, cadence de prélèvement au plus 10 Hz ; traitement local. Pas de nouvelles permissions, stockage ou réseau. En absence de repères suffisants, repli sur la pose estimée, avec continuité au changement de source. L'indicateur Vision affiche « ancrage local » et le nombre de correspondances retenues ; en Fixe, la hauteur estimée est aussi affichée.
- La position du compagnon reste verrouillée comme en V4.1. La hauteur réglée constitue l'échelle initiale, pas une mesure absolue. La caméra monoculaire ne fournit pas une profondeur certaine : sols sans texture, obstacles au premier plan, rotations importantes, perspective, échelle initiale erronée, mouvement rapide et perte de repères peuvent produire glissement ou décalage. La correction ne constitue ni SLAM 6DoF complet, ni occlusion réelle des meubles. L'évitement des obstacles V4 reste expérimental.

### Recette utilisateur

Installer `arpet-lite-v4.2.apk` (versionCode 7, même package). Placer le compagnon sur un sol texturé et dégagé. Choisir Fixe, Vision activée, hauteur 1,10 m et pas 0,70 m. Attendre « ancrage local ». Sans marcher, déplacer lentement le téléphone de 2–10 cm vers la gauche/droite, avant/arrière et en hauteur, puis revenir à la position initiale. Vérifier visuellement le contact au sol et le retour, le compteur de pas, le déplacement de l'ancre (0 cm attendu) et celui du téléphone (doit changer lors d'une translation réelle). Répéter plusieurs fois. Tester aussi le passage en Libre et une marche dans une zone sûre. La recette matérielle reste ouverte ; ne pas assimiler les tests synthétiques à une preuve d'ancrage physique ou de détection d'obstacles.

## V5 — ancrage manuel dans le monde et placement tactile (10 décembre 2026)

**Retour après V4.2 :** bon comportement apparent immobile, mais glissement lorsque la caméra monte/descend. Le propriétaire demande un ancrage manuel en mode fixe, puis la réutilisation du même repère en mode libre. Centre de l'écran par défaut ; toucher un nouvel endroit dans la vue caméra en mode fixe téléporte le compagnon à cet endroit. La téléportation est une commande de diagnostic explicite, jamais un comportement autonome.

- `FixedPlacement` projette le point tactile normalisé de la vue caméra sur le sol supposé, avec la matrice, le recadrage et la hauteur de l'image affichée. Centre par défaut ; toucher remplace la position. La commande est ignorée en libre, refuse les rayons qui n'atteignent pas un sol exploitable ou une zone d'obstacle connue, et limite la projection à 4 m (réglage expérimental). Une perte de suivi peut nécessiter un replacement explicite. Le rayon autonome reste 2 m, le diamètre 48 cm.
- `AnchorTrack` conserve jusqu'à quatre références visuelles locales, dont une référence protégée, choisie initialement puis renouvelée explicitement au placement tactile. Le repère monde reste commun aux modes fixe/libre. Une référence supplémentaire n'est reliée à ce monde qu'à partir d'une pose enregistrée avec succès. Une perte de suivi ne réinitialise pas automatiquement la référence ou la position de l'animal.
- `PlanarPatchMatcher` compare des patches reprojetés selon la perspective et plusieurs hypothèses d'échelle ; correspondances sous-pixel et contrôle inverse. `LocalGroundAnchor` ajuste la translation horizontale et l'échelle liée à la hauteur sur des repères répartis. `AnchoredPose` rattache les observations à des poses connues dans le même monde.
- `MatchedPreview` conserve deux textures GPU transitoires : une image enregistrée avec sa pose calculée, une image en cours d'analyse. Lorsque Vision est activée, l'image affichée avec le compagnon correspond à la pose de la même acquisition. L'analyse reste asynchrone, au plus une tâche à la fois, avec acquisition plafonnée à 10 Hz. Cela peut réduire la cadence caméra et ajouter une latence perceptible sur Redmi ; ce compromis de diagnostic est expérimental, non validé matériellement.
- Si le repère n'est plus exploitable, la caméra réelle reste affichée mais la simulation est suspendue et le compagnon temporairement masqué ; la recherche du décor connu continue. Ne jamais le masquer pour le seul dépassement de 2 m. Le passage Fixe/Libre conserve sa position, sans replacement automatique. Replacer réinitialise explicitement le monde au centre ; changement de calibration de hauteur ou de backend Vision réacquiert aussi le repère. Vision désactivée : mode estimé par orientation et pas, sans garantie d'ancrage.
- Les objets surélevés, sols non plans, textures ambiguës, changements importants d'orientation, mouvement rapide et erreurs optiques peuvent toujours affecter la pose. Pas de SLAM global, profondeur physique fiable ni occlusion réelle des meubles. Pas de nouvelles permissions, stockage ou réseau. Backend ARCore inchangé ; commande tactile limitée à Lite.

### Recette

Installer `arpet-lite-v5.apk` (versionCode 8). Régler la hauteur avant placement. Vision activée, sol texturé : compagnon initial au centre de la caméra en visant le sol. En Fixe, toucher un autre point dégagé du sol : le compagnon doit s'y téléporter et y rester. Monter et descendre lentement la caméra, revenir à la position initiale, vérifier que l'ancre virtuelle reste inchangée. Toucher un autre point et vérifier le replacement. Passer en Libre, observer un départ de promenade depuis ce même emplacement ; aucun toucher ne doit déplacer le compagnon. Masquer brièvement la caméra et retrouver le décor : ne pas voir de placement arbitraire au retour. Vérifier la cadence, les pertes de repères et le rattrapage. En cas de perte durable, revenir à la vue connue ou utiliser Replacer.

### Preuve logicielle

[CI du commit 7364694](https://github.com/goldaj/arpet/actions/runs/48487971518) : 80 contrats JVM réussis (73 précédents + 7 V5). Vérifications centre/toucher, refus du placement en libre, projection inverse, images synthétiques d'un sol texturé avec variation verticale, pose oblique, perte prolongée puis retour à la référence et reconstruction de la matrice de l'image. Sur un cas synthétique de hausse de caméra de 11 cm : estimation 10,4 cm, erreur horizontale 0,3 cm. Ce résultat ne mesure pas les performances sur Redmi. AP-LITE-008 reste en validation physique.

## V5.1 — continuité de suivi et correction facultative (10 décembre 2026)

**Retour utilisateur V5 :** le compagnon disparaît une fraction de seconde après placement ; plusieurs touches peuvent être suivies d'un écran noir (« En attente d'une image caméra »). Un micro-mouvement suffit à perdre les repères. La demande précise que Vision doit aider, et non être obligatoire, notamment pour observer l'ancre fixe en se déplaçant. AP-LITE-009. Cause exacte de l'arrêt matériel du flux non confirmée (aucune trace logcat de l'incident).

### Corrections et décisions

- V5 exigeait une pose visuelle datant de moins de 550 ms avant dessin. Lors d'un appui sans pose visuelle, le code réinitialisait aussi la session, y compris les notifications de caméra. Ces chemins expliquent des disparitions possibles et des interruptions ; leur responsabilité exacte dans le crash n'est pas prouvée.
- Suppression du second tampon `MatchedPreview` : retour à la caméra directe. La capture visuelle basse résolution et son worker sont auxiliaires, au plus une tâche simultanée, intervalle minimum 140 ms. Le rendu peut continuer même sans analyse ou résultat.
- `LivePoseFusion` : pose capteurs + offset visuel continu ; une mesure visuelle fiable compare sa pose à la pose capteurs **de la même image**. Le correcteur lisse progressivement l'offset horizontal (1,6 m/s max) et la hauteur (0,8 m/s max), rejette mesures faibles/périmées. Après 1,2 s sans résultat, gèle la correction non appliquée, conserve l'offset déjà appliqué ; orientation et pas continuent. L'ancre du compagnon n'est jamais réinitialisée par la seule perte de repères. Le mode fixe continue sans locomotion ni rattrapage, y compris au-delà de 2 m. Le mode libre conserve ses règles de déplacement. Pas de promesse de précision réelle sans vision.
- Toucher le sol en fixe : projection depuis le dernier affichage réel, modifie uniquement le compagnon. Si aucune image disponible, mémorise le dernier toucher sans redémarrage. Un toucher en repli peut demander une nouvelle référence locale dans le monde estimé courant ; la référence protégée d'origine demeure, et aucun placement automatique de l'animal. Replacer en fixe = centre ; en libre = nouvelle apparition. Changement de hauteur conserve la position virtuelle, réacquiert les références. Désactiver/réactiver Vision conserve le monde, les obstacles visuels expirent/ sont effacés en désactivant.
- Le diagnostic indique « correction N points », « repères faibles · capteurs » ou « désactivée · capteurs ». Ces états ne conditionnent pas la visibilité. Le compagnon peut toujours sortir naturellement du champ ou être masqué en mode libre pour chevauchement de proximité ; une vraie absence de caméra ou d'orientation initiale empêche le rendu AR.
- `CameraRecovery` surveille la réception réelle des images, pas la vision ; 3,5 s sans image déclenchent au plus deux tentatives automatiques par panne, délai de réouverture 400 ms. Si le flux reste bloqué, toucher le statut pour relancer. Relance caméra conserve le monde ; les touches de placement n'ouvrent/ferment pas la caméra. Arrêt du watchdog et caméra au départ du mode. Pas de garantie si le pilote graphique/caméra du téléphone ne récupère pas.
- Compromis : retour à une caméra fluide plutôt qu'à l'affichage strictement synchronisé V5 ; la pose corrigée peut présenter un retard ou une dérive, particulièrement pendant les translations/variations de hauteur avec vision perdue. Pas d'occlusion réelle, SLAM complet ni mesure de profondeur. Le diamètre 48 cm, rayon 2 m et toutes les règles de locomotion restent inchangés.

### Recette prioritaire

Depuis le menu de l'APK unifié, ouvrir Lite, conserver Vision activée et choisir Fixe. Placer au centre puis toucher plusieurs points valides. Bouger légèrement le téléphone en hauteur, rotation et translation, y compris vers une zone peu texturée : la perte de repères ne doit pas faire disparaître l'animal ni réinitialiser son ancre. Vérifier qu'on peut revenir vers l'emplacement choisi, que l'indicateur passe au repli capteurs et que les corrections reprennent sans saut brutal. Tester 20 touches rapprochées, repli Vision off/on, reprise en Libre, sortie vers Menu puis réouverture Lite. Si écran noir persistant, noter le message, attendre la récupération automatique, essayer le statut ; une trace logcat non sensible sera nécessaire si le défaut subsiste. Les tests JVM ne reproduisent pas le pilote Redmi ni le rendu EGL réel.
