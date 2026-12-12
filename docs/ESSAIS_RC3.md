# Android 1.0.0-rc.3 · Appui initial et changements de direction

**12 décembre 2026 · [code 3538837](https://github.com/goldaj/arpet/tree/35388373e63ac4c1630757bb24f7fd25f7a07c58) · [CI de la version](https://github.com/goldaj/arpet/actions/runs/49019773270) · [essais V1 précédents](ESSAIS_V1.md) · [backlog](BACKLOG.md#première-version-android)**

## Diagnostic sur le Redmi

La dernière prise disponible reste celle de la [0.9.7 en Libre](ESSAIS_V1.md#ce-qui-glissait-sur-le-téléphone). Il n’existe pas encore de mesure physique de la RC3 sur le téléphone. Les résultats viennent de trois sources distinctes.

1. Les horloges, les rotations et les décisions de la 0.9.7 décrivent ce que le téléphone a observé. La vidéo montre le cadrage et le décor. L’écran enregistré contient le compagnon et les panneaux de mesure.
2. Des scènes synthétiques donnent une position connue et une vue de caméra avant incrustation. Elles permettent d’isoler un changement du code.
3. L’émulateur vérifie l’application, les permissions, la liaison privée et le contenu exporté. Ses capteurs virtuels et le décor de sa caméra peuvent se contredire.

### Rotation pendant la prise de vue

Sur les 6 651 aperçus distincts et récents du journal complet, l’exposition médiane est de 30 ms et la sensibilité médiane de 2 773 ISO. Le [lecteur de mouvement](../tools/check-motion.py) interpole l’axe de l’objectif 16 ms avant et après le milieu de l’exposition. La longueur de la corde sur la sphère unité, multipliée par la durée d’exposition et la focale en pixels puis divisée par 32 ms, donne un ordre de grandeur du mouvement du centre. Le lecteur exprime ce déplacement pour une hauteur de 2 176 pixels. Médiane 13,7 px et 95ᵉ centile 51,6 px. Le flou effectif dépend aussi des déplacements du téléphone et des objets, du traitement du capteur et de la mise au point.

| Déplacement estimé | Analyses acceptées sur les 1 476 de la session | Taux |
| --- | ---: | ---: |
| Moins de 6 px | 281 / 336 | 83,6 % |
| De 6 à moins de 12 px | 247 / 337 | 73,3 % |
| De 12 à moins de 20 px | 205 / 307 | 66,8 % |
| De 20 à moins de 30 px | 130 / 231 | 56,3 % |
| De 30 à moins de 45 px | 71 / 162 | 43,8 % |
| De 45 à moins de 60 px | 16 / 67 | 23,9 % |
| 60 px et plus | 3 / 36 | 8,3 % |

Ces chiffres décrivent une corrélation. Les chiffres provisoires de la première analyse ont changé avec l’interpolation aux instants précis. Les intervalles les plus rapides peuvent aussi correspondre à un changement complet de décor.

La RC3 conserve l’image dans le suivi rapide. Au-delà de 30 px estimés, elle diffère l’apprentissage d’une zone d’appui et l’ajout d’une vue à la mémoire de retour. Pour la toute première origine de caméra, cette attente est limitée à 300 ms. Une vue plus nette confirmée peut ensuite donner une référence supplémentaire. En l’absence de mesure exploitable, le suivi ordinaire reste disponible.

### Extrapolation pendant le pivot

Entre 143 et 150 s, le téléphone passe devant un objet vertical proche, pivote et cadre moins de sol. Sur cette période la 0.9.7 accepte 11 analyses sur 49. Elle refuse également des vues à faible risque de flou. Après une estimation de hauteur de 2,04 m, le relais vertical atteint 2,28 m. Une prédiction à 2,34 m vient ensuite soutenir une mesure optique. La position affichée atteint 2,40 m, pour une hauteur initiale réglée à 1,65 m. Ce film ne donne pas la hauteur physique réelle pendant le pivot.

La RC3 projette 49 directions de la vue de départ dans la vue actuelle par rotation seule. Elle retient celles orientées suffisamment vers le sol. Quand moins du quart reste dans le champ, la vitesse verticale issue de l’ancienne mesure est abandonnée. Le retour au même angle ne la réactive pas. Le relais rapide entre des paires consécutives garde ses contrôles propres. Les corrections importantes de la référence ne deviennent plus des impulsions de montée ou de descente.

| Relecture indépendante du critère de champ sur les mesures 0.9.7 | Prédictions sous le seuil / évaluables | Excursion maximale prévue, toutes → champ suffisant |
| --- | ---: | ---: |
| Approche de 88 à 95 s | 3 / 15 | 32,5 → 22,9 cm |
| Flexion de 130 à 134 s | 0 / 5 | 75,9 → 75,9 cm |
| Pivot de 143 à 150 s | 4 / 5 | 29,6 → 7,0 cm |
| Journal complet | 10 / 74 | 75,9 → 75,9 cm |

Le critère aurait aussi écourté la descente pendant un demi-tour. Le risque correspondant est une sous-estimation de la flexion si les deux mouvements sont simultanés et qu’aucune autre mesure ne prend le relais. Ce tri des anciennes prédictions ne rejoue pas le filtre en boucle fermée. Il ne chiffre pas un gain physique d’ancrage.

~~~sh
python -B tools/check-motion.py JOURNAL.jsonl.gz --video 1
python -B tools/check-motion.py JOURNAL.jsonl.gz --video 1 --window 88 95 --window 130 134 --window 143 150
~~~

## Appui initial et correction de la caméra

### Apprendre à partir de la bonne pose

Une grille de luminance peut être calculée pendant que le suivi traite encore cette prise. Le point d’appui de la RC2 pouvait ainsi hériter d’une erreur de la pose préliminaire. [GroundContact](../app/src/lite/java/fr/arpet/app/lite/GroundContact.java) conserve maintenant le décalage et le rapport d’échelle entre la projection préliminaire et la solution retenue pour **la même exposition**. Cette transformation est utilisée à chaque comparaison. Une différence supérieure à 8 cm au centre ou à 7,5 % en échelle fait attendre une autre vue pour apprendre.

Dans le [test du premier appui](../tools/tests/fr/arpet/app/lite/GroundContactTest.java), la première projection reçoit une erreur d’échelle de 3,8 % et un décalage de 4,7 cm et −2,1 cm sur les deux axes. La vue suivante retrouve une caméra juste. Après les deux confirmations, le défaut provoquait une nouvelle fausse correction de 3,33 cm à l’horizontale et 2,72 cm en hauteur. Sur le même cas, la RC3 donne 0,00 cm sur ces deux mesures. La grille d’un sol sans détail ou ambigu reste inutilisable.

### Balayage

La métadonnée [SENSOR_ROLLING_SHUTTER_SKEW de Camera2](https://developer.android.com/reference/android/hardware/camera2/CaptureResult#SENSOR_ROLLING_SHUTTER_SKEW) concerne l’écart de départ entre les premières et dernières lignes actives. Les valeurs du journal donnent 23,246 ms sur le capteur, environ 17,435 ms pour l’aperçu 16:9 et 15,384 ms dans le recadrage portrait. La mise au point et la focale rapportée sont quasiment constantes sur la prise. Les décalages d’horloge et variations de focale essayés sur les correspondances archivées ne justifient pas de décaler systématiquement l’horloge ou de modifier la focale du téléphone. La RC3 consigne aussi les [paramètres intrinsèques](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics#LENS_INTRINSIC_CALIBRATION) quand la caméra les fournit.

[ScanWarp](../app/src/lite/java/fr/arpet/app/lite/ScanWarp.java) estime la rotation entre deux échantillons encadrant le centre de l’exposition et applique une fraction bornée de la rotation de chaque ligne. [ScanMesh](../app/src/lite/java/fr/arpet/app/lite/ScanMesh.java) corrige l’aperçu sur 12 × 12 cellules avec une seule bande de triangles. [PlaneSampler](../app/src/lite/java/fr/arpet/app/lite/PlaneSampler.java) utilise la même transformation pour les petites images du suivi. Le toucher et la projection 3D conservent leurs coordonnées. Si l’heure ou les mesures manquent, les deux sorties gardent le cadrage d’origine. La correction traite le décalage entre les lignes. Le flou au sein d’une ligne peut rester visible.

Le [test de géométrie](../tools/tests/fr/arpet/app/lite/ScanWarpTest.java) couvre les orientations de caméra et de texture, les raccords du maillage et la reprise après surcharge. En portrait sur 361 rayons et une rotation imposée, l’erreur quadratique moyenne de reprojection passe de 10,18 à 2,10 px dans le cas rapide et de 3,64 à 0,72 px dans le cas plus lent.

Sur le [banc de luminance](../tools/tests/fr/arpet/app/lite/ScanReplay.java), la caméra synthétique lit 640 × 360 pixels ligne par ligne avant que l’application n’en prélève 128 × 192. Six scènes comportent un déplacement, six autres une rotation sans translation. La moitié ajoute du flou par trois prélèvements. Chaque comparaison utilise la même paire d’images et la position exacte au **début** de la paire. Les 150 paires de chacun des douze essais sont exploitables dans les deux réglages. Les valeurs ci-dessous donnent l’erreur quadratique moyenne 3D par paire. Elles ne mesurent pas la dérive cumulée sur un parcours.

| Mouvement | Vitesse relative | Flou | Lecture initiale | Lecture corrigée |
| --- | ---: | --- | ---: | ---: |
| Rotation | 1 | Non | 0,880 mm | 0,430 mm |
| Rotation | 1 | Oui | 0,843 mm | 0,370 mm |
| Avance, flexion et rotation | 1 | Non | 0,880 mm | 0,535 mm |
| Avance, flexion et rotation | 1 | Oui | 0,868 mm | 0,493 mm |
| Avance, flexion et rotation | 0,4 | Oui | 0,555 mm | 0,465 mm |
| Avance, flexion et rotation inverse | −0,78 | Oui | 0,658 mm | 0,481 mm |

L’erreur moyenne diminue dans les douze cas. Le pic peut augmenter, par exemple de 1,458 à 1,469 mm sur la translation lente sans flou. La médiane de la lecture corrigée sur le PC varie de 0,34 à 0,41 ms. Le coût inclut une copie du plan de luminance. Le téléphone peut être plus lent. Après trois lectures corrigées au-delà de 12 ms en succession rapide, le suivi et le rendu reviennent au chemin simple pendant 2,5 s. Une surcharge persistante espace les essais à 5 puis 10 s. Huit lectures rapides rétablissent le délai de départ.

~~~sh
bash tools/check-core.sh --audit
bash tools/check-core.sh --scan
bash tools/check-core.sh --room 32 contact
bash tools/check-core.sh --room 13 contact imu
python -B -m unittest discover -s tools/tests
python -B -m unittest discover -s server/tests
~~~

## Contrôles Android et livraison

La version privée signée **1.0.0-rc.3, code 21** pèse 1 240 264 octets. SHA-256 `e169ce2307179e6eab8f2327ed15eb9a07dcf69b539df6ee1abc45b2668f8d4f`. Le contrôle du paquet confirme le même signataire que la 0.9.7 et la RC2, l’absence de débogage et la présence du réglage privé de l’[assistance distante](RECALAGE_DISTANT.md). Le fichier distribué a été remplacé sur place. Son nom, son empreinte et son accès privé ont été vérifiés après remplacement. Un seul APK du projet est présent à cet emplacement. Les paramètres du serveur et l’APK de test restent hors du dépôt.

| Contrôle du 12 décembre 2026 | Résultat |
| --- | --- |
| CI du code | Contrôle du moteur réussi. La première tentative Android a rencontré une limite de téléchargement de dépendances sur Maven Central. La relance du contrôle Android sur le même commit a réussi, y compris les vérifications de l’APK unique. |
| Moteur et application | Audit JVM dont 25 contrats moteur et dix minutes virtuelles de mouvements, 25 tests des outils et 8 du service réussis. Construction du paquet privé et analyse Android réussies, 0 erreur et 9 avertissements locaux, dont 8 sur le choix du portrait et un sur un dossier de ressources du poste. |
| Mise à jour en émulation | Sur Android 13, conservation de la date de première installation depuis la 0.9.7. Empreinte du code 21 installé identique à la livraison. Accueil, Simulation, retour, Lite, vue dégagée, retour et commandes de prise de vue vérifiés. Service indiqué indisponible après coupure du réseau, nouvelle réussite du test intégré en 30,7 ms après rétablissement. |
| Enregistrement | En Fixe avec Tout et Mesures, activation de la vue dégagée et déplacement de la carte. Vérification du choix de partage avec les deux fichiers et export ZIP local depuis le sélecteur. Aucun transfert vers un compte personnel pendant cet essai. |
| Contenu du ZIP | Deux entrées intègres. MP4 H.264 sans son de 544 × 960 pixels, 4 882 276 octets et 18,42 s de média pour 18,60 s entre les commandes de démarrage et d’arrêt effectif. Journal compressé de 1 165 503 octets, préfixe exact du fichier local jusqu’au résultat de la prise, 6 665 événements, séquences sans trou, aucune perte déclarée. |
| Mesures pendant le film | 244 traitements rapides, dont 141 anticipés, sans erreur. 38 retours du VPS, dont 29 sous le seuil de bruit, 5 acceptés avec effet, 3 désaccords et 1 réponse périmée. Aller-retour médian 30,3 ms, âge médian à la décision 182,0 ms. Le décalage imputable au serveur atteint 2,83 cm horizontalement et 0,86 cm en hauteur. Sur cet essai, la caméra virtuelle affiche un décor presque fixe tandis que les capteurs sont manipulés. Ce décalage indique une correction appliquée, sans permettre de conclure à un gain de précision. |
| Géométrie | Sur les 238 rendus comparables de l’export, position et cap du compagnon inchangés en Fixe dans le monde virtuel. Une seule image de luminance et un aperçu corrigés pour le balayage sur l’émulateur. La fréquence utile sur le téléphone dépendra des métadonnées et de la disponibilité des rotations au bon instant. |

La [séquence de contrôle](DIAGNOSTIC.md#campagne-100-rc3-du-12-décembre-2026) doit encore mesurer l’appui dans la pièce, la taille au point le plus bas, les retours, la cadence et la chauffe en capture. Le niveau d’éclairage et la netteté du sol comptent pour distinguer l’erreur de placement de la perte de repères. L’essai du matériel ARCore reste distinct.
