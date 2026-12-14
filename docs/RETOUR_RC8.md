# Retour sur les trois prises Lite de la RC8

**Analyse du 14 décembre 2026** · [Code Android évalué, version 1.0.0-rc.8, code 26](https://github.com/goldaj/arpet/commit/bd3b2fdcd8c4ecb9d43e46c93ecf1c57d8735bbd) · [Essais avant livraison](ESSAIS_RC8.md) · [Relais](RELAIS_SPATIAL.md)

La collecte continue est visible sur les trois prises. La mémoire des vues, le relief utilisable à l’instant présent et le masquage du corps suivent trois évolutions distinctes. Le cas le plus utile pour reprendre le développement est la **prise C de 5 min 10 à 5 min 14**.

## Sources et limites

Trois MP4 privés et leurs trois journaux compressés, examinés dans l’ordre des prises des 13 et 14 décembre. Les images ont été échantillonnées sur toute la durée, puis plus densément sur les passages signalés. Les événements ont été lus sur les intervalles correspondants. Les noms des lieux, médias, empreintes, coordonnées et accès restent hors du dépôt. Les lettres ci-dessous sont de simples repères de lecture. Les résultats décrivent ces prises et cette version. Ils ne mesurent ni les dimensions réelles des pièces ni la précision sur d’autres téléphones.

| Prise | Durée du MP4 | Vues du lieu | Mesures de relief | Occurrences d’objets fixes avec distance utilisable | Plus forte fraction de Moka estimée cachée |
|---|---:|---:|---:|---:|---:|
| A · espace étroit | 2 min 18 | 60 → 208 | 580 | 1 sur 4 | 14,3 % |
| B · première exploration | 1 min 30 | 220 → 382 | 173 | 9 sur 18 | 0 % sur les rendus évaluables |
| C · longue exploration du même lieu que B | 7 min 19 | 385 → 1 365 | 1 079 | 46 sur 84 | 34,7 % |

Début lu à l’écran et dernière valeur de `lite.visit` avant la fin de chaque prise. Le compteur peut évoluer entre deux vidéos. Les 980 vues ajoutées en C sont des signatures retenues, sans garantie de 980 angles indépendants. La première lecture spatiale du premier journal indique une fiche et 199 vues au total, compatible avec la reprise antérieure. Il ne prouve pas l’import individuel des 193 signatures préparées pour la mise à jour privée. Aucun événement de restauration ne l’atteste dans ces trois journaux.

### Prise A

- Vers **1 min 16 à 1 min 24**, l’encadrement, le retour de paroi et la rupture de sol sont visibles. Moka semble remonter sur la paroi. Vérifier la jonction sol–mur et la distance au premier obstacle.
- Trois classifications « canapé » sans distance exploitable sont peu plausibles sur cette séquence. Aucun plateau surélevé confirmé. À 1 min 55 et autour de 2 min 01, les masques sont brefs et partiels. Examiner séparément surfaces transparentes, reflets et bords opaques.
- Le centre projeté de Moka est dans le champ environ 91 % du temps. C’est le meilleur des trois cas pour contrôler les parois proches.

### Prise B

- Le sol et les meubles sont lisibles au début. Le compteur continue de progresser. Avant le MP4, lors d’un passage sans attribution, le journal indique une reconnaissance confirmée. Cela ne prouve ni le nom reconnu ni une pose correcte.
- Vers **49 à 57 s**, puis **58 à 63 s**, l’estimation de hauteur reste proche du plancher logiciel de 40 cm. Sur la prise, elle varie de 0,40 à 2,26 m. L’hypothèse de dérive est sérieuse. Il manque une mesure extérieure de hauteur pour calculer l’erreur.
- Le centre projeté est dans le champ environ 8 % du temps. Sur 4 614 rendus, 411 seulement ont une estimation de masquage définie. Aucun de ces 411 résultats n’est positif. Éviter de compter les vues hors champ comme des échecs d’occultation.

### Prise C

| Temps depuis le début du MP4 | Lecture humaine et confrontation aux mesures |
|---|---|
| 0 à 1 min 30 | Joints du sol, façades et ouvertures visibles. Peu de sol consolidé et hauteur très variable. La caméra est souvent tournée ailleurs que vers Moka. |
| 1 min 35 à 2 min 30 | Les rangées d’étagères produisent des détails et des lignes répétitifs. Il faut relier les niveaux à un volume commun et distinguer des zones semblables. Les plantes et objets décoratifs changent l’apparence de ces repères. |
| 3 min 10 à 4 min 05 | Plusieurs meubles reviennent dans le champ. L’identité de la zone à travers les changements d’angle reste à établir. Un nouvel appui Libre est signalé vers 4 min 14. |
| 4 min 54 à 5 min | Moka se superpose au bord de la table basse. Le masquage apparaît vers 4 min 58 puis disparaît. |
| 5 min 10 à 5 min 14 | Le corps semble posé sur le plateau. L’élévation virtuelle reste nulle. Plusieurs surfaces horizontales sont enregistrées au même moment. Voir le contrôle ci-dessous. |
| 5 min 17 à 5 min 24 | Le masquage revient par intermittence au bord du meuble. La position horizontale de Moka est restée constante entre 4 min 55 et 5 min 24. |
| 6 min 35 à 7 min | Le canapé est reconnu à plusieurs reprises. Le relief passe de 179 points actifs, 12 fragments d’obstacles et un plateau vers 6 min 46 à un point, zéro fragment et zéro plateau vers 6 min 55. La fiche du lieu dépasse alors 1 300 vues. |

Le centre projeté est dans le champ environ 30 % du temps. Sur 22 793 rendus, 7 460 ont une couverture estimable, 219 une valeur positive. **Ce quotient ne mesure pas un taux de réussite.** Il faudrait annoter les moments où un premier plan devrait effectivement cacher Moka. Le décalage médian des 323 résultats de segmentation asynchrones est d’environ 463 ms. Une association par ordre d’arrivée fausserait la comparaison.

| Catégorie de la RC8 | Occurrences | Distance déclarée utilisable | Dont simple borne obtenue par projection vers le sol |
|---|---:|---:|---:|
| Canapé | 34 | 26 | 16 |
| Chaise | 20 | 8 | 7 |
| Écran | 16 | 6 | 6 |
| Plante | 11 | 5 | 4 |
| Table | 3 | 1 | 1 |
| **Total** | **84** | **46** | **34** |

Les 12 autres estimations utilisables viennent de l’appui apparent au sol. Aucune des 84 occurrences ne reçoit la source `BOTH` qui combine profondeur stéréo et appui. Les 84 résultats sont asynchrones. Pour 30 occurrences, on retrouve des points de relief mesurés à la même exposition, ce qui ne suffit pas à les attribuer à l’intérieur de la bonne silhouette. Les obstacles purement géométriques peuvent exister en parallèle.

Sur les 1 079 mesures géométriques de C, les plateaux apparaissent **795 fois** en comptant les répétitions. Aucun de ces enregistrements ne porte une catégorie de meuble ni une validation d’abri. Jusqu’à six plateaux coexistent autour du meuble. Cela peut correspondre à plusieurs niveaux, à des fragments ou à des erreurs d’échelle. Une fusion aveugle ferait disparaître des ouvertures réelles.

## Reproduire le désaccord de la table

Le calcul suivant se fait localement avec le journal privé de C. Le lecteur existant permet de retrouver la fenêtre, la comparaison indépendante ci-dessous reste à automatiser.

```bash
python -B tools/read-session.py "$PRISE_C" --video 1 --at 312 --window 2
```

1. Associer chaque MP4 au `video.stop.file` correspondant. Prendre `startMs` et `stopMs` de cet événement. Les journaux A et B incluent respectivement deux et une tentatives précédentes arrêtées sur perte de focus. En C il n’y a qu’une prise. Vérifier version, chronologie et pertes d’événements. Un décalage léger avec le MP4 est possible.
2. Prendre le temps relatif `(elapsedMs − startMs) / 1000`. Sur l’intervalle semi-ouvert **[310, 314[ s**, sélectionner `lite.spatial.measured == true`. Il reste 20 expositions distinctes sur 24 événements spatiaux. Écarter les republications asynchrones. Associer à chaque mesure le dernier `pet.draw` qui la précède dans le temps du journal. Comparer aussi au rendu proche de `captureNs` sur la même horloge monotone. Ne jamais soustraire directement les nanosecondes aux millisecondes.
3. Lire `cameraWorldM` et `centreWorldM` dans le même repère. Pour chaque bloc de dix valeurs de `shelfData`, prendre le centre horizontal, la hauteur, les deux composantes de l’axe, la longueur, la profondeur, la catégorie, le nombre d’appuis et le drapeau d’abri. Vérifier que le centre est projeté devant la caméra et dans l’image.
4. Appliquer le calcul ci-dessous, en mètres. Compter une seule intersection par exposition même si plusieurs surfaces conviennent.

```text
C = objectif                     M = centre du corps
V = M − C                        R = max(radiusXM, radiusYM)
si abs(V.y) est quasi nul, ignorer le plan parallèle
u = (hauteur_plateau − C.y) / V.y
exiger 0 < u < 1 et (1 − u) × norme(V) >= R
Q = C + u × V
(dx, dz) = Q.xz − centre_plateau.xz
longitudinal = abs(dx × axe.x + dz × axe.z)
transversal  = abs(dz × axe.x − dx × axe.z)
exiger longitudinal <= longueur / 2 − 0,03
exiger transversal  <= profondeur / 2 − 0,03
```

**Résultat de référence** — 13 des 20 mesures passent ce filtre avec une marge de 3 cm. Les 210 rendus du même intervalle donnent `coverEstimate = 0`. L’association au plus proche de l’exposition donne aussi 13 sur 20. Une marge de 8 cm réduit le résultat à 7 ou 8 selon la synchronisation. Les marges servent à étudier la sensibilité du diagnostic. Ce ne sont pas des seuils produit.

La contradiction justifie une enquête. Un rectangle peut englober du vide. Un plateau déduit d’une pose erronée peut être mal placé. Le test vise le centre du corps avec un rayon approché. Il ne connaît ni l’opacité réelle ni les fragments dessinés par le GPU. **Ne pas viser artificiellement 13 occultations sur 20.** Rechercher la cause pour chaque occurrence, puis mesurer sur une scène indépendante avec profondeur connue.

## Conventions de lecture

- `lite.visit.views` porte sur le lieu choisi ou le brouillon. `lite.spatial.views` additionne les fiches. Les événements de visite sont échantillonnés. Le préfixe du journal envoyé avec la vidéo peut précéder le choix final. La RC8 ne journalise pas les noms.
- `objectData` utilise douze valeurs par occurrence. Indices à partir de zéro, classe en 0, source en 7, profondeur en 8, marge en 9, appuis en 10 et utilisabilité en 11. Se limiter ici aux classes 9, 11, 16, 18 et 20. Les catégories et l’ordre des sources sont ceux du code évalué.
- Pour la présence à l’écran, intégrer le temps entre rendus dont le centre `centreUvDepthM` a une profondeur positive et deux coordonnées dans [0, 1[, avec intervalles plafonnés à 150 ms. Un bord du corps peut rester visible quand le centre sort.
- Une couverture indéfinie est exclue. Zéro peut aussi signifier l’absence de texture de profondeur. La [procédure de reprise](RELAIS_SPATIAL.md#premier-correctif) détaille les instruments à ajouter.
- Les quatre captures antérieures ont servi à la [reprise de la RC7](ESSAIS_RC8.md#reprise-facultative-de-prises-antérieures). Garder séparés ce lot, les trois prises RC8 et les séquences RGB-D du banc. Les versions, les parcours et les dénominateurs diffèrent.
