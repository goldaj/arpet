# Plan interactif et retour des deux prises RC10

15 décembre 2026 · 1.0.0-rc.11 · code 29 · [Code de perception b350b0c](https://github.com/goldaj/arpet/commit/b350b0c91211fa590e75136631380ced063c6962) · [Plan final b794fcb](https://github.com/goldaj/arpet/commit/b794fcbefd03996ee998aebc1e0b855a03a29f87) · [Contrôle sur téléphone](DIAGNOSTIC.md#campagne-100-rc11-du-15-décembre-2026) · [Procédure](DEVELOPPEMENT.md#mise-à-jour-privée-du-15-décembre-2026)

## Ce que sait réellement la carte

La pièce est reconnue visuellement. Les deux nouvelles prises ne contiennent aucun retour métrique confirmé dans un ancien repère. Même avec des milliers de vues, le téléphone ne sait donc pas situer une table déjà vue par rapport à la caméra actuelle. Le plan reste fragmenté. Fusionner toutes les zones par leur nom déplacerait des objets et créerait des murs fictifs.

| Indicateur RC10 sur l’intervalle filmé | M | N |
| --- | ---: | ---: |
| Durée du MP4 | 164,8 s | 74,6 s |
| Vues déclarées mesurées par le suivi de contours | 1 064 | 197 |
| Passages stéréo, dont sans point confirmé | 521 / 369 | 108 / 76 |
| Écritures géométriques, dont sans rayon | 521 / 371 | 107 / 77 |
| Rayons archivés, dont triangulations complémentaires | 727 / 0 | 116 / 0 |
| Sans rayon ni repère localisé | 302 | 53 |
| Vues avec au moins sept repères localisés | 61 | 6 |
| Ajustements épipolaires | 43 | 8 |
| Plateaux confirmés dans la géométrie locale | 0 | 0 |
| Projections vides / tentatives | 1 819 / 3 029 | 654 / 1 007 |
| Rendus avec occultation estimée / évaluables | 362 / 7 168 | 3 / 1 438 |
| Vues géométriques cumulées / zones au dernier relevé de la prise | 2 623 / 46 | 2 757 / 50 |

Les bornes de `tools/check-space.py` suivent les marqueurs d’enregistrement, fin exclue. La durée du journal M entre marqueurs est de 166,7 s. Pour N, une écriture tombe sur la borne finale. La visite atteint ensuite 2 758 vues géométriques et 4 158 signatures. Une mesure peut être archivée sans rayon. Les images du suivi et les écritures sont des flux distincts. Aucune durée maximale de visite n’est déduite de ces écarts.

- **M, autour de 18 à 23 s.** Pendant la traversée de la table basse, la limite visible de Moka hésite entre la tranche du plateau et le premier plan. Sur cet intervalle se concentrent 200 des 362 estimations positives. Les vues plus basses puis le retour vers le meuble montrent aussi que la matière du sol reste difficile à séparer. Deux recalibrations autour de 48 et 85 s changent le repère. Cinq interruptions du suivi s’y ajoutent.
- **N, vers 20 à 40 s puis 62 à 69 s.** Le cadrage remonte vers le mobilier haut et le plafond. Entre 20 et 30 s, aucune des 117 analyses de suivi n’obtient de pose mesurée. Moka passe longtemps hors cadre. Le retour près du bord du meuble fournit peu de masquages. Quatre interruptions de plus de deux secondes séparent des portions de visite. Les trois résultats positifs ne mesurent pas la précision physique.
- **Consultation après M.** L’ancien lecteur compte 6 137 cellules, dont 322 consolidées, 143 vues dans des groupes sans relief, 12 comparaisons et aucune superposition. Le groupe sans repère explique un groupe supplémentaire par rapport aux 46 zones. Les 5,25 % sont une proportion de cellules consolidées. On ne connaît pas la fraction de la pièce physique parcourue.

L’examen visuel repose sur des images réparties sur chaque prise et des passages rapprochés aux bords des meubles. Les journaux n’exportent pas la base géométrique complète. Ils contiennent 683 observations de segments non nuls, dont 280 passent les seuils de nombre de vues, de parallaxe et de résidu. Après séparation aux ruptures, filtrage des longueurs et hauteurs et choix d’une observation par piste et intervalle, 115 segments sont illustrables, dont 51 mieux étayés. Cette lecture partielle ne permet ni de reconstruire les 6 137 cellules du téléphone ni d’étiqueter les occultations pixel par pixel. Les images, journaux et coordonnées ne sont pas inclus dans le dépôt.

## Lecture de la pièce et complément de scan

Depuis **Mes cartes 3D** ou le nom du lieu en Lite, choisir la zone concernée. La lecture se fait sur une copie de consultation, au moment de l’ouverture. Un doigt fait pivoter et incliner, deux doigts déplacent et agrandissent autour du point touché. Les boutons de zoom, la vue de dessus et le recentrage donnent des repères communs. Toucher un point affiche notamment sa hauteur. **Changer** reste accessible pour sélectionner une autre pièce.

- **Points** expose les mesures et la solidité de leurs appuis. Le lecteur exploite aussi les anciennes observations compatibles de deux points de vue et les arêtes mesurées des nouvelles prises. Les pistes qui se contredisent restent distinctes.
- **Relief** propose de petites surfaces entre mesures voisines. Un quatrième appui proche du plan, des limites de taille et les observations contradictoires contraignent les triangles. Le plan laisse les grands vides ouverts. Il peut rester clairsemé, surtout sur les premières visites. Une couleur de paroi ou de plateau indique une orientation géométrique.
- **À revoir** cherche les lacunes locales par cases de 36 cm en trois dimensions. Une case absente doit avoir des voisins à hauteur comparable, dont deux de part et d’autre. Une ouverture, par exemple entre deux pieds, peut donc être signalée. Le lecteur distingue les mesures fragiles et les changements. **À scanner** centre le plan sur les propositions les plus utiles. Les numéros sont décalés si plusieurs hauteurs occupent la même colonne. Toucher le numéro renvoie à sa propre case. Les six raccourcis ne limitent ni les autres cases consultables ni la collecte. Une zone entièrement inconnue en dehors des mesures reste hors de portée de ce calcul.

Pour compléter une zone pauvre, cadrer ensemble un bord et un bout de sol texturé, se décaler de côté, puis revenir à un angle déjà pris. Faire pivoter le téléphone sur place fournit des signatures, mais peu de parallaxe. Rouvrir le plan pour comparer. Conserver les vues sans profondeur dès le début. Les versions 1 à 3 des visites restent lisibles. Seules les nouvelles écritures avec segments emploient la version 4. Aucun triangle, regroupement de consultation ou masque déduit n’est réinjecté dans la géométrie, le suivi, l’apprentissage ou l’ancre fixe.

## Changements en Lite

- La stéréo conserve sa grille et essaie aussi des coins contrastés. Un point soutenu par deux images peut recevoir un troisième appui ultérieur. Quand le traitement est libre, des vues intermédiaires assez espacées alimentent la fenêtre géométrique. Les contrôles de mouvement, d’angle et d’âge demeurent. La correction épipolaire reste privée à la paire.
- Pour retrouver le lieu, les vues exploitables entrent dans la sélection avant échantillonnage. Le recalage peut partir d’une petite base de profondeurs et recueillir l’accord d’autres directions. Il faut une seconde confirmation. Le lecteur peut aussi rapprocher deux zones après deux accords distincts. La carte persistante garde ses repères d’origine.
- Les masques de surfaces et les étiquettes peuvent coexister. Des groupes de rayons cohérents bornent la profondeur de masquage locale. En approche, les projections agrandies comblent de petits vides intérieurs. Les ouvertures, le mouvement récent et les indices de sol contraignent ce remplissage. Aucun calcul différé ne rajeunit l’observation.
- En Libre, la fin de la marche peut précéder la vue qui renseignera le trajet. Le système garde jusqu’à quatre trajets en attente pendant au plus 1,7 s chacun après l’arrêt, dans la limite de 3,1 s depuis le départ. Seules des observations ultérieures peuvent les évaluer. Faute de preuve, ils expirent sans influencer l’apprentissage. La durée de la visite reste indépendante de cette attente.

## Ce que l’apprentissage a retenu

| Tâche | M, exemples de la prise | M, erreur initiale → utilisée | N, exemples de la prise | N, erreur initiale → utilisée | Cumul après N |
| --- | ---: | ---: | ---: | ---: | ---: |
| Suivi | 1 800 | 0,13231 → 0,13218 | 847 | 0,10836 → 0,10833 | 22 821 |
| Détection | 13 | 0,229 → 0,211 | 6 | 0,257 → 0,231 | 197 |
| Placement | 9 | 0,306 → 0,245 | 7 | 0,347 → 0,224 | 406 |
| Trajet | 28 | 0,302 → 0,244 | 8 | 0,338 → 0,276 | 551 |

Le compteur passe de 10 à 11 sessions. Le score de Brier est plus favorable quand il diminue. Il compare deux probabilités pour les mêmes observations avec retour ultérieur. Les incréments entre totaux englobent aussi les moments hors film. L’écart sur le suivi est minime. Les autres effectifs restent faibles. Dans ces deux prises, aucune marche réelle n’a reçu de retour exploitable. Le score de trajet évalue ici les prévisions contrôlées localement. Il ne prouve pas une amélioration des déplacements. La RC11 conserve les poids existants et le format du téléphone, sans rejouer les mêmes exemples une seconde fois.

## Comparaisons sur banc

[Protocole, commandes et jeux](DEVELOPPEMENT.md#mise-à-jour-privée-du-15-décembre-2026) · [Référence RC10](ESSAIS_RC10.md#comparaisons-reproductibles). Six séquences RGB-D, 1 614 vues au rythme complet. Chaque cellule compare RC10 puis RC11. Les perturbations déterministes portent sur chacun des trois axes. Les témoins sont des images intermédiaires, séparées des vues principales. Les mesures de la pièce du propriétaire n’entrent pas dans le banc.

| Régime | Profondeurs vérifiées | Occultations attendues retrouvées | Derrière parmi les masquages | Décisions de masque près du sol |
| --- | ---: | ---: | ---: | ---: |
| Poses de référence | 32 342 → 39 705 | 29,324 → 29,921 % | 1,846 → 1,805 % | 315 250 → 313 723 |
| Perturbation de 9 mm | 18 970 → 22 502 | 21,475 → 21,834 % | 1,828 → 1,828 % | 229 824 → 232 914 |
| Une vue sur deux, témoins, 9 mm | 9 445 → 11 137 | 18,576 → 19,164 % | 1,600 → 1,564 % | 87 215 → 88 274 |
| Une vue sur trois, sans témoin, 18 mm | 2 887 → 3 403 | 8,738 → 9,378 % | 2,046 → 2,139 % | 36 015 → 40 839 |

Les neuf profondeurs virtuelles vont de 1 à 3 m, pour des hauteurs de 0 à 66 cm. Une occultation attendue nécessite un élément à partir de 9 cm de haut, à plus de 10 cm devant le plan testé. Sur les 57 976 243 cas attendus au rythme complet, 17 347 241 réussissent avec les poses de référence en RC11. La colonne « Derrière » utilise pour dénominateur les masquages appliqués et compte le décor à plus de 10 cm derrière. La dernière colonne isole les hauteurs sous 9 cm. Elle peut recouper la précédente. Un pixel peut être testé à plusieurs profondeurs.

Les rayons vérifiés augmentent de 22,8 % avec les poses de référence. Sur ce parcours, 7 263 points de détail ont été vérifiés et 100 des 675 réexamens tardifs ont abouti. Les vues avec plateau passent de 1 141 à 1 164. Le gain de couverture reste modeste, 0,597 point. Quand les vues sont rares et très perturbées, les décisions sur le sol et les masquages à tort augmentent. Surveiller en particulier le bord du meuble quand la caméra remonte. Il reste à déterminer sur le téléphone la part liée à l’erreur de pose, aux agrandissements à l’écran et à la segmentation.

### Retours dans le même repère

Sur 781 interrogations par régime, les retours doublement confirmés passent de **376 à 382** avec les poses de référence et de **327 à 341** avec une profondeur initiale retirée une fois sur deux et une perturbation de 9 mm. Aucune erreur confirmée au seuil de 16 cm ou 0,09 radian, aucun accord confirmé sur une autre scène. Les flux pairs et impairs appartiennent aux mêmes séquences. Ils ne reproduisent ni une pièce modifiée le lendemain ni le délai de lecture du téléphone.

Le régime appauvri retrouve de la profondeur sur 293 des 932 vues initialement sans mesure. Sur 1 283 rayons ajoutés, 1 230 sont comparables à la référence. L’écart médian est de 4,1 cm et 90 dépassent 16 cm. Même avec les poses de référence, 88 des 1 012 rayons comparables le dépassent. D’où l’importance de vérifier séparément les points et le retour global, puis de conserver les vraies lacunes.

## Contrôles de livraison

- L’audit JVM `bash tools/check-core.sh --audit` et le contrôle Gradle du module commun ont abouti. Dans le test de la pièce construite, 172 faces au sol, 48 sur le plateau, 100 verticales et une lacune centrale. Après le correctif visuel, `RoomReliefTest` confirme aussi la séparation et la sélection individuelle de six repères situés dans la même colonne. La position des mesures ne change pas.
- Sur l’émulateur réservé, 18 tests Android réussis avec `RoomArchiveTest`, `PerceptionCycleTest`, `LocalSegmenterTest` et `RoomPlanTest`. La vérification visuelle de ce dernier révèle un recouvrement des numéros en vue de dessus. Après correction, le test repasse et les captures de contrôle montrent les six cibles distinctes sur une pièce fictive de 726 points. Les triangles présentés sur cet exemple ne décrivent aucune pièce privée.
- Le contrôle Android de développement et la compilation de son APK de test ont abouti. Les contrôles statiques signalent encore des avertissements, notamment sur les chaînes de texte en français composées dans le code. `RoomPlanView` déclenche le clic depuis la confirmation différée du geste simple. Le contrôle statique ne suit pas ce rappel.
- Le paquet privé de mise à jour a passé `lintRelease`, `assembleRelease` et `tools/check-package.py` contre la RC10. Même signature, code croissant, configuration attendue, trois modes, lanceur unique, débogage désactivé. L’installation successive sans suppression conserve la date de première installation et la progression témoin. Le sélecteur de cartes s’ouvre avec l’accès caméra refusé. Cet essai ne copie pas la base privée du téléphone.

Paquet signé du commit `b794fcb` · 24 513 708 octets · SHA-256 `d61e0cfba65f5909918d57a15a327b1b2b3afbbe0be54d1a8dacf98b714d0344`.

La vérification physique reste ouverte. La densité et l’exactitude des surfaces sur l’appareil, la stabilité de l’ancre, l’effet sur l’autonomie et les contours réels de Moka restent à mesurer sur les prochaines prises.
