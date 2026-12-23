# AR Pet 1.0.0-rc.7 · Marche, hauteur et occultations

**Android · code 25 · 13 décembre 2026 · [Sources](https://github.com/goldaj/arpet/commit/fb054dd87cc61ad21e46f01711e9edeeafa20d96) · [CI Android et moteur](https://github.com/goldaj/arpet/actions/runs/49138960972)**

[Les vingt changements et leurs contrôles](ESSAIS_RC6.md#les-vingt-changements-et-leurs-contrôles) · [Backlog](BACKLOG.md#vingt-priorités-du-13-décembre) · [Commandes de relecture](DEVELOPPEMENT.md#rejouer-la-marche-et-la-hauteur) · [Journal technique](DIAGNOSTIC.md#campagne-100-rc7-du-13-décembre-2026)

La RC7 reprend les vingt améliorations de la RC6 et approfondit les points 1, 2, 3, 4, 9 et 12, soit AP-SUITE-05, AP-SUITE-08, AP-SUITE-09, AP-SUITE-10, AP-SUITE-20 et AP-SUITE-22. Les [changements de marche et de hauteur](https://github.com/goldaj/arpet/commit/fbc49fa0fa5d8cb506097ae1ec597a5b96395c94) ont passé la [CI initiale](https://github.com/goldaj/arpet/actions/runs/49114201263). Le [relief sous charge](#relief-sous-charge) et la [projection des silhouettes](#occultation-pendant-une-rotation) ont ensuite été revus. Elle ajoute aussi un contrôle de hauteur en Lite, commun à Fixe et Libre. La seconde prise RC5 montrait des estimations de hauteur qui passaient d’environ 1,83 à 0,41 m puis, plus tard, de 1,19 à 2,39 m. Pendant la marche, les pas pouvaient être espacés de plus d’une seconde. Un rattrapage déjà engagé perdait sa direction avant la mesure suivante.

## Ce qui change sur le téléphone

- **Fixe.** La position et le cap de Moka sont verrouillés. La caméra continue à bouger. Le contrôle vertical peut refuser une paire d’images qui donnerait une variation brutale de vitesse incompatible avec l’accélération mesurée. Il ne prescrit aucune hauteur et ne replace jamais Moka.
- **Libre.** Trois pas cohérents suffisent à confirmer le sens de marche. Les intervalles irréguliers et les virages progressifs sont mieux pris en compte. Le contrôleur regarde aussi si le marcheur va couper la trajectoire dans les 360 prochaines millisecondes. Une approche lente pour regarder Moka reste possible.
- **Pendant un rattrapage.** Moka peut dépasser par un côté libre puis terminer son bond sur un point fixé dans la scène. Un obstacle nouveau, un virage ou le changement de rayon impose une nouvelle vérification. Tourner le téléphone seul ne déclenche aucun dépassement. La direction du corps suit le déplacement. Le regard conserve ses cibles indépendantes.
- **Au choix d’une destination.** Une douzaine de cadrages récents favorisent légèrement des points que l’utilisateur a pu voir. Ce sont des matrices et des angles de champ, sans pixels. Les validations de distance, du gabarit et de l’ensemble du segment restent obligatoires. Cette mémoire disparaît en Fixe ou à la rupture du suivi. Elle est distincte du carnet des lieux familiers.

## Relecture des marches

Comparaison du moteur de [la RC6 signée](https://github.com/goldaj/arpet/commit/28f8acd533663cf56e834fda8a8b6c0cffc771ba) avec celui de la RC7. Sur douze lancements distincts disponibles, dix contiennent au moins deux secondes consécutives exploitables en Libre. On obtient **42 tronçons et 1 253,351 secondes de temps moteur**. La durée d’une image est plafonnée à 100 ms. La caméra, le centre de marche, les pas, le cadrage et la position initiale de chaque tronçon sont imposés. Les commandes et interruptions coupent la série. On utilise 32 suites pseudoaléatoires initiales communes par tronçon.

| Mesure sur les dix lancements | RC6 | RC7 |
| --- | ---: | ---: |
| Centre de Moka dans le cadre | 31,56 % | 45,58 % |
| Sphère entière dans le cadre | 22,59 % | 32,99 % |
| Plus longue absence moyenne, pire prise | 90,59 s | 68,94 s |
| Distance au marcheur sous 90 cm | 98,92 s | 80,56 s |
| Dont pause de proximité sans déplacement | 94,08 s | 76,25 s |
| Chevauchement déjà présent au départ | 0,079 s | 0,079 s |
| Nouveau chevauchement en cours de trajet | 0 s | 0 s |
| Au-delà du rayon choisi | 0 s | 0 s |
| Pointe de vitesse | 2,25 m/s | 2,25 m/s |

Les pourcentages utilisent le temps moteur total. La visibilité est un test de projection de la sphère au repos de 48 cm, sans le pelage, les sauts ni le calcul d’occultation. Pour chaque répétition on conserve la plus longue absence parmi les tronçons du lancement, puis on calcule la moyenne de ces maxima. Le tableau donne la pire de ces moyennes. Le chevauchement correspond au masquage de proximité sous 36 cm. Une pause au voisinage d’un utilisateur qui se penche peut être souhaitée. Un temps sous 90 cm ne compte donc pas les collisions.

| Prise | Durée | Sphère entière RC6 → RC7 | Absence la plus longue RC6 → RC7 | Sous 90 cm RC6 → RC7 |
| --- | ---: | ---: | ---: | ---: |
| Seconde RC5, marche et reprises du flux | 106,46 s | 13,60 → 14,41 % | 12,07 → 9,29 s | 12,05 → 7,40 s |
| Première RC5, sans pas détecté | 61,81 s | 55,20 → 60,01 % | 17,62 → 17,32 s | 4,07 → 4,07 s |
| Marche antérieure A | 140,81 s | 1,46 → 20,06 % | 90,59 → 15,06 s | 7,62 → 9,09 s |
| Marche antérieure B | 115,45 s | 9,35 → 44,18 % | 38,43 → 7,17 s | 28,39 → 17,35 s |
| Autre prise courte | 60,92 s | 45,87 → 44,74 % | 11,70 → 11,11 s | 3,19 → 1,62 s |
| Prise longue | 531,06 s | 22,30 → 33,23 % | 77,28 → 68,94 s | 25,97 → 27,74 s |

**Variations et limites.** Le gain est très inégal. La dernière prise gagne 0,81 point de visibilité complète. Sur les 64,38 s du dernier tronçon, la projection dépend des variations de hauteur de la RC5. La visibilité complète y passe de 20,3 à 20,8 %. Les relectures de marche conservent ces erreurs. Deux prises gagnent en visibilité avec plus de temps près du marcheur. Une autre perd 1,13 point de visibilité complète. Les prises ont servi aux réglages de la marche. La relecture utilise un sol libre et ne modélise pas la façon dont l’utilisateur orienterait son téléphone devant un nouveau trajet. Les obstacles sont contrôlés séparément. Ces résultats ne prouvent pas que Moka restera toujours visible.

**Regard et initiative.** Sur les 3 566 rendus de la première RC5, aucune promenade spontanée et 98,2 % des arrêts orientés vers l’objectif. Sur la même chronologie avec la RC7, `--walk` donne 5,63 promenades en moyenne, au moins quatre et 25,9 % des arrêts à moins de 30° de la caméra en plan. Ce test porte sur le corps. Il ne mesure pas l’expression des yeux.

## Stabilité de la hauteur

La vitesse verticale moyenne d’une paire d’images est confrontée à la variation de vitesse et au déplacement fournis par l’accélération entre les deux expositions. Le filtre s’applique aux intervalles courts disposant d’échantillons encadrants. Il rejette aussi les prolongements inertiels issus d’une vitesse jugée incohérente. Un désaccord isolé ne suffit pas à interrompre une continuation déjà établie sur d’autres observations. Le contrôle conserve la possibilité de reprendre sur une référence visuelle indépendante.

Sur la seconde prise RC5, le premier écart atteint −1,12 m/s à 16,11 s et l’autre +0,61 m/s à 84,84 s. La relecture utilise la hauteur locale précédente, les horodatages et l’accéléromètre enregistrés. Sur 2 388 liens rapides, 1 997 permettent la comparaison de vitesse. On compte 102 ruptures, un conflit répété et 191 prolongements refusés. **188 des 1 313 propositions rapides affichées recoupent un rejet**. C’est le cas de 27 sur 40 de 15,70 à 17,45 s et de 68 sur 68 de 84,61 à 87,37 s. La première RC5 en compte 98 sur 2 822. Le rejeu signale les intervalles touchés sans recalculer la trajectoire entière. Il reste impossible d’en déduire une hauteur physique à partir de la seule vidéo.

## Contrôles de non-régression

- Le premier passage sur les [88 parcours de référence](audit/mesures-rc5.csv) était identique à la RC5. Après distinction entre plateau et sol, 87 parcours restent identiques. Pour le parcours 502, l’erreur quadratique moyenne de caméra passe de 5,0 à 3,2 cm, le 95ᵉ percentile de 28 à 16 px, l’erreur de hauteur de 8,9 à 5,6 cm, celle de taille de 7,7 à 4,5 %, l’écart visible de 28,1 à 16,4 px et le pic de 54 à 43 px. L’écart final reste à 2,6 px. Empreinte SHA-256 du CSV de la RC7 `171fbbe8afb1827d369b0a5f9a8e65a3b808c1dc53aa43be654cce52727a243e`.
- `HeightTrajectoryTest` exerce 48 trajectoires à 15, 24, 25, 30, 50 ou 60 Hz. Sur les flexions simulées d’un mètre, l’erreur verticale maximale atteint 4,7 mm avec ou sans le filtre. Sur les fausses vitesses injectées de ±0,76 m/s, le contrôle réduit l’erreur maximale d’au moins 40,5 cm. L’entrée consiste en couples de mesures synthétiques, sans traitement de pixels.
- `WalkingFlankTest` couvre 48 marches en ligne droite, à pas réguliers ou par impulsions. Sur 28 080 images, la sphère est entière sur 15 600 avec la RC6 et 16 084 avec la RC7.
- `PassageTest` exerce 288 parcours de virages avec regard sur le côté, arrêts et passages libres ou avec obstacles. Rayons de 1,50 à 6 m, vitesses de 0,4 à 1,4 m/s, intervalles de pas de 1,04 et 1,42 s. Les 211 680 pas du moteur respectent les contraintes de déplacement volontaire. On dénombre 240 parcours avec dépassement et 27 737 images de pause sur un point de chute vérifié.
- Le [prédicteur](RECALAGE_DISTANT.md#rc6--mesures-du-13-décembre-2026) a aussi été testé sur la seconde RC5, absente de la mise au point de ses poids. Le service ARP3 et le modèle embarqué de la RC6 restent inchangés.

## Relief sous charge

Sur l’émulateur API 33 lancé sans instantané, le [premier essai RC7](https://github.com/goldaj/arpet/commit/fbc49fa0fa5d8cb506097ae1ec597a5b96395c94) perd le relief d’un mur immobile. À froid, les deux derniers traitements prennent 2 734 et 2 589 ms. Les points existent, la troisième vue nécessaire au relief sort de la fenêtre de 4,2 s. Les dix contrôles passent à chaud. Une première optimisation du calcul des correspondances et de la conversion de l’image rétablit une partie du relief. Sur le même protocole, 2 151 ms passent encore dans le modèle sur les 2 250 ms de la dernière mesure. Une reprise immobile échoue et une mesure suivant l’aperçu est perdue.

La [correction suivante](https://github.com/goldaj/arpet/commit/07f988c3d86acadaf27e03c57cf9e4ca420fc180) sépare le calcul du relief et l’interpréteur local. Celui-ci utilise un seul fil et ne conserve aucune file d’images en attente. Sur une mesure, le travailleur du relief peut attendre une réponse rapide avant de chercher les correspondances. Son attente demandée est bornée à 122 ms, à 52 ms sous contrainte et à zéro si l’inférence moyenne dépasse 185 ms. Le rendu ne fait aucune de ces attentes. Le délai réel dépend de l’ordonnanceur.

L’image ayant servi à la prédiction garde son horodatage, ses pixels et son cadrage. La position mesurée de cette même image peut remplacer celle de son aperçu. Après une pause ou un changement d’origine, un résultat en retard ne peut plus réapparaître. Si une personne est reconnue en retard, la carte retire les observations provisoires de cette exposition sous sa silhouette. Le sol, les observations plus récentes et les volumes déjà établis sont conservés. Une segmentation ne crée ni pose ni point 3D.

| Contrôle sur émulateur de la correction | À froid | À chaud |
| --- | ---: | ---: |
| Tests d’instrumentation réussis, avec les images publiques | 14/14 | 14/14 |
| Dernière mesure du mur à 1,60 m, durée du calcul de relief et de sa publication | 164 ms | 240 ms |
| Pixels de relief à cette mesure, sur 128 × 192 | 1 460 | 8 016 |
| Quatre contrôles au repos, délais constatés | 53, 13, 8 et 6 ms | 54, 9, 6 et 7 ms |
| Pixels de profondeur provisoire dans une silhouette imposée avant puis après correction | 964 → 0 | 964 → 0 |
| Pixels de profondeur voisins conservés | 1 060 | 1 060 |
| Inférence seule sur 78 vues de marche, médiane et 95ᵉ percentile | 200 et 491 ms | 83 et 166 ms |

Le test du mur impose six positions espacées de 12 cm. Celui du retrait simule une réponse tardive sur la quatrième vue. Le capteur et la scène sont synthétiques. Le test RGB-D des 78 images séparées, lui, utilise le véritable modèle embarqué. Dans les deux exécutions, 27 images contiennent une détection de personne et 26 donnent une couche mobile. Le coût d’une seule mesure à froid peut être inférieur au coût à chaud, car la densité de recherche passe de 1/8 à 1 dans cet essai. Les [deux contrôles de la CI](https://github.com/goldaj/arpet/actions/runs/49117271293) ont réussi.

### Délai de reprise après une mesure coûteuse

[Version testée](https://github.com/goldaj/arpet/commit/b7bd994117736b769bc6daee37e2f26109f6571d) · [Contrôles](https://github.com/goldaj/arpet/actions/runs/49121807640)

En répétant le passage à froid sur [2335294](https://github.com/goldaj/arpet/commit/23352943904949c835b81596593655a90b78b580), le contrôle du retrait d’une personne est resté en attente de sa quatrième vue. Le premier calcul entre deux positions a duré 1 508 ms, dont 1 503 ms dans la recherche de profondeur. Le test proposait une seule nouvelle capture au moins 940 ms après la précédente. Le moteur pouvait la refuser car il comptait les 920 ms de régulation **après** le démarrage du calcul, en plus de l’attente dans la file. Le journal de cette version ne permet pas de mesurer cette attente a posteriori. Le délai de douze secondes du test n’indique pas une interruption de la caméra durant douze secondes.

La régulation expire désormais au plus tard 920 ms après la capture. L’intervalle court continue de protéger le suivi sous charge. Le plafond ne donne aucun délai maximal de calcul. Les images proposées avec plus de 370 ms de retard restent exclues. Pour la première paire, sans troisième vue pour confirmer les points, le moteur échantillonne au plus un quart des groupes. Il peut revenir à la grille entière dès qu’une confirmation devient possible. Les [mesures du journal](DIAGNOSTIC.md#campagne-100-rc7-du-13-décembre-2026) séparent l’attente initiale de l’échéance de régulation.

Le test de l’horloge vérifie 67 332 combinaisons de charge normale ou forte, d’attente de 0 à 370 ms et de durée moyenne de 0 à 1 800 ms. Par exemple, avec 44 ms d’attente et 350 ms de durée moyenne, l’ancienne formule repoussait l’admission à 964 ms. La nouvelle rend une capture à 940 ms admissible. Le test Android conserve la même séquence de captures et les mêmes délais.

**Vérification finale sur Android API 33.** Deux démarrages indépendants sans instantané, avec réinstallation du paquet de test à chaque démarrage, puis une seconde exécution dans chaque instance. Les valeurs sont relevées dans les quatorze mesures du mur de chaque exécution. Pour le mur, la première valeur compte les pixels à la dernière des six positions. La seconde donne le nombre de pixels retrouvés à chacun des quatre contrôles à l’arrêt. La dernière colonne provient du test distinct de retrait avec une reconnaissance artificiellement retardée.

| Passage | Tests réussis | Attente initiale maximale | Régulation maximale | Mur puis revérifications | Silhouette avant → après, voisins conservés |
| --- | ---: | ---: | ---: | ---: | ---: |
| A, à froid | 14/14 | 25 ms | 459 ms | 1 460 → 1 460 px | 964 → 0, 1 060 |
| A, à chaud | 14/14 | 9 ms | 188 ms | 6 196 → 6 196 px | 1 944 → 0, 1 904 |
| B, à froid | 14/14 | 148 ms | 920 ms | 1 460 → 1 460 px | 964 → 0, 1 060 |
| B, à chaud | 14/14 | 2 ms | 160 ms | 8 016 → 7 996 px | 2 772 → 0, 3 452 |

Aucun test ignoré dans ces quatre séries avec les données publiques. La dernière exécution à froid présente à la fois 148 ms d’attente et le plafond de 920 ms sur la même vue. Le relief reste disponible pendant les seize contrôles à l’arrêt. La densité de recherche dépend de la charge, ce qui explique les différences de couverture. Les variations de durée et de nombre de pixels ne prédisent aucune cadence sur le téléphone.

## Occultation pendant une rotation

Sur les séquences du [banc RGB-D de la TUM](https://cvg.cit.tum.de/data/datasets/rgbd-dataset/download), la première recherche perd parfois le vêtement entier quand les bras et le buste se déplacent différemment. Tous les déplacements insuffisants recevaient alors la même note. La RC7 garde une seconde hypothèse de déplacement transversal pour rechercher les parties encore visibles. Cette hypothèse ne suffit jamais à masquer le compagnon.

La vérification partielle porte sur des zones de 8 × 8 pixels. Chaque zone doit contenir au moins sept échantillons concordants, en réunir au moins 68 % et mieux expliquer ce qu’on voit que le déplacement de la caméra seul. Chaque pixel doit ensuite rester compatible en couleur et en luminance. La profondeur retenue prend une marge supplémentaire croissante avec le délai. Cette voie exige les deux images en couleur et s’interrompt à 365 ms environ. Une silhouette entière reste soumise à ses contrôles et expire au plus tard à 510 ms. La profondeur statique garde sa limite de 850 ms.

**Protocole.** Les [deux séquences de mise au point de la RC6](ESSAIS_RC6.md#occultation-par-une-personne) fournissent les mêmes masques. `--matte` reprojette chaque couche de personne sur une capture plus récente pour cinq délais demandés. Les moyennes réelles vont de 92 à 425 ms. Chaque paire d’images testée compte une fois par délai, même lorsque le résultat est vide. Certains couples proches peuvent recouvrir une même capture. La colonne « vues » indique qu’une couche d’au moins dix pixels subsiste quelque part dans l’image. Pour un plan virtuel à 2 m, les pixels de profondeur connue devant 1,90 m sont justifiés et ceux derrière 2,10 m sont clairement erronés s’ils masquent. Le dénominateur du taux d’erreur est le nombre de pixels effectivement masqués et de profondeur connue, y compris dans la bande ambiguë.

| Séquence de réglage | Vues conservées | Pixels justifiés à 2 m | Masquages clairement à tort |
| --- | ---: | ---: | ---: |
| `freiburg3_walking_xyz` | 49 → 68 sur 129 | 164 083 → 167 166 | 1 916 → 1 953 |
| `freiburg3_walking_halfsphere` | 42 → 58 sur 150 | 72 832 → 85 680 | 1 026 → 863 |
| Ensemble | 91 → 126 sur 279 | 236 915 → 252 846 | 2 942/243 011 → 2 816/258 752 |

À 1,50 m, le total des cas justifiés passe de 44 362 à 49 856 et les erreurs claires de 288 à 291. À 2,50 m, les cas justifiés passent de 337 708 à 355 423 et les erreurs de 2 696 à 2 600. Chaque point d’essai représente un placement hypothétique. Ces comptes ne mesurent ni la couverture réelle du corps de Moka ni la qualité du suivi de caméra. Sur `walking_xyz` à 97 ms, les pixels correctement masqués à 2 m baissent de 53 113 à 52 184. Sur `walking_halfsphere` à 335 ms, ils passent de 0 à 8 710 avec trois erreurs claires. À 424 ms, aucune des deux versions ne masque à 2 m sur cette dernière séquence.

### Vérification réservée à deux autres trajectoires

Versions comparées à entrées égales, [07f988c](https://github.com/goldaj/arpet/tree/07f988c3d86acadaf27e03c57cf9e4ca420fc180) puis [2335294](https://github.com/goldaj/arpet/tree/23352943904949c835b81596593655a90b78b580). Les deux trajectoires ci-dessous ont été évaluées après fixation du code. Elles utilisent le même banc public, avec une autre trajectoire de caméra. Elles ne valent donc pas vérification dans un logement différent ni sur un autre matériel. La séquence avec rotation fournit 83 images d’origine et 353 captures intermédiaires, la quasi immobile 67 et 286. Les empreintes des archives et les [commandes](DEVELOPPEMENT.md#segmentation-sur-android-et-décalage-temporel) permettent de refaire le test.

| Contrôle, plan à 2 m | Vues conservées | Pixels justifiés | Masquages clairement à tort |
| --- | ---: | ---: | ---: |
| `freiburg3_walking_rpy`, rotations | 76 → 89 sur 144 | 47 295 → 61 236 | 88 → 244 |
| `freiburg3_walking_static`, caméra presque fixe | 29 → 36 sur 103 | 9 372 → 9 219 | 0 → 0 |
| Ensemble | 105 → 125 sur 247 | 56 667 → 70 455 | 88/56 965 → 244/70 901 |

À 2 m, le gain de 24,3 % en pixels justifiés s’accompagne d’une hausse des erreurs claires de 0,15 à 0,34 % des masquages appliqués. La caméra quasi fixe perd 153 pixels justifiés à 2 m. Des vues supplémentaires gardent une couche dont la profondeur ne justifie pas de masquer à cette distance. À 1,50 m, le total passe de zéro masquage à 6 038, dont 5 897 justifiés et 85 erreurs claires. À 2,50 m, les pixels justifiés passent de 166 645 à 186 715 et les erreurs de 1 675 à 1 618.

Le contrôle synthétique `PartialSilhouetteTest` déplace de 20 ou 24 pixels un tissu dont seule la moitié reste visible. Les 48 cas conservent la partie vérifiée, sans l’autre moitié. Les 216 cas négatifs couvrent l’expiration de la voie partielle, l’absence de couleur, un matériau différent, une même luminance sous une autre couleur et la disparition du sujet.

### Coût de projection sur Android

Un paquet d’instrumentation local a exécuté les deux versions sur la **même couche**, comprenant le relief et les silhouettes. L’ordre des deux appels dépendait de la parité de l’index de l’image dans la vidéo source. La première prise est répétée en fin de série. Les deux exports des classes et confiances en marche et celui en orbite correspondent octet pour octet à ceux du banc de réglage. L’instrumentation de comparaison reste hors de l’APK signé. `ProjectionCost` dans le dépôt permet de chronométrer la version courante sur le même protocole.

| Séquence | Couples avec résultat | Âge moyen | Médiane CPU | Médiane écoulée | 95ᵉ percentile écoulé |
| --- | ---: | ---: | ---: | ---: | ---: |
| Marche, premier passage | 12 → 17 sur 21 | 154,2 ms | 4,06 → 2,22 ms | 9,93 → 12,64 ms | 137,32 → 68,17 ms |
| Orbite | 13 → 14 sur 20 | 156,3 ms | 2,10 → 1,99 ms | 2,12 → 2,83 ms | 77,31 → 55,45 ms |
| Rotations | 18 → 21 sur 25 | 154,9 ms | 2,50 → 2,29 ms | 3,14 → 2,18 ms | 6,87 → 9,22 ms |
| Caméra quasi fixe | 6 → 7 sur 13 | 156,3 ms | 3,24 → 2,08 ms | 4,01 → 2,66 ms | 16,96 → 8,48 ms |
| Marche, répétition à chaud | 12 → 17 sur 21 | 154,2 ms | 3,00 → 1,93 ms | 3,22 → 2,16 ms | 13,34 → 12,29 ms |

Chaque ligne porte sur les couches contenant une personne exploitable et disposant d’une image ultérieure dans la fenêtre. La projection peut garder uniquement du relief. Le temps CPU médian diminue ici, avec davantage de dispersion dans certains cas. Le 95ᵉ percentile de CPU augmente de 16,78 à 19,62 ms en orbite et de 6,85 à 8,87 ms en rotation. Les temps écoulés dépendent de la charge de l’hôte et de l’ordonnanceur. Sur ces petits effectifs, le 95ᵉ percentile peut correspondre au maximum. Ces temps ne comprennent ni la reconnaissance, ni le calcul de la carte, ni le tracé du pelage. Ils ne prédisent aucune cadence sur le Redmi.

## Replacer en Libre

[Correctif adff0aa](https://github.com/goldaj/arpet/commit/adff0aa1594d75adfc8bfa54bacc61fca28603ac) et [contrôles Android et moteur](https://github.com/goldaj/arpet/actions/runs/49125759190). Après la préparation du candidat, une troisième session RC5 est devenue disponible. Le journal de 1 775,390 s est lisible en entier jusqu’au dernier bloc de la prise, avec 1 192 268 événements, aucune rupture de séquence ni perte déclarée. L’enregistrement couvre 1 735,067 s. Le fichier vidéo dépasse la limite de lecture du connecteur. Les résultats ci-dessous reposent sur le journal et les relectures.

**Cause de la disparition.** La commande Replacer effaçait la position avant de vérifier l’appui suivant. Après une commande à +27,535 s, Moka n’a retrouvé une position qu’à +1 405,279 s, soit 22 min 57,744 s plus tard. Deux brefs passages en Fixe et d’autres actions ont eu lieu dans cet intervalle. Entre +1 451,005 et +1 593,217 s, une seconde période sans position a duré 142,212 s. Ces instants sont relatifs au début de la vidéo.

Sur les 102 520 rendus du journal, 89 885 contiennent une tentative de placement en Libre, dont quatre réussites. 12 151 appellent le dessin de Moka. Le centre se trouve hors écran sur 9 005 rendus, dont 4 900 derrière la caméra. Le dessin ne garantit donc pas que le corps entier apparaît. Le lecteur ne mélange plus les mouvements libres et les écarts depuis une ancre fixe. Pour l’appui, la projection mathématique hors écran pouvait dépasser dix millions de pixels entre rendus. Lorsque les deux appuis tiennent dans l’image, le 95ᵉ percentile est de 10,90 px et le maximum de 183,114 px sur 3 139 transitions. Ces déplacements incluent ceux du téléphone et les mouvements volontaires de Moka.

**Nouveau comportement.** En Libre, la commande utilise l’image affichée au toucher, son horodatage, le bon flux, le mode et la session. Elle vérifie la zone dégagée, le rayon et l’appui avant tout changement. En cas de refus, la promenade en cours continue. Incliner l’objectif ou changer le rayon ne relance pas une commande refusée. Une nouvelle pression sur Replacer est requise si Moka est déjà placé. En l’absence de premier appui, la recherche automatique continue.

La nouvelle recherche vérifie la sphère nominale de 48 cm et le point au sol contre les bords réels des commandes. Elle exclut la mini-carte, y compris lorsqu’elle change de côté, et peut utiliser un rayon qui touche le sol dans le bas de l’image lorsque le centre vise l’horizon. L’indication verte conseille de relever ou d’incliner le téléphone. La flèche ambre garde son rôle de direction vers Moka. Si un autre rayon permet un appui sur cette image, l’application peut le suggérer. Le choix reste manuel. À 2 m, le premier appui ne dépasse pas 1,65 m du marcheur. Un rayon choisi plus grand permet de chercher plus loin, jusqu’à 4 m au maximum et toujours avant le seuil de rattrapage.

**Mesure du cadrage.** Le téléphone était réglé à 1,80 m. L’inclinaison médiane était voisine de 6° vers le bas. Lorsqu’on vise si peu vers le bas, un point proche du marcheur tombe souvent sous l’écran. La relecture reprend les 89 885 images indépendamment, sans obstacle, en faisant varier le bas de la zone disponible. Le bord supérieur supposé est à 16 % de la hauteur. La RC5 ne journalisait pas les limites exactes des panneaux. Il s’agit du nombre d’images *éligibles* sur les anciennes poses, pas du nombre de placements qu’aurait réalisés la RC7.

| Rayon choisi | Bas à 78 % | Bas à 82 % | Sans bande basse |
| --- | ---: | ---: | ---: |
| 2 m | 43 | 8 353 | 12 769 |
| 3 m | 19 495 | — | 87 911 |
| 4 m | 79 004 | — | — |
| 5 m | 85 788 | — | — |

À 2 m avec le bas à 78 %, les quatre appuis historiques sont encore éligibles. Plusieurs périodes restent presque impossibles à cadrer dans cette configuration. C’est pourquoi la conservation de la position existante est essentielle. `FreeFramingTest` vérifie séparément 33 600 combinaisons synthétiques, avec différentes hauteurs, inclinaisons, positions de la caméra, champs, panneaux et positions de carte. Il accepte 16 568 appuis, dont 2 639 au-delà de 1,65 m lorsque le rayon est augmenté. Aucun des échantillons de la sphère proposée ne coupe les panneaux testés. Un refus ne modifie pas l’état du compagnon.

**Autres contrôles sur cette prise.** Trois tronçons déjà placés, 207,790 s, ont été rejoués séparément sur sol plat avec le même protocole que pour la marche. La part de temps où le centre est cadré passe de 19,24 % en RC6 à 26,51 % en RC7. Pour le corps entier, elle passe de 13,63 à 17,99 %. La plus longue absence passe de 83,958 à 71,112 s, sans chevauchement ni sortie de rayon. Le contrôle de hauteur compare 622 des 748 paires, avec deux impulsions, quatre conflits et 96 prolongements écartés. Parmi 514 intervalles rapides, 63 recoupent un refus. Voir aussi la [prédiction des pertes de suivi](RECALAGE_DISTANT.md).

## Meubles bas et sol visible

[Correctif 4467903](https://github.com/goldaj/arpet/commit/4467903143b2905bd64974c776a4608297062174) et [CI](https://github.com/goldaj/arpet/actions/runs/49127240029). Une façade presque unie donne peu de correspondances à l’intérieur de sa silhouette. La jonction apparente avec le sol fournit une hypothèse de distance. Pour chaque bande verticale candidate, `BaseContour` projette dans au moins deux autres positions de caméra deux interprétations concurrentes, une surface verticale et une surface plane au sol. Si un petit décalage sur le parquet ou le tapis suffit à expliquer les couleurs, la bande reste incertaine. Une ligne seule ne justifie aucun masquage.

Le calcul s’arrête aux ruptures de teinte et exclut les silhouettes mobiles reconnues. Il ajoute des bornes de profondeur dans les pixels encore vides, sans modifier la carte, le placement, la trajectoire ou les autres profondeurs. L’écran de diagnostic affiche les segments bleus dans Carte et Tout. Le budget par image mesurée limite le traitement à 168 candidats et 4 800 vérifications latérales, même dans une scène très texturée.

### Comparaison sur la profondeur enregistrée

Même protocole de [fragments à hauteur de Moka](ESSAIS_RC6.md) sur les vues du [banc RGB-D de la TUM](https://cvg.cit.tum.de/data/datasets/rgbd-dataset/download), mêmes poses imposées et mêmes résultats de segmentation Android. Comparaison avec [b7bd994](https://github.com/goldaj/arpet/commit/b7bd994117736b769bc6daee37e2f26109f6571d), avant cette extension. La couverture est la part des occultations justifiées que la méthode effectue. L’erreur est la part des occultations appliquées alors que l’objet se trouve plus de 10 cm derrière le fragment. Selon ce protocole, une bande d’incertitude sépare les deux indicateurs. Ces séquences ont servi à régler ou à contrôler le traitement.

| Séquence | Occultations justifiées obtenues, avant → après | Erreurs parmi les occultations, avant → après |
| --- | ---: | ---: |
| Armoire, 229 vues | 681 189 → 1 053 370 sur 7 144 710, soit 9,53 → 14,74 % | 8 963/694 504 → 9 148/1 069 764, soit 1,29 → 0,86 % |
| Grande armoire, 202 vues | 8,28 → 9,47 % | 4,97 → 4,56 % |
| Bureau long, 430 vues | 25,72 → 25,89 % | 1,36 → 1,37 % |
| Bureau recadré, 126 vues | 9,79 → 9,80 % | 1,05 → 1,05 % |
| Second bureau, 382 vues | 25,31 → 25,33 % | 2,21 → 2,20 % |
| Sol, 245 vues sans classes | 0,63 → 0,66 % | 0,92 → 0,88 % |
| Orbite et marche, 97 puis 78 vues | Inchangées à 11,31 et 19,65 % | Inchangées à 1,40 et 2,02 % |

Sur l’armoire, le nombre absolu d’erreurs augmente de 185 pour 372 181 occultations correctes supplémentaires. Sur le bureau long, les erreurs passent de 78 107 à 79 121. L’extension laisse encore visibles de nombreux fragments qui devraient être cachés. Sur le sol bas, une seule image sur 245 fournit un complément. Les taux décrivent les fragments testés à neuf distances, pas le pourcentage d’images où le rendu serait convaincant.

Après choix des paramètres, quatre relectures supplémentaires sans classes permettent de contrôler le comportement sur d’autres projections. Sur `freiburg1_desk` et `freiburg1_desk2` en grand champ, la couverture passe respectivement de 11,30 à 11,35 % et de 6,19 à 6,23 %, sans erreur supplémentaire. En rotation et en vue quasi fixe (`walking_rpy` et `walking_static`), la méthode conserve le rendu antérieur, respectivement 0,77 et 0 % sur le seul relief. Ces mesures excluent la couche dédiée aux personnes.

### Contrôles de séparation et coût

`BaseContourTest` évalue huit configurations, deux polarités, quatre hauteurs, avec et sans perturbations, avec déplacement puis rotation pure. Soit 256 parcours de neuf images. Le complément isolé apporte 55 358 pixels sur 271 096 pour le panneau et 71 442 sur 251 224 pour le panneau percé. Aucun débordement compté dans l’ouverture, sur les sols plats unis ou à motifs des essais, sur le masque de personne ou pendant les rotations pures. Le cas surélevé produit une borne en retrait sur sa seule face visible. Aucun point de support n’est déduit sous ce panneau. `ParallaxBoundTest` avec tout le relief confirme 110 845 pixels sur 260 592, aucun débordement et aucun masquage du tapis.

**Android 13 émulé.** Les 14 tests passent à froid et à chaud. Sur la marche, le coût médian de ce contrôle atteint 0,354 puis 0,295 ms. Le 95ᵉ percentile atteint 2,643 puis 1,527 ms. Un essai supplémentaire sur l’armoire exécute le traitement sur 224 des 229 vues. Il complète 135 vues avec 189 612 pixels au total, sans atteindre le plafond. Sa durée médiane est de 1,878 ms et le 95ᵉ percentile de 4,141 ms. Le modèle de segmentation seul prend 76 ms en médiane sur cette série. Ces valeurs mesurent l’émulateur sur le poste, sans établir la charge sur Redmi.

## Mémoire du sol près de l’horizon

**Ce que révèle la troisième prise RC5.** L’objectif était réglé à 1,80 m et l’inclinaison médiane proche de 6° vers le bas. Sur 20 758 analyses, 18 288 signalent des repères faibles. Dans ce sous-ensemble, 16 604 ne tentent aucune mise en correspondance et 16 563 sélectionnent moins de huit points. Deux références locales sont enregistrées, mais la mémoire des vues confirmées reste vide sur la prise. Le nombre de points disponibles est une cause de perte identifiable. Ces journaux ne contiennent pas les intensités de l’image qui permettraient de rejouer la sélection sur cette prise.

**Adaptation.** La grille normale reste prioritaire. Sur une vue peu inclinée et sans mouvement flou, si elle n’apporte pas de solution forte et fournit entre 2 et 13 points, `FloorBand` repère dans chaque colonne la partie qui pourrait être du sol à moins de 3,80 m. La grille de secours couvre cette zone avec huit colonnes et jusqu’à quatre lignes. Deux points doivent être séparés d’au moins huit pixels. La recherche d’un détail peu contrasté examine les deux axes de la bande, même si les meubles dans le reste de l’image sont très contrastés.

L’essai supplémentaire démarre uniquement si les recherches ont consommé moins de 55 ms. Il réutilise la vérification des correspondances dans les deux sens. Il faut au moins douze points cohérents, 81 % de cohérence et une erreur moyenne au plus égale à 12 mm. Si une première solution existe, l’écart en trois dimensions doit rester sous 25 mm. Sur la recherche étroite de trois pixels, l’écart admissible à la prédiction est de 10 cm, réduit à 5 cm si l’erreur moyenne dépasse 10 mm. Cette limite porte sur la correction d’une mesure. Elle ne limite ni la marche ni le déplacement du téléphone.

**Origine et retours.** Avant le premier repère protégé, seule une paire locale validée dans la bande peut fournir ce complément. Elle ne crée aucune origine. La mémoire exige des observations successives acceptées. Pour vérifier une vue mémorisée dont l’étendue verticale couvre moins de 24 % de l’image, il faut au moins 16 points, 86 % de cohérence, 68 cm d’écart en profondeur, une couverture suffisante de la bande et une seconde vérification répartie sur les deux moitiés et trois lignes au moins. Deux retours successifs doivent indiquer le même déplacement que le suivi local pour corriger la caméra. Le mode Fixe conserve la position et le cap de Moka.

### Essais avec déplacement connu

Sur les paires synthétiques, seule la recherche relative est évaluée. La seconde pose sert à mesurer l’erreur après calcul. Les deux variantes utilisent la même première hauteur et les mêmes orientations légèrement perturbées. Sur 600 paires, le calcul avec la seule grille normale donne 377 solutions, dont 114 fortes. Le complément en donne **564, dont 472 fortes**. Le nombre de solutions à 3 cm ou moins passe de 368 à 556. Les deux variantes ont zéro erreur au-dessus de 5 cm et écartent les 480 paires de contrôle sans texture, avec répétitions ou bruit. Le nombre de candidats vérifiables pour un retour passe de 23 à 268. Une paire ne suffit pas à corriger la position.

Sur 48 séries se déplaçant de quelques centimètres, la mémoire conserve au moins une vue dans 48 cas. Sur les retours, la vérification visuelle accepte 388 des 480 images du même sol et aucune des 480 images d’un décor changé. Le test vérifie séparément le besoin de deux retours concordants, la perte de la confirmation après une interruption et le refus d’un mouvement opposé.

Pour vérifier l’effet sur le suivi, `FloorBandJourneyTest` fait passer 40 allers-retours d’environ 27 cm par le calcul asynchrone et la fusion. L’orientation est connue, les pas sont nuls, la hauteur fixée à 1,80 m. Quatre images consécutives sans texture interrompent l’aller. La moitié des parcours commence après une première vue protégée inclinée de 47°. Le temps simulé neutralise la charge de la machine. Les quatre textures sont observées à 0, 3, 6, 9 et 12°.

| Sur 40 allers-retours, 3 000 acquisitions | [Avant le complément](https://github.com/goldaj/arpet/commit/4467903143b2905bd64974c776a4608297062174) | [Avec le complément](https://github.com/goldaj/arpet/commit/cf5d68ec3bdb56a1cab53911d0ab66eb79ef4d11) |
| --- | ---: | ---: |
| Mesures acceptées | 2 237 | 2 785 |
| Parcours avec une vue en mémoire locale | 4 | 31 |
| Parcours avec retour confirmé | 0 | 15 |
| Déplacement estimé atteignant au moins 25 cm | 19 | 40 |
| Médiane des erreurs maximales par parcours | 4,9 cm | 2,35 cm |
| Erreur maximale observée | 27,2 cm | 5,1 cm |
| Plus grande erreur en fin de parcours | 10,3 cm | 4,6 cm |

Sur les dix parcours les moins contrastés, la médiane des erreurs maximales passe de 24,9 à 2,3 cm. Les mesures sont arrondies au millimètre avant calcul des médianes. Ce contrôle ne représente ni les pas réels ni la qualité des capteurs du Redmi.

### Vérification sur des pièces filmées

Le banc utilise des paires issues des [séquences RGB-D de la TUM](https://cvg.cit.tum.de/data/datasets/rgbd-dataset/download). Les deux variantes reçoivent les intensités, la première hauteur et les orientations de référence. Les déplacements et hauteurs à l’arrivée servent uniquement à l’évaluation. La profondeur de référence ne participe pas au repérage. La grille est essayée sur des paires isolées, avant la prise en compte du repos du téléphone, des capteurs et de la fusion.

| Groupe de paires | Paires | Solutions | Dont fortes | Erreur ≤ 3 cm | Erreur > 5 cm |
| --- | ---: | ---: | ---: | ---: | ---: |
| Huit premières séries | 932 | 490 → 496 | 135 → 149 | 111 → 118 | 227 → 227 |
| Pièce et quatre séries de marche à cadence plus élevée | 1 623 | 491 → 659 | 118 → 378 | 263 → 413 | 94 → 94 |
| Quatre contrôles supplémentaires dont deux autres cadences | 223 | 54 → 73 | 12 → 34 | 16 → 31 | 34 → 34 |

Une première variante avait ajouté une erreur de 12,5 cm sur un bureau. Les cinq séries du deuxième groupe, réservées au départ, ont ensuite servi à isoler trois erreurs nouvelles et une aggravation au-delà de 5 cm. La limite appliquée à une correction incertaine les écarte. Les groupes partagent certaines scènes et certaines images. Ils ne constituent pas une validation indépendante de la version finale. **Les erreurs antérieures subsistent**, notamment sur des plans de travail au-dessus du sol. Sur une série de bureau, les 19 solutions dépassent toutes 5 cm dans les deux variantes. Une surface texturée vue sous un seul angle ne garantit pas une mesure de sa hauteur réelle.

### Temps accordé à la recherche de repères

La [régulation de la bande](https://github.com/goldaj/arpet/commit/39ee60af46981bea10c42b5a11e54262ba49bd65) vérifie le temps écoulé entre les colonnes de recherche et par groupes de quatre points. Au-delà de 55 ms, l’analyse conserve le travail déjà fait et renonce aux tentatives supplémentaires. Un groupe peut dépasser le seuil avant le prochain contrôle. Cette limite concerne le complément de recherche, sans garantie sur la durée totale d’une image.

Sur Android 13 émulé, 15 essais sur 15 passent à froid, puis à chaud. Sur 24 images proches de l’horizon, le complément atteint la limite 10 fois à froid, aucune à chaud. Les deux passages conservent 714 points. Le temps de calcul médian vaut 13,9 puis 13,1 ms. Les durées écoulées au 95ᵉ percentile valent 98,5 et 25,7 ms. Ces mesures incluent les effets de l’ordonnancement de la machine hôte.

## Distinguer une surface haute du sol

Quand le téléphone se rapproche d’un bureau, les détails du plateau défilent plus vite que ceux du sol. Si le logiciel prend ces détails pour le sol, il surestime le déplacement et change trop la hauteur de la caméra virtuelle. La RC7 traite cette erreur aux deux échelles de temps du suivi. Le point d’appui de Moka et sa taille physique ne changent pas.

### Avec une géométrie déjà connue

[Correction géométrique](https://github.com/goldaj/arpet/commit/755805029a4cc8c4f3e3258b986277d88defba42) · [Contrôles](https://github.com/goldaj/arpet/actions/runs/49134920306)

`SupportPlane` utilise une copie de la carte établie **avant** l’image de référence, dans le même repère. Elle garde jusqu’à six surfaces de 26 à 140 cm de haut et 64 échantillons par surface. La dernière observation de la surface date de 1,5 s au plus à la référence. Chaque échantillon a été observé au moins deux fois. Une catégorie d’objet ou un simple rectangle à l’écran ne suffit pas.

Sur une solution visuelle de neuf points cohérents au moins, le programme vérifie que la majorité recoupe le plateau. Au moins quatre points bien répartis doivent tomber à 15 cm ou moins de la géométrie mesurée. Il écarte les niveaux ambigus, les repères périmés et les observations mobiles. Si la hauteur du plateau est `y`, la hauteur de l’objectif `h` et le rapport de hauteurs mesuré `r`, la nouvelle hauteur vaut `y + (h − y) × r`. La translation utilise elle aussi la distance entre l’objectif et le plateau. Cette observation ne crée ni nouvelle référence, ni preuve d’obstacle, ni confirmation de sol.

Le test analytique réduit l’erreur maximale de 2,86 à 0,21 cm. Le contrôle par paires `--support` reconstruit les surfaces avec les poses de référence des **vues antérieures**. Pour chaque paire, les deux variantes connaissent la position de départ et les orientations. La position d’arrivée sert à noter le résultat. Cette méthode isole l’effet d’une bonne carte antérieure. La carte et la pose du téléphone peuvent être moins justes.

| Paires filmées | Paires | Solutions acceptées | Erreurs > 5 cm | Corrections comparables | Erreur médiane sur ces corrections |
| --- | ---: | ---: | ---: | ---: | ---: |
| 14 séries, toutes cadences confondues | 3 904 | 1 502 → 1 505 | 351 → 291 | 180 | 4,09 → 0,79 cm |
| Dont le contrôle `freiburg1_xyz` | 264 | 228 → 228 | 54 → 36 | 100 | 3,70 → 0,73 cm |
| Autre contrôle, rotations `freiburg1_rpy` | 239 | 198 → 198 | 18 → 18 | 0 | — |

Sur les 193 propositions du premier groupe, 180 sont acceptées dans les deux variantes et trois sont acceptées uniquement avec la correction. Parmi les 180, aucune erreur ne s’aggrave. Le maximum après correction reste à 5,64 cm. Les cadences et les traitements de couleur différents peuvent réutiliser les mêmes images. Le résultat ne mesure pas un gain indépendant sur 3 904 lieux.

### Quand la carte manque et que le téléphone vise presque droit devant

La troisième prise RC5 compte 100 462 images sur 102 399 sous le seuil d’inclinaison de la voie optique rapide, soit 98,1 %. L’inclinaison médiane est proche de 6° vers le bas. Le téléphone fournit peu de sol dans ces conditions. Supprimer le seuil seul donne jusqu’à 13,4 cm de faux déplacement par paire face à un mur dans un premier essai synthétique.

La RC7 examine la pente du mouvement dans la bande basse de l’image, après retrait de la translation apparente sur les trois axes et de la variation de luminosité. Une vue trop uniforme, une pente mal déterminée ou un mouvement non confirmé ne suffit pas. Même devant une surface qui paraît horizontale, **la voie proche de l’horizon ne peut pas déplacer la caméra à elle seule**.

`MotionPlane` compare l’évolution de la vitesse optique à l’accélération intégrée exactement entre les expositions. Il regroupe les mesures en blocs disjoints d’au moins 86 ms pour atténuer le bruit. Il faut au moins cinq blocs et une accélération exploitable. Les distances sont ramenées à la même exposition par les rapports de hauteur successifs. Le contrôle requiert trois estimations concordantes au minimum, au moins 72 % d’accord et une corrélation moyenne de 0,90 ou plus. Une interruption casse la chaîne. Le calcul conserve au plus 105 intervalles sur 2,15 s.

Un sol déjà confirmé est prioritaire. À cadence normale, la correction rapide ne réduit l’amplitude que si le plan mesuré est nettement plus proche. Sur la voie lente, seul un déplacement local peut en bénéficier, si les intervalles coïncident et que le déplacement sur les trois axes est compatible. Le contrôle des ruptures de vitesse verticale reste actif. Aucun de ces calculs ne peut déplacer une ancre fixe, définir seul une hauteur de meuble sur la carte ou déclencher un retour en mémoire.

**Contrôle à faible inclinaison.** Sur 10 920 intervalles synthétiques à 30 Hz, aux inclinaisons de 0°, 3°, 6°, 9° et 11,3°, le détecteur propose 1 943 mesures optiques sur les 3 150 intervalles de sol. L’erreur médiane des propositions vaut 2,77 mm, le 95ᵉ percentile 5,96 mm et le maximum 16,87 mm. Sept dépassent un centimètre. Aucun des 7 770 intervalles négatifs, dont 3 360 face à des murs, ne donne de proposition. Ces décomptes précèdent le vote inertiel. Les tests de distance couvrent aussi les démarrages, arrêts, changements de hauteur, vitesses constantes, interruptions et absences de capteur.

### Fusion avec des mesures d’accélération enregistrées

Le banc `--inertial` compare la même version avec et sans `MotionPlane` sur cinq séquences [RGB-D de la TUM](https://cvg.cit.tum.de/data/datasets/rgbd-dataset/download) à leur cadrage initial. Il exploite l’intensité, la hauteur de départ, les orientations de référence et les [accélérations de la caméra](https://cvg.cit.tum.de/data/datasets/rgbd-dataset/file_formats). Le capteur est rééchantillonné à 100 Hz et étalonné sur `freiburg1_rpy`. Le suivi reçoit un résultat lent toutes les trois vues, avec une horloge de rendu décalée de 24 ms. Les positions ultérieures servent uniquement à l’évaluation. Aucun pas, aucune carte de référence ni hauteur de meuble imposée. L’essai évalue la fusion locale en l’absence de ces aides. La séquence d’étalonnage et les séquences ayant guidé les réglages ne sont pas un test à l’aveugle.

| Séquence | Vues | Corrections rapides / locales | Erreur de position médiane (cm) | Position au 95ᵉ percentile (cm) | Erreur finale (cm) | Déplacements erronés de plus de 5 cm |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Bureau | 585 | 242 / 48 | 106,57 → 53,57 | 146,55 → 106,27 | 96,90 → 49,90 | 95 → 64 |
| Sol | 1 197 | 0 / 0 | 14,09 → 14,09 | 44,03 → 44,03 | 10,79 → 10,79 | 6 → 6 |
| Pièce | 1 360 | 175 / 37 | 143,59 → 138,63 | 488,47 → 424,61 | 461,99 → 420,09 | 109 → 99 |
| Translations | 794 | 428 / 8 | 21,70 → 20,75 | 34,91 → 36,50 | 28,46 → 28,52 | 63 → 41 |
| Rotations | 702 | 0 / 0 | 27,81 → 27,81 | 51,29 → 51,29 | 51,08 → 51,08 | 27 → 27 |

Sur 4 638 vues, après retrait des cinq vues initiales et de quatorze intervalles de plus de 105 ms, les écarts de déplacement supérieurs à 5 cm passent de **300 à 237 sur 4 619 intervalles**. L’erreur de position peut s’accumuler malgré cette amélioration. Elle atteint encore 4,20 m en fin de parcours dans la pièce. Sur les translations, le 95ᵉ percentile de l’erreur de position augmente de 1,59 cm. La voie de faible inclinaison n’a fourni aucune correction sur ces cinq cadrages. Son contrôle repose sur les essais à mouvement connu. Ces résultats ne prouvent ni l’immobilité de Moka dans la pièce réelle ni la fluidité sur Redmi.

## Contrôles Android du code retenu

Deux séries ont été lancées à froid sur un émulateur Android 13 limité à deux cœurs et 2 Gio. Chacune a ensuite été répétée sans redémarrage. L’APK d’instrumentation reçoit les images de test séparément. Chaque série contient **16 tests exécutés, aucun ignoré, aucun échec**.

| Passage | Correctifs inertiels / propositions confirmées | Temps processeur du suivi rapide au 95ᵉ percentile | Recherche de points écourtée sur 24 vues | Intervalle maximal demandé au relief | Durée médiane de la segmentation |
| --- | ---: | ---: | ---: | ---: | ---: |
| 1, à froid | 31 / 47 | 3,62 ms | 13 | 920 ms | 179 ms |
| 1, à chaud | 31 / 47 | 2,73 ms | 0 | 173 ms | 87 ms |
| 2, à froid | 31 / 47 | 4,59 ms | 12 | 920 ms | 160 ms |
| 2, à chaud | 31 / 47 | 2,64 ms | 0 | 286 ms | 89 ms |

Le test à 6° simule 48 intervalles de 30 ms, un objectif à 1,80 m du sol, un plateau 90 cm sous l’objectif et une accélération de 0,60 m/s². Sur chaque passage, le plus grand écart des 31 déplacements retenus vaut 0,415 mm. La variante sans données inertielles ne produit aucun déplacement. Le temps écoulé au 95ᵉ percentile atteint 20,90 ms lors du second démarrage à froid.

Dans les quatre essais, les quatre contrôles successifs du mur conservent 1 460 pixels à froid et 6 196 à chaud. La silhouette retardée élimine respectivement 964 et 1 944 pixels au centre sans effacer le relief voisin. La durée d’une inférence est indépendante de la cadence de rendu. Ces mesures sur le poste ne permettent pas de prédire une fréquence d’images sur le Redmi.

## Livraison privée

APK signé 1.0.0-rc.7, code 25, 24 259 208 octets. SHA-256 `71d671b7fb519b5254015abea428a32ce0118155d95ac7975dde95a62a0bcbaa`. Le contrôle du paquet confirme la compatibilité de signature et le code croissant depuis la RC5 et la RC6, les trois modes, la configuration privée et le mode non débogable. La CI du code est passée. Les tests de migration d’un profil existant et la recette physique restent ouverts à la demande de livraison immédiate.
