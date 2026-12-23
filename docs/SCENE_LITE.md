# Voir les contours de la pièce et vérifier leur profondeur

**12 décembre 2026 · AP-LITE-014 · [candidat 0.9.4-dev, code 15](https://github.com/goldaj/arpet/commit/be0090dcc56dab657cb1d0f928aba5df72803b21) · [Backlog](BACKLOG.md) · [Diagnostic](DIAGNOSTIC.md)**

[Retour du téléphone, carte et nouvelle campagne 0.9.5](CARTE_LITE.md)

## Essai précédent et décision

Le propriétaire observe encore un glissement, notamment en tournant. Les bords de meubles et les lignes du sol restent absents des tracés de la [0.9.3](https://github.com/goldaj/arpet/commit/831ac60cedff8c42717e8544f82478df89bca1ce). Les segments de cette version représentent surtout des déplacements de points, des rejets et la projection du repère virtuel. Une ligne visible dans le décor pouvait rester entièrement ignorée.

Éléments agrégés du 12 décembre, issus de la vidéo de 229,6 s et du journal de la 0.9.3. Les temps des mouvements sont relatifs au début déclaré de la prise, avec une incertitude sur la synchronisation vidéo.

| Observation | Conséquence pour le suivi |
| --- | --- |
| 126 523 événements, aucune perte signalée. Sur 8 782 rendus en Fixe, écart de position virtuelle et de cap nuls. | La projection peut glisser si la caméra estimée dérive. Conserver le verrou du compagnon. |
| 1 602 analyses, 983 solutions, 615 rejets et 4 origines. Latence médiane de 183 ms, 95e centile de 317 ms. 41 au-delà de 350 ms. | Dessiner les premiers segments sans attendre la résolution de la pose. Éviter de retarder systématiquement la recherche locale. |
| De 104 à 124 s, 138 solutions sur 151 analyses. Aucun retour confirmé dans la session. | Le nombre de points suivis ne mesure pas à lui seul la qualité de l’appui. Contrôler aussi les corrections de position. |
| Vers 127,27 s, correction horizontale de près de 15 cm sur un axe, vitesse estimée de 0,492 m/s sur cet axe. | Distinguer une correction sur une ancienne référence d’une vitesse à extrapoler. Le déplacement physique réel n’est pas connu. |

Une petite IA locale est autorisée si la fluidité le permet. Pour cet essai, la priorité va à la géométrie mesurable. Une étiquette de meuble ne fournit à elle seule ni sa distance ni la translation de la caméra. Aucune dépendance de modèle, permission ou connexion ajoutée. La classification d’objets, la segmentation des surfaces et une carte dense restent des pistes à évaluer.

## Lire les tracés

Conserver **Vision** et ouvrir **Tracés**. **Contours** montre les bords et le compagnon avec ses repères. **Calculs** montre le suivi antérieur et **Tout** réunit les couches. **Masquer** conserve l’analyse et les mesures. Le menu et les autres modes gardent leur fonctionnement.

| Couleur | Interprétation |
| --- | --- |
| Turquoise | Contraste immédiat du flux si les dérivées GPU sont disponibles. Les traits droits avec liseré sont les segments extraits sur l’image d’analyse. |
| Blanc sur un bord | Coin ou jonction en T. Un croisement simple n’implique aucune jonction physique. |
| Vert clair, orange, violet | Arête estimée dans le repère local, respectivement verticale, horizontale ou oblique par rapport à la gravité. Une horizontale réelle peut apparaître inclinée sur l’écran. |
| Jaune | Appui virtuel du compagnon, à comparer à une marque physique. |

## Principe et limites

1. **Observation.** Un calcul indépendant et de priorité réduite réutilise la même image monochrome 128 × 192 que le suivi. L’image source ne contient ni l’animal ni les traits. Recherche dans toute l’image, jusqu’à 36 segments et 24 sommets. Le rendu peut afficher les observations sans attendre le calcul du sol. Les rayons 2D sont corrigés en rotation, avec une validité limitée à 315 ms. Une translation rapide peut laisser un décalage. Le tracé GPU instantané est facultatif.
2. **Parallaxe temporelle.** L’association entre vues doit être réciproque et suffisamment distincte du deuxième choix. Chaque piste conserve au plus six observations géométriques. Deux plans de visée séparés proposent une droite. Un troisième point de vue indépendant doit la confirmer. Les contrôles portent entre autres sur la base de 9,5 cm, l’angle, le recouvrement et l’erreur de reprojection. Les seuils sont expérimentaux. La rotation seule ou un mouvement parallèle à une arête peuvent laisser sa profondeur indéterminée. Le dessin 3D est reprojeté jusqu’à 450 ms. Un retour confirmé, une nouvelle session ou une interruption rompent les pistes.
3. **Aide à la caméra.** En cas de perte brève du sol, au moins quatre arêtes déjà triangulées avant l’image testée doivent s’accorder. Chaque arête doit rester compatible avec une estimation refaite sans elle. Le système vérifie le conditionnement, la hauteur, la fraîcheur, le gain de reprojection et la cohérence avec la prévision. Il applique 55 % d’un écart inférieur à 10 cm à la base de la paire suivante. Une future mesure doit encore réussir. Aucun déplacement direct du compagnon, obstacle ou changement de cap ne découle d’une ligne. Les poses Lite déterminent l’échelle. Une scène mobile ou un motif répété peut induire une erreur commune.
4. **Retour et coût.** Deux comparaisons compatibles sur une ancienne vue, avec amélioration des résidus angulaires vérifiée point par point, peuvent déclencher un recalage progressif sans transformer la correction en vitesse. L’angle reste diagnostique. Après 60 ms sans solution, une comparaison secondaire peut être différée si une vue voisine est utilisable. La racine et la vue active gardent leur priorité. La prochaine alternative compatible est forcée.

## Relire le journal

- `lite.image.edgePreview` signale l’accentuation GPU. `lite.edges.preview` date les premières lignes disponibles sur le fil de rendu. `lite.construction` associe `previewNs`, `edgeNs` et le mode 0, 1 ou 2 aux couches de chaque rendu. Le calcul du contraste par pixel reste visible dans la vidéo seule.
- `lite.edges` contient la date de capture, les dimensions, les durées, les détections sautées, le nombre de pistes reprises et les remises à zéro. `xyxyStrength` regroupe les extrémités et la force par cinq, centres de pixels entiers depuis le bas gauche. `cornerXYIJ` relie chaque sommet aux deux indices de segments à partir de zéro, le deuxième encodé par −1 − indice pour un T.
- `trackIdViewsAngleRms` regroupe identifiant, vues, parallaxe en degrés et erreur en pixels. `class` vaut 0 en 2D, 1 pour une verticale, 2 pour une horizontale et 3 pour une oblique. Lire les six coordonnées locales en mètres de `xyzxyz` seulement pour les classes 1 à 3. `supportMatches`, `supportBeforePx`, `supportAfterPx`, `supportPosition` et `supportUsed` décrivent le recours aux arêtes. Les tableaux ne contiennent pas de pixels photographiques.
- `lite.analysis` expose notamment `sceneUsed`, `oldChecks`, `oldAgreement`, `oldAngleDeg`, `oldGain` et `deferred`. Une analyse interrompue en fin de session peut rester sans résultat. Relier les événements par le flux et la date de capture.
- `geometry.hidden` énumère les groupes filtrés. `python tools/read-session.py journal.jsonl.gz --video 1 --at 6 --svg vue.svg --visible-only` exporte les couches alors affichées. Retirer `--visible-only` pour retrouver tous les groupes. Les anciennes prises ne permettent pas de reconstruire les nouvelles pistes à partir des seuls points du sol. Garder les journaux et les exports privés.

## Contrôles du 12 décembre sur le candidat lié en tête

| Contrôle | Résultat et portée |
| --- | --- |
| Image de la prise précédente | Sur la première image de prévisualisation, zone caméra isolée de l’interface et réduite à 128 × 192, 36 segments et 7 sommets. Plusieurs segments coïncident avec les bords visibles du mobilier et du sol. Une image compressée ne mesure ni le rappel ni la profondeur. |
| Comparaisons historiques | Sur 413 comparaisons protégées rejouées avec les correspondances disponibles, une confirmation à 127,267 s. Les deux observations réduisent l’erreur des points exclus de 71,9 % et 64,3 %. Les positions au sol sont celles enregistrées. Cette relecture partielle ne mesure pas le gain réel. |
| `bash tools/check-core.sh --audit` | Réussi. Détection sur 180 orientations synthétiques à contraste 8 et bruit ±3, dégradé et bruit seul, traits fins, coins et T. Vérifications du fil de calcul, de la reprise, des tentatives différées et des deux sens de rotation. |
| Triangulation synthétique | Pour une verticale à 2,25 m, reconstruction sur les huit vues éligibles de dix, écart maximal en profondeur de 5,2 cm. Rejet des plans répétés, de la rotation seule et des associations ambiguës. Sur six lignes idéales, correction à moins de 1 mm d’une erreur de 3,4 et 3,5 cm sur les deux axes. |
| Coût isolé | `SceneEdgesTest --measure` sur JVM 17 locale, 300 essais après préchauffage, 12 lignes et 10 sommets. Médiane 0,329 ms et 95e centile 0,506 ms pour les segments et les sommets seuls. |
| APK Android | `:app:assembleDebug :core:check :app:lintDebug` réussis. Lint indique 0 erreur et 31 avertissements. Signature locale identique à la 0.9.3 et mise à jour en émulation Android 13. SHA-256 de l’APK de test local vérifié après transfert et installation, `2e36f9655248f286d405e4859f316f916f8112b2bd254bd081d457f2cb2c87d2`. |
| Émulation sur mire | 13 602 événements sans trou ni perte déclarée, 253 résultats d’arêtes. Médiane de 25 segments et 12 sommets, aucune profondeur déclarée. Détection et aide à la pose en 5,44 ms de médiane et 73,47 ms au 95e centile. Suivi et triangulation en 0,20 et 5,54 ms. Ces temps incluent l’ordonnancement de la machine émulée. |
| Enregistrement sur mire | MP4 H.264 sans son, 544 × 960, 343 images, 18,68 s décodées pour 19,83 s entre début et arrêt déclarés. Le délai de démarrage et les images manquantes limitent la synchronisation. 42 échecs de capture caméra et un passage au réglage de repli pendant la prise. Les mesures reprennent. Les trois filtres et le masquage figurent dans le journal. Les exports SVG des trois filtres ont les couches attendues. |

## Prochain essai physique

1. Calibrer une fois la hauteur, garder **Vision**, activer **Fixe** et placer le compagnon une seule fois sur une marque près d’un meuble. Activer **Tracés → Contours**.
2. Viser successivement le même bord en pivotant sur place puis en se décalant de 30 à 50 cm. Garder le pied du meuble et une partie du sol dans le champ. Comparer les lignes apparues, les changements de couleur et le nombre d’arêtes 3D pendant le mouvement.
3. Faire un arc, une pause, une flexion et un retour. Regarder la croix jaune et la marque, le diamètre projeté et les à-coups. Refaire une partie du trajet avec **Tout**, puis sans tracés ni enregistrement pour comparer le coût. Ne pas modifier le curseur de hauteur en route.
4. Comparer les rejets, les reprises, l’aide effective des arêtes et les délais de capture avant de conclure. Une absence d’aide malgré de nombreux segments orientera vers les associations entre vues ou la qualité des mesures de caméra. La stabilité physique, le taux de reconstruction et le coût sur Redmi restent ouverts.
