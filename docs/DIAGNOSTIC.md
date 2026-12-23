# Vérifier l’appui du compagnon

## Campagne 1.0.0-rc.13 du 15 décembre 2026

[Délais et densité](ESSAIS_RC13.md) · [Reproduction](DEVELOPPEMENT.md#livrer-la-rc13) · [SP-01, SP-03, SP-16 et SP-17](BACKLOG.md#suite-spatiale-de-la-rc8)

1. Mettre à jour sans désinstaller. Avant toute nouvelle prise, ouvrir **Mes cartes 3D**, choisir la pièce déjà connue et ouvrir **Détails**. Vérifier les visites, les vues et les points. Les anciennes archives peuvent déjà révéler de nouveaux détails. Une vue sans géométrie exploitable reste dans le total. Vérifier les deux modes Relief et Points, le cadrage d’ensemble et les placements enregistrés.
2. En Lite, reprendre ce lieu. Dans une même prise, cadrer un meuble, se décaler sur le côté puis revenir, avec un peu de sol texturé à l’image si possible. Passer brièvement devant un autre objet. Un pivot sans déplacement, une personne ou une surface unie peuvent laisser le débit à zéro. Contrôler que la caméra et Moka restent réactifs. Quand aucune mesure récente n’est disponible, le conseil de cadrage réapparaît.
3. Rouvrir le plan depuis le nom du lieu **avant de terminer la prise** pour inclure le bilan dans la copie du journal. Vérifier les hauteurs au toucher, les coins manquants et les fausses surfaces, en particulier lors de la marche. Après fermeture et réouverture, les mêmes observations ne doivent pas se multiplier. Ne pas déduire une amélioration des occultations du seul nombre de points.
4. Si le choix de pièce est fait à l’arrêt de la vidéo, contrôler le rattachement complet à la réouverture. Sur un lieu de test distinct, vérifier que les compléments disparaissent avec le lieu oublié. Garder les captures et les journaux privés.

Avec `python -B tools/check-space.py "$JOURNAL"`, comparer les mêmes intervalles avec `--video`, `--start` et `--end` si nécessaire. Les taux décrivent les évènements enregistrés dans l’intervalle. Une reprise ou une affectation après la fin de la prise peut ne figurer que dans la suite locale.

| Mesure | Source et interprétation |
| --- | --- |
| Délai du calcul principal | `lite.spatial` dédoublonné par exposition, `exposureToStartNs` et `depthNs`. |
| Lots utiles | `lite.room3d` avec `rays > 0`. L’écart entre `tNs` et `captureNs` mesure le délai de signalement. L’intervalle entre expositions utiles indique les périodes creuses. |
| Seconde passe | `lite.roomLater` donne les expositions, la présence d’un quatrième angle, la charge, le nombre de régions testées, les observations, le temps processeur et le délai. `stored` signifie accepté pour une ligne ou un brouillon. Une exposition vide récupérée nécessite aussi un premier lot vide de même date. Les compteurs de refus de charge sont relevés à la reprise du calcul. |
| Scène affichée | `lite.roomDisplay` sépare `uniqueCells`, `stableCells`, `fineSamples`, `trackPoints`, `laterPoints` et `badDetail`. Les détails sont déjà inclus dans le total. `lite.detailError` signale un incident de calcul ou de stockage. |
| Qualité | Comparer aussi les trous en mouvement, le scintillement, les surfaces sur le sol, les erreurs de hauteur et les occultations. Un compteur plus grand ne dispense pas de ces vérifications. |

Recette physique ouverte.

## Campagne 1.0.0-rc.12 du 15 décembre 2026

[Plan unique et prise supplémentaire](ESSAIS_RC12.md) · [Critères SP-01, SP-03, SP-16 et SP-17](BACKLOG.md#suite-spatiale-de-la-rc8) · [Mise à jour](DEVELOPPEMENT.md#livrer-la-rc12)

1. Installer la mise à jour sur la version existante. Garder les données. Avant de relancer la caméra, ouvrir **Mes cartes 3D** et choisir une pièce déjà connue. Un seul nom, un seul plan. Dans **Détails**, relever les visites, les points situés, les vues sans relief et les mesures encore à situer. Il est normal qu’une signature ancienne n’ait aucune profondeur.
2. Dans **Relief**, comparer une paroi, le bord d’un meuble bas et un passage au décor. Tourner, zoomer et toucher les mesures. Une hauteur vient du groupe de points. Un nom suivi de « ? » est une hypothèse. Comparer **Dessus**, **Points** et **À revoir**. Un vide entre deux mesures peut correspondre à un vrai passage.
3. En Lite, repartir du même meuble, cadrer aussi le sol, traverser une partie moins texturée et rejoindre la vue de départ. Faire un autre trajet dans la même pièce depuis un angle différent. Toucher le nom du lieu pendant la capture pour montrer le résultat et ses détails. Vérifier qu’aucun mur ne se dédouble. La consultation ne doit pas déplacer Moka.
4. Si **Situer** apparaît, vérifier l’aperçu orange. **Annuler** doit laisser le dessin intact. Si le meuble est identifiable, régler la position, valider, fermer et rouvrir. **Détails → Annuler le dernier placement** doit restaurer le plan précédent. L’absence de placement manuel ne bloque jamais la visite suivante.

Le journal distingue les données de suivi (`lite.room3d`), la lecture (`lite.roomDisplay`) et le dessin (`lite.roomPlan`). Dans le premier, `rooms` désigne la pièce choisie et `localFrames` les repères de calcul historiques. Dans le deuxième, vérifier que `shots = situatedShots + noMapShots + waitingShots`. Ce décompte concerne les vues de chaque relevé, y compris les vues sans rayon rattachées à un relevé situé. Distinguer `commonOrigin`, dont `legacyHeight`, les raccords mesurés `visualLinks`, les propositions multi-vues `pooledLinks`, les rapprochements par projection (`rayPairs` et `rayLinks`), les placements `manualLinks`, les incompatibilités `inconsistent` et les erreurs `unreadable`. Les compteurs de liens peuvent se recouper. Le dernier événement décrit points, arêtes, faces, légendes, lacunes et coût du dessin. Aucun pourcentage de la superficie physique ne s’en déduit.

En l’absence d’ouverture du plan à l’écran, ne pas déduire du journal l’état de l’assemblage stocké sur le téléphone. Les contrôles précédents de masquage, de glissement et de navigation restent valables.

## Campagne 1.0.0-rc.11 du 15 décembre 2026

[Retour sur les deux prises](ESSAIS_RC11.md) · [Carte et couverture](BACKLOG.md#suite-spatiale-de-la-rc8) · [Compilation](DEVELOPPEMENT.md#mise-à-jour-privée-du-15-décembre-2026)

1. Mettre à jour la RC10 sans effacer l’application. Depuis l’accueil, ouvrir **Mes cartes 3D**, choisir la même pièce et consulter une zone. Pivoter, incliner, pincer, déplacer à deux doigts et passer en vue de dessus. Comparer **Points** et **Relief**. Vérifier si une zone à revoir correspond à une vraie surface ou à un espace libre. Les vieilles cartes ne possèdent pas de segments archivés.
2. En Lite, choisir cette pièce, garder le sol et le bord d’un meuble visibles. Se décaler, se baisser puis revenir. En Fixe, observer le bord et les ouvertures entre les pieds. En Libre, laisser Moka marcher puis garder le passage dans le champ un instant. Pendant la prise, toucher le nom du lieu pour montrer le plan et ses détails. Fermer puis rouvrir le plan après une autre vue pour constater la différence. **Changer** reste disponible pour la sélection.
3. Noter les passages où Moka traverse le meuble, disparaît sur le sol ou flotte. Une vidéo avec et sans tracés suffit. Ne changer la hauteur de référence que pour une vraie recalibration.

### Mesures à rapprocher

- `lite.roomDisplay` compte les vues admissibles avant échantillonnage, les paires comparées, les superpositions, les points retrouvés et les arêtes. Les zones vides sont comptées dans les vues brutes. `lite.roomPlan` décrit les points, faces, arêtes, cases absentes, cases peu étayées et cibles de la zone ouverte. Le contenu de la carte et les noms restent sur l’appareil.
- `lite.roomBridge` distingue les vues intermédiaires examinées et retenues. `lite.room3d` indique les rayons, les triangulations, les observations d’arêtes, le dernier relief exploitable, les retours et les prédictions. Ne pas additionner les rayons du pont et de l’archive. La dernière vue d’un journal peut être écrite après l’arrêt de la vidéo.
- `lite.spatial` conserve le coût et la densité. Rapprocher `detailTrials/detailPoints` et `laterTrials/laterPoints` des mesures vérifiées. `bandPixels` décrit les pixels proposés par les groupes de rayons et `floorVeto` les retraits sur le sol, toutes sources confondues. Ces compteurs intermédiaires ne s’additionnent pas avec le nombre de pixels visibles.
- `lite.occlusion` conserve les horodatages des couches, la présence de la dernière surface statique et les pixels comblés en approche. Examiner avec `pet.draw.coverEstimate` et les images. Une estimation nulle hors champ ne mesure pas un échec.
- `lite.frame` expose `tripStarts`, `tripPending`, `tripDelayed` et `tripExpired`. Les contrôles différés réussis ou négatifs sont déjà compris dans `ROUTE.walks`. `completed` ne compte que les positifs. Une marche sans preuve sort sans étiquette. Comparer les erreurs de Brier par tâche et par prise avec les effectifs correspondants.

Le plan est une lecture de la mémoire au moment de l’ouverture. Il ne rafraîchit aucun poids. Les six repères de reprise sont des raccourcis parmi les cases sélectionnables. Ils ne plafonnent ni la durée du scan ni les mesures conservées.

## Campagne 1.0.0-rc.10 du 14 décembre 2026

[Résultats et limites](ESSAIS_RC10.md) · [Travaux spatiaux](BACKLOG.md#suite-spatiale-de-la-rc8) · Préfixe `ARPet-v1.0.0-rc.10-c28-`.

1. Installer la mise à jour en conservant les données. Ouvrir **Mes cartes 3D** avant la caméra. Comparer les vues archivées, les repères consolidés, les zones superposées et les vues sans relief. Sélectionner la même fiche dans Lite. Une reconnaissance de lieu peut précéder de loin un recalage métrique.
2. En **Fixe**, vérifier la hauteur une fois au départ. Faire défiler les réglages puis fermer sans appliquer. Le suivi doit continuer. **Recaler** valide explicitement la hauteur indiquée. Placer Moka au-delà du bord d’un meuble, se décaler, s’arrêter quatre à cinq secondes, pivoter légèrement, se baisser et remonter. Refaire le trajet avec Moka devant. Contrôler aussi les trous sous la table, l’ombre et le carrelage. Un tapis ne doit pas cacher le compagnon.
3. En **Libre**, montrer deux faces d’un même meuble et revenir au premier point. Comparer **recalé, sans appui proche** et **carte · N repères proches**. Filmer un passage, arrêter puis en filmer un deuxième dans la même visite. Déplacer un accessoire. Revoir son ancien emplacement sous plusieurs angles. Vérifier la réouverture de la carte et de **Voir l’apprentissage de Moka**.
4. Si le réseau est coupé, le suivi, l’apprentissage et les mesures de lieu doivent continuer localement. Aucune réinitialisation de la carte ou des poids n’est requise pour un essai.

### Lecture des traces

- `lite.room3d` ajoute `multiRays`, `pendingDepth`, `zoneReason`, `oldCells` et `returningCells`. Les deux derniers comptent les repères prédictifs de visites antérieures et du passage précédent de la même visite. `cells` reste local à la zone active. `lite.roomDisplay` donne les volumes de la carte ouverte, le nombre de superpositions, de vues sans carte et le coût de la comparaison. Les compteurs de la vue résultante ne représentent pas une fraction de pièce connue.
- `lite.spatial` ajoute `epipolarPairs`, `epipolarFits`, `pauseTested` et `pauseSourceAgeNs`. Un pixel revérifié peut déjà être couvert par une mesure plus récente. Contrôler ensuite les projections `lite.occlusion` et les sondes `pet.draw`.
- `lite.learningClip` enregistre les quatre états au début et à la fin de la prise Lite. `outcomes` et `adjusted` concernent la prise. `walks` et `completed` isolent les segments revérifiés et ceux qui ont obtenu une réponse positive. La différence avec le total de ROUTE donne le nombre de passages évalués par sondage. Comparer `baseBrier` et `usedBrier` uniquement si `valid` est vrai et `outcomes` positif. Un résultat absent reste inconnu. `lite.learning` donne également les cumuls de la session, distincts des Brier récents du modèle brut.
- `python -B tools/check-space.py JOURNAL` retient la dernière prise achevée. Les options `--video`, `--start` et `--end` isolent une prise et un intervalle. Les Brier de la prise complète ne sont pas attribués à un extrait. Les préfixes partagés peuvent se recouvrir. Ne pas additionner leurs compteurs cumulés.

## Campagne 1.0.0-rc.9 du 14 décembre 2026

[Mesures, décisions et limites](ESSAIS_RC9.md) · [Travaux spatiaux](BACKLOG.md#suite-spatiale-de-la-rc8) · Préfixe `ARPet-v1.0.0-rc.9-c27-`.

### Sur le téléphone

1. Installer par-dessus la RC8 et conserver les données. Dans **Mes cartes 3D**, une ancienne fiche peut contenir des vues et n’avoir encore aucune zone en relief. Les mesures 3D commencent dans cette version. Ouvrir Lite et sélectionner la même fiche. Les propositions de lieu n’engagent pas de fusion.
2. En **Fixe**, placer Moka au-delà d’un meuble bas. Balayer latéralement en montrant le dessus et un peu de sol. Passer par un angle où le plateau devrait couper son corps et son ombre, s’arrêter, puis le révéler. Vérifier ce qui reste visible entre deux pieds et refaire le passage avec Moka devant. Fléchir puis remonter en gardant un bord de meuble visible. Contrôler le pied, la taille et la hauteur estimée.
3. En **Libre**, vérifier le passage sous un meuble haut avec du sol visible, l’évitement d’un pied, l’arrêt en cas de passage douteux et le retour dans le rayon. Revenir sous un autre angle, retirer un accessoire puis déplacer un objet. Revoir franchement l’ancien emplacement vide. Un objet simplement hors champ ne compte pas comme un retrait.
4. Quitter et rouvrir Lite. Vérifier **Mes cartes 3D** et **Réglages → Voir l’apprentissage de Moka**. Le choix, la reconnaissance visuelle et le recalage métrique peuvent avoir trois états différents. Les compteurs généraux suivent les sessions, même sans lieu attribué. Un modèle en observation attend des résultats assez variés et fiables. Les réglages permettent de le mettre en pause avec les autres modèles ou d’effacer les quatre ensembles de poids sans toucher aux fiches.

### Lire les nouveaux indicateurs

- `lite.room3d` se lit une fois par exposition retenue, y compris lors de l’attribution d’un brouillon. Relier `epoch` et `captureNs` à la vue. `shots` dénombre les expositions conservées avec une pose, `rays` et `located` les observations et repères localisés. `reliable`, `uncertaintyM`, `zones`, `shortlist`, `matchPass`, `lookupNs`, `joined`, `driftRisk`, `inliers`, `rmsM`, `aligned` et `loopM` expliquent le rattachement. `predictions` ne mesure aucune visibilité. `lite.visit.metricDraft` et `metricViews` distinguent l’attente et l’attribution. `lite.roomError` signale une carte inaccessible.
- Dans `lite.analysis`, `heightAgreementM`, `heightInnovationMps` et `heightEvidence` qualifient le désaccord vertical. `mapCorrectionM` indique la correction réellement appliquée à la caméra. Conserver en parallèle l’écart d’appui au sol sur un point réel et les changements de taille en approche.
- `lite.spatial` distingue encore mesure, aperçu et retour de segmentation. `extraEyes`, `extraSamples`, `refinedPairs`, `pairGroundMatches`, `maxPairCorrectionM` et `maxPairAngleRad` décrivent le recalage stéréo local. Les champs `shelfTiles` sont des masques de 8 × 8 cases. `objectData` garde son pas de 12, la source 7 représente un plateau. `topData` donne par groupes de six l’instance, la hauteur, les profondeurs proche et lointaine, les votes et le drapeau de comparaison photométrique. `planeComparedPx` et `topPixels` comptent des écritures avant rendu. Un même pixel peut être révisé. La somme n’est pas une aire.
- Lire `legs`, `lowTops`, `highTops`, `clearanceUnknown` et `navigationBodies` en complément des anciennes colonnes de carte. Un plan haut ne bloque pas forcément le corps. Dans `lite.occlusion`, suivre `sourceNs`, `secondSourceNs`, `result`, `appearanceDropped`, `outside` et `pixels`. Croiser avec `pet.draw.maskActive` et `coverEstimate`. Un masque peut se projeter à côté de Moka.
- `lite.learning` suit TRACK, DETECT, PLACE et ROUTE. Lire `examples`, `positive`, `baseBrier`, `rateBrier`, `onlineBrier`, `influence` et `adjusted`. Plus le score de Brier est bas, meilleure est la probabilité prédite. `adjusted` compte les prédictions évaluées avec un écart au calcul initial. Ce compteur ne dit pas combien de décisions ont changé. `lite.learningSaved` confirme l’écriture, `lite.learningError` une difficulté de stockage.
- Sur une prise terminée, utiliser `python -B tools/check-space.py "$JOURNAL" --start 310 --end 314` pour retrouver le désaccord de référence de la prise C. Adapter les bornes en secondes pour un autre extrait ou les retirer pour le clip complet. Le programme sélectionne la dernière prise achevée par défaut. Ne pas publier les médias, les journaux ni les fichiers de calcul intermédiaires.

## Campagne 1.0.0-rc.8 du 13 décembre 2026

[Résultats et limites](ESSAIS_RC8.md) · Fichiers `ARPet-v1.0.0-rc.8-c26-`.

**Retour du 14 décembre.** Voir le [bilan prise par prise](RETOUR_RC8.md) et le [calcul indépendant sur la table](RETOUR_RC8.md#reproduire-le-désaccord-de-la-table). Associer les préfixes à la bonne prise avant comparaison. Ne pas additionner une mesure de relief et la publication ultérieure de sa silhouette comme deux mesures indépendantes.

1. Ouvrir Lite. Confirmer la pièce ou la sélectionner dans la liste. Filmer, arrêter et continuer à explorer. Revenir après un tour de pièce. Vérifier que le compteur de vues distinctes progresse sur les nouveaux détails et que la même fiche revient à la prochaine ouverture.
2. Sans choisir de pièce, démarrer puis arrêter une prise. Attribuer les repères à une fiche existante avant le partage. Vérifier que son compteur inclut les vues prises avant la vidéo. Un refus doit laisser les lieux enregistrés intacts.
3. En Fixe, avec **Objets, relief et occultations** et **Tracés → Tout**, décaler la caméra pour passer derrière un meuble puis revenir. Comparer les contours violets, les masques et les parties de Moka réellement cachées.

`lite.visit` indique l’action, la présence d’un choix et d’une suggestion, les échantillons, les vues exploitables, les vues distinctes et le nombre de lieux. `lite.placeRestore` indique l’ajout de vues ou l’absence de source. En cas d’échec de stockage, rechercher `lite.placeError`. Ni les noms ni les empreintes des lieux ne figurent dans ces événements.

`pet.draw.coverEstimate` estime la fraction couverte à partir de points sur l’avant du corps. Une valeur nulle au sens JSON indique une estimation indisponible. Zéro indique qu’aucun des points testés n’a été compté comme masqué. C’est aussi le résultat en l’absence de masque actif. Comparer avec `lite.spatial.objectData` et la vidéo, car la mesure ne compte pas les pixels du rendu final.

## Campagne 1.0.0-rc.7 du 13 décembre 2026

[Résultats et limites](ESSAIS_RC7.md) · [Relectures hors ligne](DEVELOPPEMENT.md#rejouer-la-marche-et-la-hauteur) · [Quatre prises courtes](#quatre-prises-courtes-pour-le-redmi)

Les nouveaux fichiers commencent par `ARPet-v1.0.0-rc.7-c25-`. Les champs et les commandes de la RC6 restent disponibles. Ajouter à la prise en Libre quelques pas devant soi, un quart de tour et un arrêt, si le passage est dégagé. Calibrer la hauteur de l’objectif au début et garder ce réglage quand on se baisse et se relève.

| Événement | Interprétation |
| --- | --- |
| `lite.analysis` | `bandCoarse` et `bandSelected` donnent le nombre de points dans la grille normale et dans la bande de sol au dernier essai. Les deux valent −1 quand cette sélection n’a pas été tentée. `bandLimited` signale une recherche écourtée par la limite de temps. `bandFit` indique une solution appuyée sur cette bande, y compris si la référence a déjà été mémorisée. Lire aussi `accepted` pour savoir si la pose est utilisée. `bandReturn` signale une vérification d’une vue de la bande, `revisited` un retour effectivement retenu. |
| `lite.supportPlane` | Le mouvement est compatible avec une surface haute déjà présente dans la carte de la référence. `heightM` mesure sa hauteur au-dessus du sol, `inside` les correspondances dans son contour et `verified` les correspondances proches de points 3D confirmés. `protected` distingue la référence protégée, `rapidConflict` un conflit avec le suivi rapide. Vérifier `accepted` pour savoir si la correction est retenue. |
| `lite.metricPlane` | Une proposition près de l’horizon peut être distincte du suivi rapide ordinaire. `confirmed`, `probeFromNs`, `probeMotion` et `probeRatio` décrivent cette proposition. `depthM` donne la distance verticale de l’objectif au plan à l’exposition finale. `votes`, `correlation`, `dispersionM` et `ageNs` qualifient la mesure inertielle. `decision` décrit le choix. `SCALED` reste soumis au contrôle `guard`. `applied` indique la correction retenue à ce stade. Vérifier la suite avec `lite.foregroundMotion`, source `metric`, puis `lite.pose`. |
| `lite.rangePlane` | La mesure inertielle couvre l’intervalle exact d’une solution locale. `heightM` estime la hauteur du plan au-dessus du sol. `factor` applique le rapport d’échelle et `difference` l’écart entre les mouvements 3D. Contrôler `accepted`. Ces observations ne créent pas de preuve de sol. |
| `lite.direct` | `usable` décrit la solution optique brute. `verticalRateMps` exprime la vitesse proposée sur la paire. `verticalInnovationMps` mesure l’écart à la vitesse finale de la paire précédente, après prise en compte de l’accélération. Les valeurs sont absentes si non mesurées. |
| `lite.direct.verticalGuard` | `NONE` ne signale aucun rejet vertical et ne garantit pas une mesure. `IMPULSE` indique un saut de vitesse sans appui inertiel, `CONFLICT` des désaccords répétés, `CONTINUATION` une vitesse inertielle issue d’un rejet. Un rejet retire la paire de la chaîne rapide. Vérifier séparément les publications `lite.rapid` et la hauteur rendue dans `lite.pose`. |
| `lite.world` | `walking` signale des pas cohérents et une direction de vue compatible. `passing` indique le côté engagé du dépassement. `landing` indique une cible de fin de bond fixée dans la scène. Un indicateur vrai ne garantit pas de déplacement. Vérifier le mouvement réel avec `speedMps` et `lite.frame.moving`. |
| `lite.world` | `walkerDistanceM` est la distance au centre de marche estimé en Libre. `distanceM` utilise l’objectif. `seenViews` et `seenScore` décrivent les cadrages récents et la préférence de destination au point occupé. Cette préférence ne valide aucun appui. |
| `lite.spawn` et `lite.replace` | Premier placement automatique en Libre et demande explicite. `centreHit` décrit le rayon central, `candidate` la proposition, `captureNs` son exposition, `distanceM` le rayon de la proposition, `safeTopPx` et `safeBottomPx` les limites des commandes, `placed` le résultat et `preserved` la conservation d’une position existante après refus. Un échec ne relance pas le suivi. |
| `lite.aim` | `reason` explique le conseil, `tiltDeg` propose une inclinaison signée, positive vers le sol, `suggestedRadiusM` une autre distance éventuelle, `currentRadiusM` le réglage de départ et `manual` distingue la commande explicite. Aucune modification du réglage par le suivi. |
| `lite.frame` et `pet.draw` | Le lecteur sépare le temps en Libre sans position malgré une image disponible, le centre hors champ et le centre derrière l’objectif. Il détaille le déplacement du point projeté dans le cadre et le déplacement théorique incluant le hors-cadre. Un replacement explicite réussi interrompt la comparaison entre positions. Les écarts Fixe exigent une ancre. |
| `lite.spatial` | Sur les mesures de relief, `baseTrials` compte les bords bas comparés aux autres vues, `baseColumns` les colonnes ayant apporté des pixels, `basePixels` les pixels proposés et `baseChecks` les vérifications latérales. `baseNs` mesure le temps du passage et `baseLimited` son interruption ou son plafonnement. `baseSpans` donne jusqu’à 64 segments de diagnostic en coordonnées locales XYZ aux deux extrémités. Carte et Tout les dessinent en bleu pendant 650 ms au maximum. Ce sont des candidats au masquage, jamais des collisions ni des ancres. |
| `lite.spatial` | `depthNs` donne le temps de recherche et de vérification du relief et `surfacesNs` celui de la carte et de la composition. Les lignes avec `measured=true` représentent les mesures de géométrie. `maskPending` indique qu’une reconnaissance reste en cours. |
| `lite.spatial` | Pour une mesure, `exposureToStartNs` mesure l’attente entre la capture et le début du traitement. La RC7 plafonne la régulation à 920 ms après la capture. `nextMeasurementNs` donne l’échéance sur la même horloge que `captureNs`, leur différence donne `intervalNs`. Un calcul encore en cours, une image trop ancienne ou l’absence de pose peuvent retarder la prochaine mesure. Les anciennes versions mesuraient l’intervalle depuis le début du traitement. |
| `lite.spatial` | `prepareNs`, `modelRunNs` et `decodeNs` isolent les étapes de la segmentation. Lire ces durées lorsque `inferenceNs` est positif. Le chargement initial peut s’y ajouter. Les calculs peuvent se chevaucher, la somme des durées ne donne pas l’âge du résultat. Utiliser `latencyNs`. |
| `lite.spatial` | `asyncMask` décrit une reconnaissance publiée séparément. Associer les lignes sur `captureNs` sans recompter la carte. `labelledKey` indique l’enrichissement de la vue de référence d’origine. `mobileCleared` et `tentativeRemoved` comptent respectivement les pixels retirés de la profondeur mémorisée et les cellules provisoires retirées de la carte à cette occasion. |
| `lite.occlusion` | `partialCandidates` compte les silhouettes examinées par zones, `partialBlocks` les zones de 8 × 8 confirmées et `partialPixels` les échantillons de ces zones ayant passé la comparaison. Plusieurs échantillons peuvent viser un même pixel. `pixels` compte les pixels du masque projeté avant le test de profondeur du rendu. |

Une durée à moins de 90 cm peut correspondre à un câlin ou à une pause devant le téléphone. `proximityHidden` indique le chevauchement plus strict. Une prise qui commence avec le compagnon sous les pieds doit être signalée à part.

## Campagne 1.0.0-rc.6 du 13 décembre 2026

[Vingt priorités](BACKLOG.md#vingt-priorités-du-13-décembre) · [Protocole, preuves et limites](ESSAIS_RC6.md) · [Recalage privé](RECALAGE_DISTANT.md)

Rechercher le préfixe `ARPet-v1.0.0-rc.6-c24-`. Les commandes de capture et d’export de la RC5 restent valables. L’analyse se fait avec `python -B tools/read-session.py chemin/prise.jsonl.gz`. Pour corréler deux événements, utiliser le temps d’exposition `captureNs` quand il est disponible. Un résultat livré tardivement peut décrire une photo plus ancienne que celle affichée.

| Événement | Ce qu’il faut comparer |
| --- | --- |
| `lite.read`, `lite.supported` | Origine de la luminance, présence de couleur, seconde lecture du même instant, bruit inertiel et repos. Contrôler aussi les événements `lite.readError`. |
| `lite.analysis` | `riskModel` et `riskNext` décrivent un risque de rejet à la prochaine mesure. La pose estimée, son acceptation et le retour à une référence ont leurs propres valeurs. |
| `lite.spatial` | `measured` distingue la pose visuelle de l’aperçu. `supportedView` indique une continuité de la vue au repos. Vérifier la base spatiale, points calculés puis contrôlés, stockés ou retirés, sol, obstacles, plateaux, objets et masques. `mesh` compte les pixels de relief géométrique avant l’ajout des objets. `revalidated` indique combien de pixels d’origine ont été retrouvés dans la vue en cours. `stereoStride` vaut 1, 2, 4 ou 8 pour une grille complète ou réduite à la moitié, au quart ou au huitième des groupes de points. Zéro indique une vue sans recherche stéréo. `sourceAgeNs` donne l’âge maximal des profondeurs originales réutilisées. Mesurer le retard, le temps processeur, l’intervalle entre calculs et les demandes écartées. |
| `lite.spatial`, façades | `verticals` compte les contours verticaux estimés sur les vues où la recherche est possible. `verticalData` regroupe quatre valeurs par verticale reconstruite, en mètres, dans l’ordre X, Z, hauteur basse, hauteur haute. `panels` et `panelPixels` comptent les intervalles utilisés et les pixels de profondeur ajoutés avant projection. Ils ne mesurent pas la fraction visible du personnage. |
| `lite.recheck` | À l’arrêt, le contrôle du relief dispose de son propre fil de calcul. Comparer les temps `elapsedNs`, `cpuNs`, `latencyNs`, le nombre de pixels retrouvés `revalidated` et l’âge du plus ancien appui `sourceAgeNs`. Un résultat nul provoque l’abandon. Cette opération ne crée aucun point ni date de mesure supplémentaire. |
| `lite.occlusion` | `sourceNs` et éventuellement `secondSourceNs` situent les couches par rapport à la caméra. `pixels` compte des pixels candidats du petit masque de profondeur. Le test de profondeur sur chaque fragment du pelage détermine la partie réellement occultée. `moving` et `rejected` permettent de repérer une silhouette décalée ou périmée. |
| `lite.spatial`, `lite.placeError` | `placeCount`, `views`, `agreement`, `second`, `repeat`, `known`, `learning` et `placeTimeout` aident à suivre l’apprentissage et à distinguer deux lieux proches. Les noms et les descripteurs de lieu restent hors du journal. |
| `lite.world` | En Libre, comparer `roamM`, `focus`, `observer`, `encounterPause`, `speedMps`, `discoveries`, `diversions`, `refuge` et `refugeVisits`. En Fixe, comparer les variations d’ancre, de cap et de caméra avec la taille projetée. |
| `pet.draw` | Position et cap, hauteur, rayons et base, pause, respiration, cible du regard, poids de l’observateur, paupières, lumière, exposition, contraste et coûts de soumission. Le temps de soumission ne mesure pas à lui seul la durée GPU. |

Dans **Tout**, les constructions `surface.point`, `surface.upright`, `surface.block` et `surface.occlusion` complètent la carte. Elles sont échantillonnées pour limiter le coût. Les erreurs `lite.segmentError` et `lite.spatialError` signalent une dégradation locale. Une image sans objet reconnu, un manque de parallaxe, un échec du modèle et une perte du suivi caméra sont quatre cas distincts.

Le journal peut révéler des catégories, des trajectoires et une géométrie intérieure. Garder les prises, archives, résultats nominatifs et signatures privées hors du dépôt. Le VPS de pose ne reçoit ni les images ni la mémoire des lieux.

### Quatre prises courtes pour le Redmi

1. **Point fixe.** Régler la hauteur de l’objectif debout. Placer Moka sur un croisement de joints, laisser le téléphone immobile puis avancer, fléchir, se relever, reculer et contourner le point. Garder la hauteur initiale. Un repère fixe visible dans la vidéo permet de comparer l’appui réel et le diamètre à l’aller et au retour.
2. **Profondeur.** Montrer une chaise ou une table avec son sol. Faire un déplacement latéral doux puis s’arrêter. Chercher le bord qui passe devant Moka, l’espace libre entre deux pieds et les zones à travers lesquelles il reste visible. Comparer un passage devant et derrière si une personne consentante est disponible. Les tracés **Tout** permettent de séparer silhouette, verticale et profondeur.
3. **Autonomie.** Mémoriser le lieu, fermer la scène et la rouvrir dans la pièce. Passer en Libre, observer un départ spontané puis réduire **Rayon**. Comparer le comportement près d’une table accessible et d’un meuble bas. Changer de pièce pour contrôler les confusions éventuelles. Le lieu peut être supprimé dans **Gérer mes lieux**.
4. **Charge et liaison.** Refaire la première prise en ne changeant qu’un réglage par comparaison. **Objets, relief et occultations** permet d’isoler le coût de la perception. **Aide du VPS** permet d’isoler le recalage. Conserver un essai sans vidéo pour distinguer la charge de l’enregistrement. Chaque vidéo exportée comporte le préfixe du journal jusqu’à sa finalisation.

Le lecteur indique les secondes de simulation par intention en Libre à partir de `focus` et `dt`. Une durée de moteur est plafonnée à 100 ms par image. Une intention envers l’utilisateur et une orientation mesurée du corps sont distinctes.

Pour chaque nouvelle segmentation datée, `latencyNs - elapsedNs` donne l’âge de la vue avant traitement. `inferenceNs` inclut la préparation de l’entrée, la première ouverture éventuelle du modèle et la lecture du résultat. `elapsedNs - inferenceNs` décrit le reste du calcul. Les reprises du même masque ne gonflent pas le nombre de segmentations. Le lecteur compte aussi les analyses avec au moins une personne, indépendamment du nombre de personnes dans l’image.

Les comparaisons à 510 et 850 ms portent ici sur l’âge en fin de calcul. Le [rendu](../app/src/lite/java/fr/arpet/app/lite/DepthMatte.java) compare l’exposition cible à l’exposition source. Les rejets observés, le nombre de pixels candidats et l’alignement dans la vidéo apportent des informations complémentaires. Sur une ancienne session sans ces champs, ces taux restent absents.

<a id="campagne-100-rc3-du-12-décembre-2026"></a>

<a id="campagne-100-rc4-du-12-décembre-2026"></a>

## Campagne 1.0.0-rc.5 du 12 décembre 2026

[Résultats RC5](ESSAIS_RC5.md) · [Résultats RC4](ESSAIS_RC4.md) · [Résultats RC3](ESSAIS_RC3.md) · [Essais antérieurs](ESSAIS_V1.md) · [Aide du VPS](RECALAGE_DISTANT.md) · [Tickets](BACKLOG.md#première-version-android)

Le nom commun de la vidéo et de son journal commence par `ARPet-v1.0.0-rc.5-c23-`. Un journal du lancement peut contenir plusieurs vidéos. La copie associée à une prise va jusqu’à sa finalisation. L’original peut continuer à enregistrer d’autres événements. Le bouton rouge et la confirmation de capture Android sont nécessaires pour la vidéo. **Ouvrir Drive avec les 2 fichiers** transmet la sélection au client Drive. La synchronisation dépend du fournisseur. Pour conserver une copie groupée, choisir le dossier de copie ou l’archive ZIP.

**Séquence courte à comparer.** Garder un repère physique précis, par exemple une intersection de joints. Régler la hauteur une fois, activer Fixe puis toucher ce repère. Filmer quelques secondes immobile. Avancer sans toucher l’écran, descendre l’objectif, se relever, reculer et faire un demi-tour autour du point. Revenir au point de départ. Dans une seconde séquence, refaire le trajet avec la même hauteur et changer uniquement l’interrupteur **Aide du VPS**. Pour mesurer la différence, noter la dérive au sol et le diamètre apparent aux mêmes positions. Un passage en Libre sert à observer séparément le comportement du compagnon.

**Comparaison A4 facultative.** En Fixe, poser la feuille blanche à plat et garder ses quatre bords visibles. Dans Réglages, activer **Poser sur une feuille A4** et centrer la feuille. Une fois le placement confirmé, refaire le geste puis laisser le repère sortir brièvement du champ et le retrouver. Pendant ce test, ne pas modifier la hauteur ni déplacer la feuille.

Pour une première prise, laisser le compagnon et le sol lisibles. **Tracés → Tout** réunit le cadran, les lignes, les coins et les constructions. **Mesures** ajoute la légende et les valeurs défilantes. La croix et les lignes ne constituent pas une mesure indépendante de l’appui. Pour filmer, le bouton à quatre coins en haut à gauche masque les commandes et garde les tracés déjà actifs. La carte passe de gauche à droite au toucher. **Retour** rétablit les panneaux. Le lecteur hors ligne fonctionne aussi sans superposition.

~~~sh
python -B tools/read-session.py JOURNAL.jsonl.gz
python -B tools/read-session.py JOURNAL.jsonl.gz --video 1
python -B tools/check-ground.py JOURNAL.jsonl.gz --video 1 --window 0 30
python -B tools/check-motion.py JOURNAL.jsonl.gz --video 1 --window 0 30
~~~

Le [contrôle du mouvement](../tools/check-motion.py) compare le taux de réussite aux déplacements théoriques du centre pendant l’exposition. Sur les anciennes versions, il reconstitue la rotation si les horloges concordent. Les mesures prises en direct et celles calculées après coup sont comptées séparément. La rotation et la visibilité du sol aident à interpréter une perte. Un refus ne prouve pas qu’il y avait du flou.

Le [contrôle de l’appui](../tools/check-ground.py) retrouve la première pose affichée pour chaque extrémité d’une paire d’images. Il projette les points associés sur le sol puis vers la seconde vue et donne leur déplacement résiduel, rapporté à une hauteur d’écran de 2 176 pixels. Répéter `--window DÉBUT FIN` pour isoler des gestes en secondes depuis la vidéo. Comparer pour les mêmes points la pose locale, celle qui inclut la correction du VPS et le résultat affiché après le repère A4. Le lecteur sépare les deux contributions. Un gain mesuré peut être négatif. Les points retenus peuvent provenir d’un motif répété, d’un passant ou d’un objet en hauteur. Cette vérification de cohérence ne donne aucune distance physique indépendante.

| Événement | Interprétation |
| --- | --- |
| `lite.paperMode`, `lite.paper` | Activation ou sortie, temps de calcul, âge de l’observation, centre, rayon, hauteur, angle, proportions, contrastes, contour, confirmations et motifs de rejet. |
| `lite.paperPose`, `lite.frame` | Échelle, dernière observation, appui en mémoire, correction horizontale et verticale, poids du suivi naturel, projections inertielles, reprise amortie, visée et fraîcheur du repère. |
| `geometry` | Les segments de `parallax.flow` montrent le mouvement local restant après retrait de la rotation. Les tirets de `parallax.candidate` et `parallax.used` marquent les cellules lentes candidates et retenues sur l’image de départ. Le point d’appui reste indépendant de ces traits. Le champ `hidden` indique les couches non affichées. |
| `lite.direction` | Coût et nombre de zones, dispersion, résidu, axe et poids de la direction mesurée. `turnSamples`, `turnSpanNs`, `turnRank`, `turnResidualMps` et `turnGain` décrivent l’estimation de vitesse en virage. `closeAligned` indique un accord de direction sur une surface trop proche pour en déduire une distance. |
| `lite.foregroundMotion` | Écart des vitesses, seuil de cohérence, espacement des observations, correction du biais, sens du déplacement, plan surélevé probable et interruption du relais. Le poids du second mouvement et le résidu de vitesse indiquent si les cellules lentes ont servi. |
| `lite.luma`, `lite.read` | Délais de lecture Y, horodatage associé, éclairage, chemin caméra ou OpenGL. Le journal conserve les statistiques de luminance sans enregistrer les pixels. |
| `lite.cameraPolicy`, `lite.capture` | Paramètres intrinsèques si disponibles, temps d’exposition et de balayage, part des lignes dans l’aperçu. |
| `lite.image`, `lite.luma` | Décision de correction par image, coefficients de rotation et durée visible. `scanPaused` identifie une surcharge. `sampleNs` isole la lecture du petit plan Y. `smearPx2176` évalue le mouvement du centre pendant l’exposition, en pixels pour une hauteur de 2 176 px. |
| `lite.clearView`, `lite.mapSide` | Activation ou sortie de la vue dégagée, état des panneaux et changement de côté de la carte. |
| `lite.direct`, `lite.rapid` | Paires retenues, coût, rejets, saut de tâche, durée et qualité de chaîne. `early` signale le calcul lancé depuis le canal caméra. `profileNs` et `profileDeferred` mesurent le temps ou le report de la recherche. `layerCells` code en hexadécimal les 64 cellules. `layerFactor` est le rapport des vitesses. `parallaxExtension` signale un prolongement au-delà de 3,48 s. |
| `lite.rapidGap` | Mouvement estimé pendant une brève perte de vue. Temps depuis la dernière paire, historique optique, nombre de mesures, avance et variation de hauteur. Ce relais inertiel reste distinct des images mesurées. |
| `lite.edges`, `lite.analysis` | Durée du calcul de répétitions, espacement, membres et résidu. `floorUse` distingue une proposition seule (`none`), la hauteur (`height`), une pose (`pose`) et une trajectoire raccourcie (`trajectory`). Les deux derniers cas peuvent appliquer `floorShiftM` en XZ. `raisedRejected` signale le refus d’un raccord local probablement lié à une surface surélevée. |
| `lite.analysis` avec `bridgeOverlap` | Fraction des directions du sol encore dans le champ par rotation seule. `bridgeTurn` signale un arrêt du relais vertical long. `blurRisk` indique une précaution pour les références. |
| `lite.analysis` avec `rapidGapM` | Écarts horizontal et vertical entre le recalage proposé et la chaîne optique à la même exposition. `rapidReference` distingue la référence protégée, `rapidLimitM` donne le seuil et `rapidConflict` le désaccord. |
| `lite.contact` | Temps d’observation et de référence, coût de comparaison, couverture, contraste, score, marge sur le second choix, échelle, écarts et corrections de caméra. `blur` et `unstable` retardent l’apprentissage. `learned` indique une mémorisation. `keyOffsetM` et `keyRatio` décrivent le décalage et l’échelle de la première grille par rapport à la pose retenue. `pending` attend une seconde vue. `aligned` et `corrected` indiquent une confirmation. Aucun pixel de la référence n’est écrit. |
| `lite.pose`, `lite.frame`, `lite.supported` | Position locale et affichée, hauteur nominale et estimée, correction de cap, état sur support, relais rapide. Les états récents sur support et en suivi rapide sont désormais exclus des pertes de suivi. |
| `lite.remoteRequest`, `lite.remoteResult`, `lite.remoteStatus` | Taille, nombre de mesures, envoi effectif, aller-retour, temps du solveur, âge de la pose proposée, confiance et décision. `neutral` désigne une réponse cohérente sous le seuil de bruit. Une réponse admise n’implique pas un déplacement à l’écran. |
| `lite.pose` avec `remoteCompared` | `remoteRemaining` est la fraction de correction restant après comparaison inertielle. `remoteAppliedM` et `remoteAppliedHeightM` mesurent ce que l’affichage reçoit effectivement. |
| `menu.poseCheck` | Résultat et durée de la trajectoire fictive du bouton Tester. Une réussite ne mesure pas l’erreur physique de la caméra. |
| `lite.command`, `lite.cuddle`, `lite.starTouch`, `lite.star` | Commande, réaction et progression de la partie. Le nom choisi pour le compagnon reste dans les préférences locales. |

Le contenu d’une vidéo peut révéler l’environnement et des notifications. Les journaux détaillent la géométrie, le modèle d’appareil et les mouvements. Les conserver dans un dossier privé. Ne jamais déposer une prise personnelle dans le dépôt public.

## Historique de la version 0.9

**12 décembre 2026** · [Code testé 93c415c](https://github.com/goldaj/arpet/commit/93c415cf98f9ca6aec14ce249f333faa363c122a) · [Backlog](BACKLOG.md) · [AR Lite](AR_LITE.md) · [Retour sur 0.8](REPRISE.md)

Le propriétaire a signalé un compagnon qui flotte et qui semble suivre l’écran. La présence dans le monde réel reste à valider. La 0.9 apporte une correction mesurable sur scènes synthétiques et les outils nécessaires pour observer ce qui se passe sur le téléphone. Un [premier essai réel de la 0.9.0 et les changements de la 0.9.1](MEMOIRE_LITE.md) sont désormais documentés. Les chiffres ci-dessous décrivent la campagne antérieure.

**[Prises 0.9.7](ESSAIS_097.md)** · **Tout** réunit les trois vues et passe en première position. Les codes historiques restent 1 pour Tout, 0 pour Contours, 2 pour Calculs et 3 pour Carte. Un MP4 et le journal exporté partagent le même nom avant leurs extensions. L’identifiant se termine par le temps de préparation de cette prise. Le lecteur prend par défaut la vidéo qui termine l’export, même si plusieurs captures ont eu lieu dans la session.

**Prises 0.9.6** · [Bilan des trois essais](ESSAIS_096.md). Le préfixe commun au MP4 et au journal devient `ARPet-v0.9.6-dev-c17-…`. Le premier événement conserve `data.version` et ajoute `data.versionName` et `data.versionCode` lus sur le paquet installé. Chaque bloc gzip suivant rappelle la version dans le champ `apk` de sa première ligne. Le lecteur accepte les anciens journaux sans code et signale les versions contradictoires. Si le début manque, il recherche un bloc lisible. Le nom seul reste un indice non vérifié.

**Mise à jour du 12 décembre 2026** · [Glissement en virage, relecture et test de la 0.9.3](ORBITE_LITE.md). Le journal comprend aussi les accélérations horizontales dans le repère local, l’anticipation horizontale, la correction inertielle, les déplacements récupérés et les retours sur référence protégée. Les échantillons de la 0.9.2 permettent une relecture partielle.

**Carte de la 0.9.5** · [Vérifier la mémoire des obstacles et le suivi](CARTE_LITE.md). Utiliser **Tracés → Carte** pour la vue du dessus et **Tout** pour la géométrie projetée dans la caméra. Le cadran est enregistré dans la vidéo et ses données dans `lite.map`. L’export vectoriel restitue la géométrie projetée. La commande `python tools/check-scene.py journal.jsonl.gz --video 1` rejoue les pistes à partir de la 0.9.4.

**Contours de la 0.9.4** · Voir [la légende, les champs de journal et le test de parallaxe](SCENE_LITE.md). Le filtre visuel sélectionné ne coupe ni les calculs ni le journal. L’export SVG réunit par défaut toutes les couches vectorielles enregistrées. Ajouter `--visible-only` pour retrouver le filtre choisi. Les variations de couleur du rendu GPU ne sont visibles que dans la vidéo.

## Filmer un essai utile

1. Choisir **AR Lite**. Ouvrir **Réglages** et indiquer la hauteur de l’objectif. Repérer un joint, une marque sur un tapis ou le contact d’un meuble avec le sol. Éviter les écrans et les personnes dans le champ.
2. Appuyer sur le **rond rouge**. Accepter le dialogue Android et sélectionner AR Pet si ce choix existe. Sur les appareils qui capturent tout l’écran, masquer les notifications privées. Le dialogue peut interrompre puis relancer la caméra. Attendre le retour du flux avant le placement.
3. Conserver **Vision**, passer en **Fixe**, toucher le détail choisi **une seule fois**. Activer **Tracés**. **Tout** apparaît en premier. Passer à **Contours**, **Calculs** ou **Carte** pour isoler une vue. Utiliser **Mesures** au besoin. L’indication en haut à gauche donne le temps écoulé depuis le début du journal, en secondes.
4. Filmer quelques secondes immobile, puis avancer d’environ 50 cm, reculer, se décaler sur un côté et faire un arc en gardant la marque visible. Vérifier la croix jaune pendant tout le trajet. Faire une deuxième prise sur un sol moins détaillé ou en ouvrant la caméra dans une autre direction. Les dimensions du trajet servent à reproduire le test.
5. Arrêter avec le **carré blanc**. Attendre la proposition de copie. Choisir **Garder ici** pour relire la prise ou **Ouvrir Drive avec les 2 fichiers** pour confirmer le dossier de test dans Drive. Quitter l’application pour terminer le journal local. Le menu propose aussi le partage volontaire du journal en cours sur Android 10 et suivants.

| Fichier local | Où le trouver |
| --- | --- |
| `ARPet-<session>-<temps>.mp4` | `Movies/ARPet` ou Films. H.264 sans son, caméra affichée, compagnon et interface. Plusieurs vidéos peuvent appartenir à un même journal. |
| `ARPet-<session>.jsonl.gz` | `Download/ARPet` ou Téléchargements à partir d’Android 10. Sur Android 8 et 9, `Android/data/fr.arpet.app/files/Documents`. Un journal dès l’entrée dans l’application, y compris sans vidéo. |

Le menu et les trois modes partagent le journal pendant un même passage au premier plan. Une nouvelle entrée après arrêt des activités ouvre un autre fichier. Le dialogue de capture conserve la session. Le journal contient le modèle du téléphone, des horaires, des mesures de mouvement et des positions locales. Il ne contient ni images, ni coordonnées GPS, ni identifiants réseau. La vidéo peut révéler l’environnement réel. La copie automatique des deux fichiers nécessite un accord distinct. Aucun transfert automatique d’un lancement sans vidéo. Les fichiers peuvent occuper plusieurs mégaoctets par minute. Les conserver hors Git.

### Choisir le dossier ou reprendre une vidéo

Le bouton **Ouvrir Drive avec les 2 fichiers** prépare le MP4 et le journal `.jsonl.gz` de la session sur laquelle la prise a commencé. Vérifier la présence des deux dans Drive et choisir le dossier habituel. Le [partage Android de plusieurs fichiers](https://developer.android.com/training/sharing/send) utilise des autorisations de lecture pour ces deux fichiers. Avec **Enregistrer les deux dans un ZIP**, le sélecteur ponctuel crée une archive unique, utilisable aussi si le client Drive refuse un partage mixte.

Dans **Vidéos, journaux et Drive**, sélectionner **Choisir le dossier AR Pet** ou **Copie auto…** pour un dossier déjà lié. Vérifier le compte et le dossier avant de cocher **Copier automatiquement les prochaines vidéos et leurs journaux**. Une autorisation de la 0.9.6 pour la vidéo seule ne suffit pas. L’[accès au dossier par Android](https://developer.android.com/training/data-storage/shared/documents) dépend du fournisseur. Un dossier local ne synchronise rien à lui seul. Si Drive n’est pas proposé, utiliser le bouton d’envoi direct.

Garder AR Pet ouvert pendant la copie. Le fournisseur termine ensuite la synchronisation à son rythme. Une erreur de copie vers le dossier désactive l’automatisme. Contrôler les éventuels fichiers partiels sur Drive si le fournisseur refuse leur retrait. Les originaux restent sur le téléphone. **Reprendre la dernière prise** réutilise la même vidéo et la même borne du journal. Si le journal n’a pas pu être finalisé ou s’il s’agit d’une ancienne prise sans association, l’application signale explicitement **Vidéo seule** et demande un choix manuel.

Le journal local continue normalement. La copie inclut les mesures depuis le lancement, y compris les prises précédentes de cette même session. Le bloc gzip se termine par `video.result` avec `snapshot=true`. La limite est comptée après fermeture et vidage du bloc. Un [descripteur Android](https://developer.android.com/reference/android/os/storage/StorageManager) permet à Drive de relire ce préfixe sans dupliquer le fichier ni accéder aux mesures ultérieures. Les événements `video.delivery` de l’envoi sont donc à consulter dans les journaux locaux. Ils indiquent la taille des deux fichiers, l’ouverture du client, le début de la copie, la fermeture ou l’échec du flux. Ils n’attestent pas l’arrivée sur le serveur et ne contiennent aucun identifiant de destination.

Le service de premier plan [MediaProjection](https://developer.android.com/media/grow/media-projection) ne fonctionne que pour la capture demandée. La source est détachée à la perte de focus, réattachée lors d’un changement rapide entre modes et arrêtée à la sortie, à la révocation ou après perte de focus prolongée. Le suivi du compagnon reste limité au premier plan. Android 8 et 9 demandent l’écriture de la vidéo en stockage partagé. Les versions suivantes utilisent [MediaStore](https://developer.android.com/training/data-storage/shared/media).

## Distinguer distance et taille dans la 0.9.2

Le [suivi de hauteur](HAUTEUR_LITE.md) ajoute la distance de l’objectif au centre nominal, la profondeur et le diamètre de référence projeté au journal Lite. La grille se lit avec la croix d’appui et un détail physique stable. Le [lecteur](../tools/read-session.py) donne les distributions et les interventions du relais vertical. [check-lift.py](../tools/check-lift.py) compare les déplacements optiques rendus et l’estimation par accélération sous hypothèses de repos aux bornes.

## Lire les tracés

| Couleur en Lite | Sens |
| --- | --- |
| Blanc | Points recherchés ou candidats au départ et verticale passant par l’appui. |
| Cyan | Prédiction par la pose précédente, centre de visée et grille au pas de 25 cm sur le plan supposé. Cette grille ne prouve aucune détection du sol. |
| Vert | Associations qui ont participé à une solution retenue par la fusion. |
| Rouge | Associations écartées ou solution visuelle refusée. Une recherche sans destination n’a aucun segment de déplacement. |
| Violet et rose | Flux utilisé pour la parallaxe et hypothèses d’obstacle. La verticale indique la hauteur estimée. Un grand anneau indique la marge d’évitement après confirmation. |
| Jaune | Croix de l’appui, empreinte du corps, cap et segment vers le centre de marche estimé. Le bas de la silhouette projetée peut masquer le contact. |

Les associations correspondent à la dernière image analysée et disparaissent au-delà de 350 ms. La grille et le compagnon utilisent la projection du rendu courant. Le journal distingue ces deux instants. Les commandes de diagnostic ne modifient pas la pose. En Simulation, les traits bleus donnent une règle de 50 cm graduée tous les 10 cm et le sens de marche. En ARCore, les polygones horizontaux passent de l’orange au vert quand la hauteur se stabilise. Les trois axes locaux mesurent 18 cm. Les calculs internes non exposés par le SDK restent inconnus.

## Examiner un journal hors ligne

Depuis la 0.9.1, l’origine par défaut est la première vidéo confirmée enregistrée. Un fichier incomplet peut laisser une prise de statut inconnu. Les tentatives qui ont échoué restent numérotées pour `--video`. Le service attend la disponibilité du contenu avant de lancer l’encodeur. Les événements `video.visibility` permettent de distinguer la perte du focus de celle du contenu.

Python 3 sans bibliothèque externe, depuis la racine du dépôt.

~~~sh
python tools/read-session.py JOURNAL.jsonl.gz
python tools/read-session.py JOURNAL.jsonl.gz --video 1 --at 6 --window 1 --svg ARPet-reperes.svg
~~~

La seconde commande examine les événements dans une fenêtre de ±1 s autour de la sixième seconde de la première vidéo et exporte les traits les plus proches, même masqués. `--video 0` utilise le début du journal. Le temps `video.start` est relevé au démarrage de l’encodeur. La première image du MP4 peut être décalée. Pour recouper finement, lire le compteur de session filmé avec Tracés, puis utiliser `--video 0 --at` avec cette valeur. Les dimensions UV concernent la surface GL, qui peut n’occuper qu’une partie de l’écran.

Chaque ligne JSON comporte `seq`, `utcMs`, `tNs` monotone, `elapsedMs`, `event`, `dropped` et `data`. Les événements de rendu partagent `mode`, `frame` et `frameNs`. Les valeurs indisponibles sont nulles ou signalées comme absentes. Une file bornée de 2 048 événements alimente un rédacteur distinct. En saturation, les trous de séquence et le compteur de pertes cumulées rendent la perte visible. Les blocs gzip successifs préservent les blocs précédents en cas d’arrêt brutal. Vérifier `session.end`, les pertes et la fin de chaque vidéo avant de conclure.

| Famille | Mesures utiles |
| --- | --- |
| `session.*`, `app.*`, `menu.*`, `video.*` | Durée, version, modèle, API, écran, transitions, consentement, début, interruptions, fin, résolution, débit cible, résultat et taille. |
| `lite.capture`, `lite.optics`, `lite.image` | Numéro caméra, horloges, focale, recadrage, exposition, sensibilité, mise au point, stabilisation, âge, doublons, correction des petites avances. |
| `lite.rotation`, `lite.accel`, `lite.step`, `lite.pose` | Échantillons et précision, pas acceptés ou rejetés, orientation, retard, distance brute, hauteur, caméra fusionnée, cible, vitesse, vue et projection. |
| `lite.read`, `lite.analysis`, `lite.matches` | Luminance, contraste, temps par étape, vues de référence, tentatives, associations, nombre de points, résidu, échelle, correction relative, fusion et flux indépendant. Pixels 128 × 192 depuis le bas gauche. XY pour les points, XYXY pour les paires et XYXY suivi du coût pour le flux. La trace conserve la solution ou la meilleure tentative, sans les fenêtres de corrélation intermédiaires. |
| `lite.world`, `lite.frame`, `lite.timing`, `lite.construction` | Centre de marche, position, cap, angles, masquage, obstacles avec hauteur, nombre de confirmations et âge, cadence, interruptions, p50 et p95 des intervalles image, âge, lecture, pose et rendu, dans cet ordre. Le journal enregistre aussi les actions, placements, reprises et erreurs. |
| `simulation.frame`, `ar.frame`, `pet.draw` | État du mode, caméra, suivi, support, animations, pose du corps, matrices, qualité, projections du centre et de l’appui et temps CPU des étapes. La fin de soumission OpenGL ne mesure pas la fin du calcul GPU. |
| `geometry` | Visibilité, surface, suite des groupes `nom/L ou P/ARGB hex/nombre de sommets`. Dans `uv1e4`, diviser les paires d’entiers par 10 000. Origine en haut à gauche. L utilise deux sommets par segment, P un par point. |

## Causes et corrections du suivi

En Fixe, la position du corps peut rester exacte dans la scène alors que la caméra virtuelle bouge trop peu. Si un sol sombre ne fournit plus huit associations assez réparties ou si un changement de cadrage place toutes les vues protégées hors du champ de recherche, l’ancienne version pouvait garder la même translation sans pas confirmé. Le retour au point initial masquait cette erreur.

- Détecter le détail spatial faible, lisser puis renforcer le contraste utile si cela augmente les points disponibles. Écarter les motifs périodiques détectables. La caméra affichée reste intacte.
- En l’absence d’une référence accessible, comparer deux vues successives distantes de 40 à 500 ms. Limiter le déplacement et la variation de hauteur, garder les contrôles de fusion. Le suivi relatif peut dériver. Rechercher encore les vues protégées, sans rattachement arbitraire du compagnon.
- Lire l’heure après acquisition de la texture. Borner à la réception une avance du producteur d’au plus 33 ms en horloge commune et la signaler. Écarter les grands écarts et conserver le gel de la projection sur image figée. Si une nouvelle image arrive hors délai, actualiser seulement l’orientation quand elle est disponible. Empêcher un placement sur une image périmée.
- Élargir la pénombre visible en plongée. Les positions et le diamètre restent inchangés.

Le [GPS de téléphone](https://archive.gps.gov/systems/gps/performance/accuracy/) a typiquement un rayon d’erreur de 4,9 m à ciel ouvert. Le [Wi-Fi RTT](https://developer.android.com/develop/connectivity/wifi/wifi-rtt) exige du matériel compatible et donne typiquement 1 à 2 m avec au moins trois points d’accès. Ces ordres de grandeur sont insuffisants pour cet appui. Lite conserve un repère local. Les détails fixes proches du sol sont utiles. Une surface surélevée, mobile ou réfléchissante peut tromper le modèle de plan. La triangulation des obstacles reste indicative. Il n’y a ni reconnaissance sémantique de mobilier ni reconstruction complète de la pièce.

## Preuves du 12 décembre 2026

[Révision évaluée](https://github.com/goldaj/arpet/commit/93c415cf98f9ca6aec14ce249f333faa363c122a) comparée à [la base 0.8](https://github.com/goldaj/arpet/commit/f877784848e2bb55abd5e3b57e847d9f6fadeb3a). Exécuter `bash tools/check-core.sh --audit`. La [sonde](audit/Parallaxe.java) rejoue des images avec grain, flou et bruit, une orientation perturbée et des délais simulés. Le nom des sols décrit le grain, sans simulation d’un véritable reflet. Pour la base, compiler cette même sonde avec les sources précédentes et lui passer `--mesures`. Les tests ne reproduisent pas les optiques, la cadence et la scène réelles du propriétaire.

| Parcours sans pas | Poses 0.8 | Poses 0.9 | Erreur caméra maximale 0.8 → 0.9 |
| --- | ---: | ---: | ---: |
| Satiné, approche de 60 cm et retour | 3/29 | 29/29 | 60,0 → 5,1 cm |
| Satiné, arc de 60° et retour | 6/45 | 44/45 | 111,7 → 7,1 cm |
| Mat, approche et retour | 7/29 | 29/29 | 44,6 → 5,6 cm |
| Mat, arc et retour | 9/45 | 45/45 | 87,0 → 7,6 cm |
| Lisse, approche et retour | 20/29 | 29/29 | 15,2 → 5,2 cm |
| Lisse, arc et retour | 9/45 | 45/45 | 92,8 → 7,2 cm |
| Uni, les deux parcours | 0/74 | 0/74 | Translation non observable |

Sur le satiné, la descente de l’appui à mi-parcours passe de 5 à 520 pixels pour 520 attendus en 1080 × 2400. L’écart maximal sur toute l’approche demeure de 63 pixels et de 74 pixels sur l’arc. Sur les cinq sols détaillés, 201/370 puis 368/370 poses. Après une inclinaison initiale de 33° hors des vues accessibles, 16/16 poses locales, erreur maximale de 4,8 cm, puis récupération de l’origine. Ces valeurs concernent ces essais précis.

**Contrôles logiciels**. 125 contrats JVM comptabilisés par les suites, plus le parcours de reprise locale et les sondes d’audit. Gradle 8.11.1, JDK 17, SDK 35. Compilation, tests du moteur, lint Android et assemblage réussis. Lint signale 31 avertissements dont la mise en page portrait et les textes incorporés, aucune erreur. APK local de test signé comme la 0.8 précédente, SHA-256 `241002ebd62dc3f7d0f36f409ee903de1c7709c35d1769f208e5ccdff297fc6f`. La CI peut utiliser une autre signature de développement.

**Émulateur Android 13 isolé**. Mise à jour installée, binaire relu et vérifié. Menu, Simulation et Lite, Tracés et Mesures, Fixe, refus de capture puis nouvelle autorisation, arrêt manuel, sortie et nouveau lancement. MP4 relu de 227 images H.264 en 544 × 960 sur 13,805 s, sans piste audio. Un journal de 97,305 s contient 15 128 événements successifs sans perte signalée, 205 analyses et 2 050 rendus avec géométrie enregistrée dont 906 avec tracés visibles et 1 144 avec tracés masqués. Nouvelle entrée à chaud avec un fichier différent. Export SVG vérifié autour de la sixième seconde. Douze petites avances d’horloge bornées, des images hors délai et des périodes sans suivi demeurent observables. L’émulateur affiche une mire animée. Il ne prouve ni la stabilité sur le sol réel ni la qualité du suivi ARCore. L’effet de la capture sur la cadence, la chauffe et le stockage du Redmi reste à mesurer.
