# AR Pet 1.0.0-rc.6 · Essais du 13 décembre 2026

**Android, code 24 · Priorité Lite · Référence [RC5](ESSAIS_RC5.md)**
[Liste du propriétaire](BACKLOG.md#vingt-priorités-du-13-décembre) · [Prise en main](AR_LITE.md) · [Reproduire](DEVELOPPEMENT.md#rejouer-les-essais-de-perception-du-13-décembre-2026) · [Champs du journal](DIAGNOSTIC.md#campagne-100-rc6-du-13-décembre-2026) · [Service privé](RECALAGE_DISTANT.md)

La RC6 sépare la pose de la caméra, le mouvement de Moka et la perception des objets. Un point de décor peut modifier le trajet en Libre ou masquer un fragment du pelage à l’écran. Il n’a pas le droit de déplacer Moka en Fixe. Un retour dans une pièce familière ne remplace jamais l’origine de la scène. L’échelle dépend encore de la hauteur initiale de l’objectif et de la qualité du suivi.

Les vingt lignes ci-dessous ont la même priorité. Elles indiquent ce qui est réalisé et comment l’éprouver. **La recette physique sur le téléphone du propriétaire reste ouverte.** Les mesures de la RC5 proviennent d’une prise antérieure du propriétaire. Celles de la RC6 reposent sur des relectures, des séquences publiques, des simulations contrôlées, le service privé et l’émulateur Android.

## Les vingt changements et leurs contrôles

| N° | AP-SUITE | Résultat dans la candidate | Vérification discriminante |
| --- | --- | --- | --- |
| 1 | 05 | La mémoire de session privilégie les vues distinctes et retrouve des points après une perte brève. | Masquer un détail puis revenir avec un angle différent, sans ressaut à la première correspondance. |
| 2 | 08 | Une caméra en translation fournit plusieurs angles. La troisième vue est choisie par point visible. | [Profondeur de référence](#relief-et-surfaces) sur des bureaux, du parquet et une pièce entière. |
| 3 | 09 | Une surface ou une silhouette située devant Moka peut cacher la fourrure, les yeux et l’ombre. | [Tests de profondeur](#objets-et-occultations) et passage d’une personne, devant puis derrière. |
| 4 | 10 | La carte distingue appui, montant vertical, volume bas et plateau. | Comparer les relevés autour d’une table et les faux obstacles d’un sol nu. |
| 5 | 13 | La zone de contact s’assombrit au repos, la pénombre suit le sol et le saut. | Observer la base de Moka et la direction de l’ombre pendant un bond. |
| 6 | 14 | Le pelage et l’ombre réagissent progressivement à la lumière locale, à la teinte et au contraste. | Passer d’une zone claire à une zone sombre puis revenir à l’éclairage initial. |
| 7 | 16 | Le corps respire de façon asymétrique. Soupirs, paupières et regard changent aussi pendant la sieste. | Attendre en Fixe, vérifier que les mouvements de repos ne font pas dériver le point d’appui. |
| 8 | 51 | **Libre → Rayon** règle la promenade de 1,50 à 6 m par pas de 25 cm. Valeur initiale de 2 m. | Diminuer le rayon à distance, observer le retour à pied, vérifier le réglage après relance. |
| 9 | 20 | La marche spontanée peut reprendre après une rencontre. | Relecture sur 32 suites de décisions et visite en Libre sans geste. |
| 10 | 52 | La cible du regard peut être un détail du décor, une direction choisie ou le propriétaire. | Comparer le temps tourné vers l’objectif aux arrêts. |
| 11 | 21 | L’exploration tient compte de l’espace praticable et des appuis déjà vus. | Déplacer puis poser le téléphone. Un obstacle confirmé reste connu quelques secondes. |
| 12 | 22 | Le trajet tient compte du gabarit, ralentit avant un obstacle et anticipe un croisement bref. | Approcher d’un pied, couper le passage, observer une attente ou un détour. |
| 13 | 23 | Moka varie les cibles et limite les retours immédiats au même point d’intérêt. | Observer plusieurs pauses et les compteurs d’exploration. |
| 14 | 29 | Les demandes de recalage distant s’espacent sur une trajectoire stable. Les réponses trop tardives sont rejetées. | Comparer [les retards et les reprises](RECALAGE_DISTANT.md#comparaison-du-calcul-déporté). |
| 15 | 30 | Le VPS exécute l’analyse supplémentaire des ruptures persistantes lorsque les mesures divergent. | Comparer le suivi local et les deux générations d’assistance. Couper la connexion pendant une prise. |
| 16 | 31 | Un prédicteur apprend le risque de rejet à la prochaine mesure et adapte la priorité des calculs. | Comparer à l’historique récent sur d’autres lancements. Contrôler les cas défavorables. |
| 17 | 41 | Le téléphone peut apprendre, compléter, reconnaître et oublier des lieux choisis. | Fermer la scène, revenir au même endroit puis dans un lieu témoin. |
| 18 | 47 | Un modèle embarqué distingue vingt catégories, avec des silhouettes séparées et des distances lorsqu’elles sont estimables. | Montrer une chaise entière puis partielle, contrôler les objets non reconnus et la cadence. |
| 19 | 48 | Moka peut rechercher l’abri d’une table accessible et se poser près d’une assise. | Comparer hauteur suffisante, table basse, sol inconnu et passage encombré. |
| 20 | 49 | Un jardin, un carnet et un widget facultatif font évoluer le compagnon hors caméra. | Revenir après une absence et vérifier la continuité après redémarrage. |

## Ce qui change en Libre

Sur la prise privée RC5, 3 566 images du premier segment Libre contiennent 3 497 arrêts et 69 images de rattrapage. Aucune promenade spontanée n’a commencé. Pendant les arrêts, le corps pointe vers la caméra à moins de 30° sur 3 433 images, soit 98,2 %. La proximité relançait la rencontre et l’attente redirigeait systématiquement le regard.

Avec les changements [de navigation](https://github.com/goldaj/arpet/commit/1805fba3dd4626efd9b0eeed9e94a3b6445c1900) et [de terrain](https://github.com/goldaj/arpet/commit/08f39b0a9e671d03c4d20b9c81401479ebd3926e), l’attention, les rencontres et la marche ont des durées distinctes. Sur la même chronologie avec caméra et centre du marcheur imposés, les 32 variantes donnent en moyenne **5,66 départs en promenade**, au moins quatre par variante, 8,72 m parcourus et 25,7 % des arrêts face à la caméra. Le pic de vitesse atteint 2,25 m/s. Cette relecture enlève les meubles et les nouveaux gestes. Elle isole le comportement et ne prédit pas la distance qui sera parcourue chez le propriétaire.

Le passage sous un plateau exige une table reconnue, une hauteur comprise entre 76,5 cm et 1,35 m, un plateau suffisamment étendu, du sol observé dessous et une voie libre. Le diamètre nominal de Moka reste 48 cm. Sur la table synthétique accessible, il rejoint le refuge en quinze secondes dans 23 essais sur 24. Sa curiosité peut l’amener ailleurs. Pied central, personne, disparition d’un meuble, assise et verrou Fixe font partie des essais. Cette version ne le fait pas grimper sur une assise déduite d’une silhouette.

## Reconnaître le décor et les lieux

Pendant une scène, la mémoire compare des vues diverses, conserve les références fortes et attend des confirmations pour reprendre le suivi. L’analyse peut utiliser une portion de scène encore visible. Le flou et les motifs répétés abaissent la confiance.

Entre deux lancements, l’apprentissage d’un lieu est volontaire. Le [carnet](https://github.com/goldaj/arpet/blob/af80ab8/app/src/lite/java/fr/arpet/app/lite/PlaceBook.java) limite les inscriptions à dix lieux, six vues par lieu et 96 détails binaires par vue. Il faut au moins douze détails pour qu’une vue soit exploitable. Pendant les douze secondes d’apprentissage, deux observations compatibles sont nécessaires. La version [1f621b6](https://github.com/goldaj/arpet/commit/1f621b6511791cf5421cfa3da2dd54f7bd55fa1d) évite que des répétitions pauvres en détails ne remplissent les six places. À la reconnaissance, le meilleur score doit atteindre sept accords, dépasser le deuxième d’au moins trois et se confirmer à deux reprises consécutives.

Le fichier privé est borné à 112 Kio. Il contient un nom choisi, des informations de visite et des descripteurs avec positions dans la petite image. Un contrôle d’intégrité et une écriture atomique protègent sa relecture. Le dossier est exclu des sauvegardes. Ces signatures peuvent caractériser une pièce et restent sensibles. Il est possible de les oublier depuis **Gérer mes lieux**. Ni les photos sources ni les noms de lieu ne sont envoyés au correcteur de pose. Une vidéo volontaire peut naturellement contenir les textes visibles au moment de la capture.

### Mesure sur des visites répétées

Une prise vidéo de l’écran contient Moka et l’interface. Les traiter comme des amers aurait faussé l’évaluation. Les essais suivants utilisent donc les images de caméra et les mesures de profondeur des [séquences RGB-D de l’université technique de Munich](https://cvg.cit.tum.de/data/datasets/rgbd-dataset/download). Les données brutes restent hors du dépôt. Les poses et la profondeur servent à définir le recouvrement pour la notation. Les signatures sont extraites de la seule luminance.

Le point de départ est [def6cb8](https://github.com/goldaj/arpet/commit/def6cb846eb1f41e4078f6a2e867418ca5c928f5). Les contrôles [909d81a](https://github.com/goldaj/arpet/commit/909d81a1b0e9408cf2dc83e299528761e19bbecd) et 1f621b6 utilisent les mêmes couples. Pour chaque recherche disposant d’une vue à 60 % de recouvrement ou plus, on compte comme utile un premier choix couvrant au moins 35 %. Dans la même prise, il faut au moins une seconde d’écart. Ces bureaux ont servi au réglage de la mémoire.

| Recherche | Avant | RC6 | Candidatures sur des couples à moins de 2 % de recouvrement |
| --- | ---: | ---: | ---: |
| `freiburg1_desk` | 10/38 | 32/38 | 0/2 104 |
| `freiburg1_desk2` | 11/31 | 28/31 | 0/3 819 |
| Première prise vers la seconde | 42/73 | 65/73 | 0/6 446 |

Le test d’un carnet effectivement limité à six vues encode les données, les relit, puis cherche le même lieu dans l’autre prise. Cinq départs d’apprentissage différents sont testés dans les deux sens. La reconnaissance passe de 5/10 à **10/10** en 1,67 à 7,07 s. Avec `freiburg3_walking_xyz` comme autre pièce, on observe zéro candidature sur 19 110 paires et zéro visite attribuée sur dix essais. Il s’agit d’un petit échantillon de lieux. Deux pièces très semblables, un mur nu ou un éclairage très différent restent difficiles.

## Relief et surfaces

La comparaison de relief porte sur [28f8acd](https://github.com/goldaj/arpet/commit/28f8acd533663cf56e834fda8a8b6c0cffc771ba). Les étapes intermédiaires incluent [af80ab8](https://github.com/goldaj/arpet/commit/af80ab8aaf1cb10370706821a863daca9476c5c9) et [d4267cf](https://github.com/goldaj/arpet/commit/d4267cfb0b67769778886e8bc4ccd6809d3c4e47). La première comparaison utilise la version de travail [13ff9c1](https://github.com/goldaj/arpet/commit/13ff9c122f3fd5d38c80d47768247b7863b86aed), qui possédait déjà une stéréoscopie. La RC5 ne produisait pas ce même masque de profondeur.

**Méthode.** Le téléphone compare des fenêtres texturées sur des rayons de plusieurs expositions. Il teste plusieurs profondeurs, écarte les ambiguïtés et choisit une troisième caméra qui voit le point sous un angle différent. Une simple rotation ne suffit pas. Les surfaces sont regroupées dans une carte locale de 1 280 cellules au maximum. Les observations rapprochées comptent comme une même vue. Le masque d’un objet ne crée pas de surface de marche.

Sur le banc synthétique, 1 754 points passent le contrôle sur trois vues, dont 1 172 sur le sol, 73 sur la table et 509 sur le mur. L’erreur de position médiane est de 4 mm et le 90ᵉ percentile de 14 mm. La fusion produit 238 points actifs dont 137 au sol, neuf obstacles et un plateau. Les tests incluent aussi la rotation seule, une image uniforme, un motif répétitif, un sujet en mouvement et une image floue.

Sur les **images réelles**, `prepare-rgbd.py` rapproche les instants de mesure à 18 ms au plus. Les exemples sont recadrés au centre, puis réduits à 128 × 192. La référence de pose 3D est fournie au calcul pour isoler la qualité des correspondances. La profondeur enregistrée est réservée à l’évaluation. La conversion suit les [formats et conventions RGB-D](https://cvg.cit.tum.de/data/datasets/rgbd-dataset/file_formats/) avec focale nominale de 525 pixels et profondeur en unités de 1/5 000 m. L’erreur ci-dessous est la valeur absolue de l’écart en profondeur optique, sur les points contrôlés possédant une référence disponible. La sélection des points évolue, donc les dénominateurs changent.

| Séquence sans étiquettes | Vues avec confirmation, avant → après | Points comparables, avant → après | Médiane en cm, avant → après | 95ᵉ percentile en cm, avant → après |
| --- | ---: | ---: | ---: | ---: |
| Parquet `freiburg1_floor` | 69 → 152 sur 245 | 1 266 → 2 601 | 2,21 → 2,16 | 15,31 → 9,40 |
| Bureau `freiburg1_desk` | 83 → 104 sur 119 | 955 → 1 603 | 2,37 → 2,06 | 12,87 → 12,40 |
| Autre prise `freiburg1_desk2` | 68 → 78 sur 126 | 523 → 814 | 2,50 → 2,21 | 27,46 → 14,92 |
| Pièce `freiburg3_long_office_household` | 349 → 402 sur 430 | 9 555 → 10 410 | 3,73 → 3,57 | 25,39 → 23,79 |

La séquence complémentaire `freiburg2_desk`, conservée à part jusqu’au contrôle de d4267cf, passe de 364 à 366 vues confirmées sur 382 et de 7 836 à 8 136 points comparables. Médiane de 7,25 à 7,14 cm, 95ᵉ percentile de 28,04 à 27,02 cm. Sur les deux séquences d’armoire ajoutées ensuite, la médiane de la RC6 est de 4,48 et 7,10 cm. Le 95ᵉ percentile monte à **143,10 et 64,21 cm**. Des points répartis de part et d’autre d’une discontinuité de profondeur peuvent correspondre à des plans différents.

Ces vues ont servi à comparer les variantes. Dans la pièce, 182 points sur 10 410 s’écartent encore de plus de 25 % de la profondeur réelle contre 164 sur 9 555 avant. Sur le second bureau la carte ne reconstruit pas d’appui au sol dans le recadrage étroit. Une bonne médiane sur des points de plateau n’assure pas une bonne marche au sol. Sur le téléphone, il faut en plus compter avec l’erreur de pose, l’exposition, le mouvement et les délais de calcul.

### Quand le téléphone ne bouge plus

Le solveur de pose cesse de trianguler en continu au repos. Cela pouvait vider une partie de la carte en deux secondes. [SupportedView](https://github.com/goldaj/arpet/blob/13ff9c1/app/src/lite/java/fr/arpet/app/lite/SupportedView.java) contrôle la posture, le cadrage et la stabilité de 320 échantillons répartis dans l’image par rapport à la dernière vue mesurée. Une pose comparable, la confirmation inertielle et des contrastes répartis dans l’image peuvent maintenir le repère.

Aucune nouvelle profondeur, aucun nouvel obstacle et aucune nouvelle date de détection d’un ancien point ne résultent de cette vérification. Les montants confirmés expirent après 14 ou 30 secondes selon leur nombre de confirmations, les surfaces après 14 ou 24 secondes selon leur qualification. L’essai couvre une petite zone masquée, une variation de luminosité, le remplacement du décor, le flou, la perte du flux et la réinitialisation. Si la caméra reste sur un support pendant une longue durée, la carte finit volontairement par se vider en l’absence de nouvelles preuves.

Dans la version de travail [14e97a9](https://github.com/goldaj/arpet/commit/14e97a920b81aa97ee5327f474e397cd3b46742c), le contrôle du relief à l’arrêt a été séparé de l’inférence. Pour conserver un masque, le déplacement de l’objectif doit rester inférieur à 6,5 cm et sa rotation minime. L’apparence, les contrastes locaux et les couleurs disponibles sont contrôlés de nouveau toutes les 410 ms au mieux sur un fil à priorité réduite, sans file d’attente. En cas d’interruption de plus de 1,6 s, d’incompatibilité ou après douze secondes, la preuve expire. Les observations initiales restent les seules sources.

L’essai JVM conserve une surface pendant 11,88 s puis vérifie son expiration à 12,32 s. Sur l’émulateur à froid, avant la séparation, une segmentation de 1,32 s suivie de l’attente du banc faisait perdre une surface au deuxième contrôle. Lors de l’essai séparé, les 1 496 pixels de mur synthétique ont été retrouvés aux quatre contrôles jusqu’à 2,37 s, avec des délais de 78, 6, 7 et 7 ms. Les mesures se font désormais depuis la capture précédente. À chaud, les quatre contrôles ont retrouvé 3 648 pixels en 6 à 7 ms. Le mur de référence est texturé et les six positions de caméra sont connues. Ces délais varient avec la charge du PC.

## Objets et occultations

**Sur le téléphone.** Le [segmentateur de MediaPipe](https://developers.google.com/edge/mediapipe/solutions/vision/image_segmenter) utilisé comme source de poids est [DeepLab V3](https://huggingface.co/litert-community/MediaPipe-ImageSegmenter-DeepLab-V3). Le fichier [Google](https://storage.googleapis.com/mediapipe-models/image_segmenter/deeplab_v3/float32/1/deeplab_v3.tflite) et son miroir ont la même empreinte SHA-256 `ff36e24d40547fe9e645e2f4e8745d1876d6e38b332d39a82f0bf0f5d1d561b3`. Il occupe 2 780 176 octets avant compression. La licence et la notice sont embarquées. Le [moteur LiteRT](https://developers.google.com/edge/litert/android) calcule sur un fil CPU avec XNNPACK. Il reçoit des images de 257 × 257 après rééchantillonnage et marge neutre. Il classe chaque zone dans le fond ou l’une des vingt catégories prévues, dont personne, chaise, table, canapé, plante, écran ou animal. Il ne sait pas nommer tout le contenu d’une pièce.

**Surfaces fixes.** Quatre points voisins formaient rarement un quadrilatère complet. La nouvelle méthode part de petits groupes de points vérifiés. Elle limite l’extension aux zones compatibles dans les deux autres images, vérifie les ruptures et compare l’hypothèse du sol. Une jambe de meuble basse peut n’avoir qu’un voisin proche. Au-delà du noyau de quatre pixels, une seule correspondance concurrente sur le sol peut stopper le masque. Trois couches statiques originales au plus sont réexaminées pendant 610 ms avec contrôle d’apparence. Une copie reprojetée ne prolonge pas son propre souvenir. Le rendu peut combiner les observations de deux instants indépendants. Une couche de plus de 850 ms est refusée.

Un autre calcul compare une façade unie avec le sol sous deux autres angles. Sur douze variantes contrôlées de panneau et tapis de même couleur, à trois hauteurs, avec et sans perturbation de pose, la version finale retient 99 169 échantillons sur 260 592 attendus, sans débordement ni masque sur le tapis. Les nouveaux [contours verticaux](https://github.com/goldaj/arpet/blob/28f8acd533663cf56e834fda8a8b6c0cffc771ba/app/src/lite/java/fr/arpet/app/lite/UprightSweep.java) servent quand le bas du meuble sort du cadre. La position de chaque montant doit être compatible avec deux autres vues. Le calcul vérifie la matière entre les deux bords et les hypothèses de fond. Il rejette les motifs ambigus et les rangées ouvertes. Les lignes orange des tracés représentent les montants mesurés. Une ouverture à fond contrasté a d’abord été confondue avec un panneau. Après correction, aucun masque parasite n’apparaît sur les 112 combinaisons de distance de fond, de fréquence de motif et de perturbation de pose utilisées pour ce réglage. Ce contrôle porte sur le module de verticales isolé.

**Mesure à hauteur de Moka.** Pour chaque pixel de profondeur connue, on vérifie neuf distances hypothétiques de 1 à 3 m, par pas de 25 cm. Les comparaisons retenues placent le fragment virtuel entre 0 et 66 cm de haut. Un point réel d’au moins 9 cm de hauteur et d’au moins 10 cm plus proche doit le masquer. Un masquage est clairement erroné quand le point réel est à plus de 10 cm derrière. La bande de 10 cm de part et d’autre garde des cas ambigus. Le tableau compte des comparaisons de pixels à plusieurs distances, pas autant d’objets distincts ni de placements de Moka. L’outil `--relief` tient compte des vues sans résultat.

| Banc | Couverture des masquages justifiés, avant → après | Masquages clairement à tort parmi ceux appliqués, après |
| --- | ---: | ---: |
| Pièce entière, géométrie seule | 0,08 % → 21,68 % | 76 056/4 838 342, soit 1,57 % |
| Pièce entière, géométrie et détection Android | 4,90 % → 25,72 % | 78 107/5 728 385, soit 1,36 % |
| Bureau recadré à 320 pixels, géométrie et détection Android | 2,36 % → 9,79 % | 8 128/771 789, soit 1,05 % |
| Bureau complémentaire, géométrie et détection Android | 8,05 % → 25,31 % | 101 780/4 615 025, soit 2,21 % |
| Parquet à 62 cm de hauteur moyenne, géométrie seule | moins de 0,01 % → 0,63 % | 87/9 482, soit 0,92 % |

Dans la pièce avec reconnaissance, **404 vues sur 430** produisent un masque contre 114 avant. Les masques incomplets restent fréquents. La part clairement erronée était de 0,60 % lorsque très peu de pixels étaient couverts. Le dernier ajustement fait passer de 2 167 à 9 045 les bonnes comparaisons sur le parquet, pour 1 425 799 attendues. Les comparaisons clairement erronées y passent de 67 à 87. Cette séquence expose une faiblesse majeure sur les meubles coupés, bas ou pauvres en détails. Il reste préférable de montrer le meuble entier et le sol à plusieurs angles.

**Armoires et étiquettes incertaines.** Le classement en chaise ou en table est parfois faux. Étendre une distance établie sur quelques points à un meuble entier masquait aussi le sol. En cas d’accord fragile entre la classe, le sol et moins de dix profondeurs, la RC6 resserre la silhouette et garde une marge supplémentaire. La comparaison suivante isole la dernière étape entre 14e97a9 et 28f8acd avec les mêmes sorties Android. Ces deux prises ont participé au réglage.

| Séquence | Couverture, avant → après | Faux masquages parmi ceux appliqués, avant → après |
| --- | ---: | ---: |
| `freiburg3_cabinet` | 9,21 % → 9,53 % | 22 205/685 647 → 8 963/694 504, soit 3,24 % → 1,29 % |
| `freiburg3_large_cabinet` | 1,72 % → 8,28 % | 13 827/57 503 → 9 604/193 226, soit 24,05 % → 4,97 % |

Le compromis est moins favorable sur le bureau recadré à 320 pixels. Sur cette même dernière étape, sa couverture descend de 10,19 à 9,79 % et la part d’erreur passe de 1,01 à 1,05 %. Sur la grande armoire, les 87 propositions de mobilier ne donnent que 17 distances utilisables. Les verticales ne transforment pas l’armoire en meuble interactif identifié.

### Coût du calcul et réduction de grille

Le nombre de groupes de quatre points s’ajuste au temps mesuré et à la charge du suivi. Leur position alterne pour limiter les trous permanents. La validation d’une profondeur demande toujours trois vues. Sur le banc synthétique, on passe de 4 960 recherches et 1 754 points contrôlés à 620 recherches et 220 points au huitième de la densité. Les sept vues exploitables produisent un masque à chaque densité.

La relecture suivante force chaque densité dans la même pièce pendant 430 images. La colonne durée couvre la stéréoscopie et la préparation des objets, du relief et du masque sur la JVM du PC avec les classes déjà calculées. Elle exclut le temps d’inférence Android.

| Densité | Médiane / 95ᵉ percentile | Couverture à hauteur de Moka | Masquages clairement à tort |
| --- | ---: | ---: | ---: |
| Entière | 9,71 / 17,09 ms | 25,72 % | 1,36 % |
| Moitié | 6,16 / 11,43 ms | 18,47 % | 1,22 % |
| Quart | 4,20 / 7,87 ms | 10,92 % | 1,13 % |
| Huitième | 3,04 / 6,75 ms | 8,14 % | 0,85 % |

Le téléphone peut donc traiter moins de points en charge au prix d’une perception moins complète. Sur le bureau recadré à 320 pixels, le huitième de la densité ne produit plus de plateau exploitable sur les 126 vues. Le réglage se rétablit par paliers après des calculs plus courts. Il faudra lire la densité réellement utilisée dans le journal du téléphone.

### Occultation par une personne

**Silhouettes mobiles.** Une position de pied, une profondeur concordante ou, dans certaines vues tronquées, une hypothèse prudente de largeur et de hauteur donnent une borne approximative. Les hypothèses de personne tronquée peuvent uniquement influer sur le dessin. Une recherche de déplacement local, puis un contrôle de couleur et de luminance suivent une partie des silhouettes. Le masque mobile expire au plus tard après 510 ms. Les personnes reconnues ne deviennent pas des obstacles fixes.

Le test `--matte` utilise la sortie Android sur deux séquences publiques de personnes en mouvement. Il mesure ici les pixels des **couches de personne déjà proposées et reprojetées**, pour un plan à 2 m. Le dénominateur est différent de celui du test précédent. L’erreur clairement à tort s’applique au nombre de pixels effectivement masqués. Les pixels sans référence de profondeur sont exclus.

| Séquence | Masquage justifié dans la zone proposée, avant → après | Erreurs claires, avant → après |
| --- | ---: | ---: |
| `freiburg3_walking_xyz` | 19 863 → 80 423 sur 156 261 | 1 181/21 312 → 1 863/83 266 |
| `freiburg3_walking_halfsphere` | 52 350 → 88 402 sur 141 700 | 466/52 911 → 511/92 905 |

Le taux d’erreur baisse, mais le nombre absolu de pixels erronés augmente. Le maintien après une latence de 153 à 154 ms ne réussit que sur 9/22 et 9/26 des vues comparables, contre 1/22 et 2/26 avant. À 335 ms sur la seconde trajectoire, aucune occultation à 2 m n’est conservée. Ce sont des contrôles de la couche, indépendants du fait que Moka soit visible à cet instant. Les occultations peuvent rester intermittentes. Des proportions corporelles différentes, une personne accroupie ou des personnes qui se croisent peuvent fausser la limite estimée.

## Présence et éclairage

La version [2ec557d](https://github.com/goldaj/arpet/commit/2ec557dab557c4b33b88f6af313b45d16232b276) mesure les écarts de luminosité sur 6 × 8 zones, pondère les alentours du point de contact et atténue les changements rapides d’exposition. Quand la couleur est disponible, une teinte et une direction de lumière estimées modulent le pelage et les reflets. L’ombre comporte un appui rapproché et une partie diffuse dont l’intensité varie avec le sol et l’élévation. Un objet brillant peut encore biaiser la direction estimée.

Le souffle, la transition vers la sieste, les soupirs et les paupières dissociées sont calculés dans la pose de rendu. Ils ne donnent aucune vitesse au contrôleur. Les tests de géométrie, de réaction lumineuse et de dessin OpenGL distinguent la stabilité de la base, la variation de forme et la profondeur. L’apparence reste celle d’un compagnon procédural. L’appréciation de l’ombre, de la matière et du naturel des expressions revient à l’essai sur téléphone.

## En dehors de la caméra

Le [jardin](https://github.com/goldaj/arpet/commit/a8bc0413a62b1a9762f0a2b0a6916deb033e2ea1) avance par tranches de vingt minutes hors scène. Les activités dépendent de l’heure, des jeux et des câlins. Le jardin passe par quatre étapes. Le carnet garde les quatre derniers moments, le nombre de fleurs, de balades et de siestes. Une absence peut contribuer au plus 48 heures par rattrapage. Une modification de l’horloge ne doit pas faire avancer indéfiniment l’état. Le temps monotone prime tant que le démarrage du téléphone est le même.

Ouvrir l’activité sous le personnage sur l’accueil. **Ajouter le widget** demande au lanceur un raccourci vivant, lorsqu’il prend en charge [l’ajout d’un widget](https://developer.android.com/reference/android/appwidget/AppWidgetManager#requestPinAppWidget(android.content.ComponentName,%20android.os.Bundle,%20android.app.PendingIntent)). Android décide du moment des rafraîchissements périodiques demandés toutes les trente minutes. La progression se recalcule aussi à la consultation. Elle ne requiert aucun suivi de pièce ni service caméra en arrière-plan. Les tests couvrent les changements d’heure, la pause, le retour en scène et le passage par le widget.

## Prédiction et correcteur privé

Le [bilan détaillé](RECALAGE_DISTANT.md) donne les groupes d’apprentissage et d’évaluation, les limites et les mesures du service [5ee5b17](https://github.com/goldaj/arpet/commit/5ee5b170559a4cc8aa9b3ac52ba622495bae0126). Le prédicteur est entraîné sur le poste, puis embarqué sous forme de coefficients. Il module la répartition des calculs et la sollicitation du serveur. Il ne prédit pas une nouvelle position du compagnon.

Sur les 504 combinaisons synthétiques, le bilan des cinq délais de 32 à 240 ms donne une moyenne des erreurs RMS par trajectoire de 3,206 cm en local, 2,944 cm sur la comparaison ARP2 et 2,825 cm en ARP3. Deux profils se dégradent légèrement. À 600 ms, une correction ne doit plus atteindre le rendu. Sur les sept parcours de pièce à délai imposé de 120 ms, les émissions passent de 642 à 521. La valeur globale de l’erreur ne dit pas jusqu’où un pied peut glisser dans une image réelle.

Le retrait séparé de l’ancienne IA du VPS a été contrôlé le 13 décembre. Le calcul de pose reste disponible. Les instants de démarrage des autres services contrôlés étaient inchangés juste avant et juste après les interventions AR Pet. Le contrôle porte uniquement sur les deux fenêtres d’intervention. Aucun accès, fichier personnel, modèle serveur privé ou donnée de session n’est nécessaire à la compilation publique.

## Vérification de la candidate signée

Les contrôles suivants sont datés du 13 décembre 2026. La [révision Android 28f8acd](https://github.com/goldaj/arpet/tree/28f8acd533663cf56e834fda8a8b6c0cffc771ba) est la source de l’APK. Le service reste sur 5ee5b17. Les changements ultérieurs de documentation et du lecteur hors ligne n’entrent pas dans l’exécutable.

| Contrôle | Constat |
| --- | --- |
| [CI sur le code](https://github.com/goldaj/arpet/actions/runs/49106928114) | Les tâches `core` et `android` ont réussi. L’artefact de CI n’a pas le signataire de la ligne privée. |
| Outils et service | 41 tests Python des outils et 12 du service ont réussi localement. Le contrôle complémentaire avec le VPS trouve −6,8 cm sur le cas artificiel de +6,8 cm, en 261 µs sur le serveur et 21 ms au total. Première ouverture de la connexion à 2,10 s sous charge, trop tardive pour corriger le rendu. |
| Tests Android avec les images publiques | Dix tests réussis après démarrage à froid puis à chaud de l’émulateur API 33. Deux cœurs et rendu logiciel. Le test OpenGL vérifie le passage d’un masque devant ou derrière Moka, une demi-occlusion, les yeux, le pelage et l’ombre, puis le retrait du masque. |
| Segmentation | Sur 78 images de marche, 27 contiennent au moins une détection de personne et 26 donnent une couche mobile exploitable. Les médianes de calcul sont 285 ms à froid et 104 ms à chaud, les 95ᵉ percentiles 655 et 135 ms. Les quatre images isolées de contrôle couvrent deux personnes, un chat et une chaise. |
| Arrêt devant un mur | Les quatre nouveaux contrôles retrouvent 1 492 pixels à froid jusqu’à 1,99 s et 6 196 à chaud jusqu’à 1,89 s. La grille s’adapte à la charge. L’arrêt du contrôle efface les données sans modifier les instants des observations de départ. |
| Tests JVM | Les 78 classes de test de `core` et `tools/tests` et les cinq exécutions complémentaires de `bash tools/check-core.sh --audit` réussissent. |
| Assemblage Android | `:core:check :app:lintRelease :app:assembleRelease` a réussi. Le contrôle statique local ne trouve aucune erreur. Huit avertissements concernent le choix du portrait pour quatre activités. Le neuvième concerne un ancien dossier de ressources v26 vide et absent de Git. |
| Paquet privé | Lanceur unique, trois modes, configuration privée, application non débogable, alignement, signature et passage du code 23 au code 24 vérifiés avec `tools/check-package.py`. |
| Mise à jour réelle sur émulateur | Installation neuve de la RC5 privée, renommage, réglage, câlin puis mise à jour par la RC6 privée. Même date de première installation. Le nom de test, le mode Libre, 1,35 m, un câlin et deux points sur dix sont conservés. Le paquet relu sur Android a la même empreinte que l’APK de livraison. |
| Hors ligne | Mode avion activé sur l’émulateur. Simulation puis Lite, vue dégagée, retour à la scène et au menu contrôlés. Le rayon passé de 2 à 2,25 m reste réglé à 2,25 m après arrêt du processus puis relance. |
| Capture volontaire | Tracés **Tout**, autorisation Android, enregistrement et arrêt par le bouton. L’export ZIP local contient le MP4 H.264 sans piste audio et le journal gzip avec le même nom de base. Le décodage des 148 images aboutit, les dates de présentation et de décodage sont strictement croissantes. Durée vidéo 8,64 s, image 544 × 960. Aucun envoi externe de la prise de test. |
| Journal de la prise | Les 6 764 événements de `session.start` à `video.result` forment exactement le début du journal de lancement qui continue après l’export. Le lecteur retrouve la RC6, le code 24 et 17 161 événements sur 87,90 s, sans rupture de séquence ni perte signalée. Le nom du profil de test est absent. |
| Non-régression de la pose | Les 88 trajectoires de `tools/compare-room.py` reprennent exactement les sept mesures par trajet de la [référence RC5](audit/mesures-rc5.csv). Les deux CSV ont la même empreinte SHA-256, `78c7c40c567cd9bdb04bbc91d323185ed36541417f62fe2e63cea51d3a91e4b4`. |

Les 79 parcours Fixe et neuf parcours Libre comparent la pose, l’appui projeté et la taille sur des scènes synthétiques. Cette égalité à la précision des relevés indique que le suivi de référence est préservé sur ce banc. Le banc n’exécute pas la caméra Android, la segmentation, la reconnaissance de pièce ni le service distant.

### Mesures en charge et limites de l’émulation

La première intégration a révélé 37 erreurs de lecture de couleur sur une mire Android quand une même image servait une deuxième fois. Après [la correction de Camera2](https://github.com/goldaj/arpet/commit/033e624b54b14e9186ecd71af5e0ba79afefdd20), on relève 498 lectures dont 57 réutilisations sans erreur, puis 793 dont 146 réutilisations lors de l’essai des lieux. Le carnet a retrouvé le lieu de test après relance. L’oubli l’a retiré du carnet. Son nom n’apparaît pas dans le journal vérifié. Les essais d’interface ont inclus une surface de 540 × 960 et une police à 137 %.

Sur l’APK signé final, la session de la capture comporte 334 lectures, dont 47 réutilisations de la même exposition, sans erreur signalée. Elle contient 867 rendus, dont 714 en Libre. Après le dernier placement, la position virtuelle et le cap restent constants sur les 134 rendus suivants en Fixe. Dans les 33,80 s de simulation Libre comptabilisées, les intentions du moteur se répartissent entre observation (50,8 %), repos (28,2 %), trajet (14,7 %) et utilisateur (6,3 %). La durée d’un pas du moteur est plafonnée à 100 ms par image. Cette répartition ne mesure ni la durée de la session ni la proportion d’images où les yeux sont tournés vers l’objectif.

**Coût du traitement simultané.** Sur cette même mire immobile, avec rendu logiciel, le pelage reste au niveau de détail bas. Pendant les 25 traitements comprenant une segmentation, le temps processeur médian du fil de perception est de 116 ms. La durée médiane de la segmentation, attente comprise, est de 910 ms, contre 104 ms dans le test Android isolé à chaud sur les images de marche. Les charges et les images diffèrent. L’âge médian en fin de traitement atteint 1 052 ms. Sur les 25 analyses, 24 dépassent 510 ms et 18 dépassent 850 ms. Ces retards sont défavorables aux occultations. Il n’y a aucune personne réelle sur la mire. Ces comptes ne sont donc pas des nombres de silhouettes ou de masques perdus.

L’[outil de lecture](https://github.com/goldaj/arpet/blob/e660ce33c609149fb3f0bcf5574bf00908af6ee4/tools/read-session.py) donne désormais les temps par intention et sépare l’âge au début du traitement, la segmentation et le calcul suivant. Les deux tests supplémentaires portent le total des tests Python des outils à 43. Le lecteur a également traité les 90 908 événements d’une prise RC5 sans lui attribuer les nouveaux champs.

**À vérifier sur le Redmi.** La cadence avec caméra et enregistrement, la taille et la dérive lors d’une flexion, les occultations mobiles et le retour dans une vraie pièce ne sont pas validés. ARCore reste à contrôler sur un appareil pris en charge. La connexion PC–VPS ne mesure pas celle du téléphone. Voir la [campagne sur téléphone](DIAGNOSTIC.md#campagne-100-rc6-du-13-décembre-2026).

### Livraison du 13 décembre 2026

Le fichier privé `AR-Pet-1.0.0-rc.6.apk` remplace la RC5 au même emplacement et conserve son lien privé. Le contrôle après dépôt retrouve **24 226 440 octets** et l’empreinte SHA-256 `843d71fda555f48ddfc7ac3142d9bb4ef1dbb865e9191ca8829a340f1943ae24`, identique au paquet installé sur l’émulateur. Le dossier contient un seul APK et tous les autres fichiers présents avant le remplacement. Le lien et la configuration de connexion restent hors du dépôt.

Pour passer de la RC5 privée à cette candidate, ouvrir le fichier reçu et accepter la mise à jour en conservant l’installation existante. Une désinstallation effacerait les préférences et la progression. Ce paquet est destiné à un essai privé. La [procédure de construction](DEVELOPPEMENT.md#mise-à-jour-privée-du-13-décembre-2026) distingue cette signature de celle de l’artefact produit en CI.
