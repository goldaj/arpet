# Une pièce, un plan pour toutes les visites

15 décembre 2026 · Android 1.0.0-rc.12 · code 30 · [Code testé 929de4d](https://github.com/goldaj/arpet/commit/929de4de175ba7bc9b1d70a3463a369e48fa6753) · [Recette sur téléphone](DIAGNOSTIC.md#campagne-100-rc12-du-15-décembre-2026) · [Reproduction](DEVELOPPEMENT.md#livrer-la-rc12)

## Décision et parcours

Une pièce sélectionnée est un espace unique. Le sélecteur de la RC11 rendait visibles les redémarrages des calculs de profondeur comme si le logement était découpé en lieux distincts. Il pouvait même faire choisir entre deux parties d’une seule visite continue.

**Mes cartes 3D → nom de la pièce** ouvre directement la reconstruction réunie. Le même écran est disponible en touchant le nom en Lite. Le plan se parcourt en trois dimensions, depuis le dessus ou point par point. **Recentrer** recadre l’ensemble des mesures situées. **À revoir** montre les lacunes locales. Les signatures qui ont servi à reconnaître la pièce ne fournissent aucune dimension à elles seules.

Le relief reste mesuré par morceaux. Le dessin ne ferme pas une porte ou un espace sous la table pour obtenir un beau volume. Une surface horizontale soutenue peut porter sa hauteur. Une étiquette telle que « Table ? » demande une géométrie plausible et plusieurs points consolidés concordants. Elle peut se tromper. Un mur ou un meuble peu texturé peut rester visible seulement par ses points ou ses arêtes. Il s’agit d’un modèle géométrique partiel, sans textures ni mesure de la superficie totale.

Si des observations restent impossibles à situer, **Détails** en donne le nombre. Un passage avec un meuble et un bord du sol en commun peut les rattacher automatiquement. **Situer** permet aussi de les placer dans la vue de dessus. L’orange est un aperçu provisoire. Toucher pour centrer, faire glisser, tourner à deux doigts ou par pas de 5°, puis valider uniquement si l’on reconnaît les repères. L’échelle et les hauteurs sont conservées. **Détails → Annuler le dernier placement** retire le dernier réglage. On peut continuer à enregistrer sans intervenir.

## Prise O reçue après les deux essais précédents

Le fichier vidéo dure **281,67 s**. Les marqueurs du journal sont séparés de **283,53 s**. La version inscrite dans le journal est la **RC10, code 28**. Cette prise explique la fragmentation constatée avant la livraison de la RC11. Elle ne constitue pas un essai du nouveau lecteur. Les originaux et la base locale restent privés.

| Sur l’intervalle entre les marqueurs | Résultat |
| --- | ---: |
| Écritures géométriques | 758 |
| Sans rayon, dont sans rayon ni coin localisé | 482, dont 360 |
| Rayons archivés, dont observations multi-vues supplémentaires | 2 429, dont 18 |
| Vues avec au moins sept coins localisés | 191 |
| Interruptions entre deux écritures de plus de deux secondes signalées comme telles | 13 |
| Changements de génération stéréo | 2 |
| Retours géométriques confirmés en direct | 0 |
| Projections vides sur tentatives | 2 716 / 4 380 |
| Plateaux confirmés | 0 |
| Rendus avec occultation estimée sur rendus évaluables | 99 / 3 683 |
| Vues géométriques cumulées en fin de prise, puis en fin de journal | 3 531 puis 3 540 |

- **Début à 31 s.** Du mobilier et des étagères sont visibles. Le cadrage descend vers le sol puis pivote. Le premier changement de génération précède les premières mesures exploitables. La reprise vers 30 s suit 2,77 s sans écriture géométrique.
- **Vers 56 s et 120 à 128 s.** Le siège fournit des bords contrastés. Le cadrage haut vers une paroi unie en présente beaucoup moins. L’une des interruptions dure 8,06 s. Le téléphone continue pourtant d’enregistrer sa pose.
- **Vers 169 à 175 s, puis vers 245 s.** Le mobilier bas est identifiable à l’image. Ni un contour ni une classe visuelle ne prouvent la profondeur d’un plateau. Le nombre de masquages n’indique pas combien de pixels auraient dû être cachés. Le bord du meuble et le sol restent des points de recette.
- **Vers 273 s.** Après une estimation de hauteur devenue très basse, la hauteur réglée revient à 1,85 m. Le téléphone conserve sa position horizontale lors du réglage. L’ancien lecteur séparait également ces mesures.

Les quatre prédicteurs indiquent 13 sessions. Sur cette prise, les scores de Brier de base et utilisés passent respectivement de 0,12553 à 0,12548 pour le suivi, de 0,2773 à 0,2454 pour la détection, de 0,2915 à 0,2564 pour l’appui et de 0,2950 à 0,2155 pour la route. Les effectifs sont 3 034, 90, 148 et 189. Un score plus bas est préférable. Aucune marche complète n’a été évaluée sur cette prise. Ces chiffres ne prouvent ni le succès des déplacements ni la fidélité des volumes.

## Assemblage et limites

- **Même pièce et même trajectoire.** Le nom canonique ouvre une seule lecture ordonnée. Chaque nouvelle visite garde les origines horizontales continues dans `spatial_axes`. La fin d’un calcul stéréo peut conserver les axes horizontaux de la caméra. Le changement de pièce, la pause et la nouvelle visite interrompent cette continuité. Des origines distinctes peuvent ensuite être rapprochées par la géométrie.
- **Archives précédentes.** Le lecteur distingue les interruptions de profondeur des ruptures de pose. Il contrôle l’ordre des dates, la visite, l’optique, les hauteurs et le déplacement. Une courte rupture inexpliquée ne suffit pas pour réunir deux repères. Pour une ancienne modification de hauteur non étiquetée, la règle supplémentaire exige deux générations successives, au plus 10 s d’intervalle, une position horizontale non nulle quasi identique, la même optique, des directions proches et une variation de hauteur compatible avec un réglage. Ce dernier critère reste une hypothèse réversible de consultation.
- **Entre visites.** En plus de deux appariements individuels indépendants, le lecteur peut regrouper des coins localisés répartis sur plusieurs images. Il recherche des correspondances visuelles réciproques et distinctes, puis un accord métrique sur au moins neuf paires, au moins trois vues de chaque côté et des positions séparées. Il exclut les mesures retirées et les motifs ambigus. Les deux voies peuvent fournir un raccord. Les transformations rigides se composent sur plusieurs visites. Un circuit incohérent est écarté.
- **Repères partiellement localisés.** Quand les deux premiers calculs ne trouvent pas de raccord, le lecteur peut comparer une profondeur mesurée à la direction d’un coin sur une autre vue. L’altitude fournit seulement un point de départ. Le calcul minimise ensuite l’écart aux vrais rayons des caméras. Il faut des mesures des deux côtés et des témoins à deux profondeurs. Un tiers des images de chaque parcours reste à l’écart pour la vérification. La répartition est décalée trois fois et il faut au moins deux estimations cohérentes. Aucun rayon projeté ne devient une nouvelle mesure.
- **Mémoire du téléphone.** Les mesures sont toutes lues. Seuls les index destinés à la recherche coûteuse sont échantillonnés. La lecture réservée au plan vérifie aussi le format des vues sans relief, sans recréer chaque objet temporaire. Sur les données détachées de la base, les rapprochements et la fusion tournent hors de la file d’écriture. Les coins retrouvés et les arêtes mesurées restent distincts des surfaces. Une arête disponible avant la première surface peut déjà être affichée.
- **Placement volontaire.** Le plan affiche en premier l’ensemble relié le mieux étayé. Les autres mesures restent à situer dans cette même pièce. Le placement mémorise uniquement une rotation et une translation horizontales entre deux expositions de la pièce dans `room_layout`. Une preuve géométrique ultérieure entre ces expositions prime. Les observations, l’ancre, les collisions, les occultations, la reconnaissance et les poids d’apprentissage ne sont pas modifiés. Oublier la pièce supprime aussi les placements.

### Relecture partielle de la prise O

Les 13 interruptions signalées durent de 2,50 à 8,06 s. Pendant celles-ci, le suivi émet encore 3 650 poses. En associant les 758 écritures à la pose du même horodatage de capture, la relecture retrouve 499 vues déjà affectées à un repère et 259 en attente lors de leur écriture. Dans ce dernier lot, une seule contient un rayon. Une affectation peut encore changer après l’écriture initiale.

Les 13 repères locaux créés pendant la prise peuvent être reliés par 11 continuités horizontales et une reprise après réglage de hauteur. Les 499 vues regroupées représentent **2 428 des 2 429 rayons**. Cette relecture reproduit le test de continuité temporelle, avec une seule visite, une optique supposée inchangée et des transformations initiales identiques en l’absence de retour mesuré. Le compteur croissant des repères locaux sert d’indice dans cette prise précise, sans fusion enregistrée. Ce raccourci ne convient pas à une visite comportant des retours ou des fusions.

Le journal ne contient ni les descripteurs de la base privée, ni toutes les coordonnées des rayons, ni le modèle affiché. Il est donc impossible de déduire le nombre de points uniques, l’erreur des volumes ou le rattachement des visites précédentes à partir de cette relecture. Une dérive de la trajectoire restera visible dans le plan. Le ratio de rayons ne mesure pas la couverture de la pièce.

## Comparaisons sur banc

Chaque scène publique est partagée en deux parcours. Les deux premiers essais alternent images paires et impaires. Le dernier sépare strictement la première moitié de la seconde. Les poses de référence sont connues et les deux parcours ont une rotation et une translation relatives imposées. Les distances sont estimées par Lite puis les vues sont encodées et relues. La comparaison emploie la méthode de lecture de [la RC11](https://github.com/goldaj/arpet/blob/c94f66919ddec76032150c5e930d7275dadf3a90/app/src/lite/java/fr/arpet/app/lite/RoomMosaic.java) sur les mêmes données. Aucun enregistrement du propriétaire ne participe au banc.

| Régime | Raccords RC11 | Raccords RC12 | Raccords entre scènes différentes, RC11 et RC12 | Écart maximal de position RC12 | Écart angulaire maximal RC12 |
| --- | ---: | ---: | ---: | ---: | ---: |
| Repères disponibles | 2 / 6 | 6 / 6 | 0 / 30 chacune | 5,2 cm | 1,82° |
| Trois coins localisés au plus par vue | 0 / 6 | 6 / 6 | 0 / 30 chacune | 9,9 cm | 1,37° |
| Première puis seconde moitié | 1 / 6 | 4 / 6 | 0 / 30 chacune | 3,1 cm | 0,67° |

Le [premier lecteur de la RC12](https://github.com/goldaj/arpet/commit/e5ec319dca2830b37fa515a73cde0207b5f24e4a) ne raccordait que deux scènes en séparation temporelle. Un essai intermédiaire par projection sans vérification indépendante a produit deux erreurs, dont un demi-tour erroné. Le lecteur livré rejette ces deux raccords. Sur les quatre conservés, deux viennent des projections avec contrôle sur des vues réservées, un des coins cumulés et un de la méthode initiale. La vérification utilise le même corpus de mise au point. Elle ne constitue pas un test sur de nouvelles pièces.

Le déplacement compare les centres de caméra par la transformation estimée et par la transformation imposée. Les parcours alternés sont proches, avec des poses de référence. Ces résultats ne suffisent pas à prédire deux visites réelles faites depuis des endroits différents avec des meubles déplacés. Le banc n’évalue pas l’erreur absolue du téléphone.

## Contrôles de livraison

- L’audit local `bash tools/check-core.sh --audit` du [premier assemblage](https://github.com/goldaj/arpet/commit/e5ec319dca2830b37fa515a73cde0207b5f24e4a) a abouti après reprise du script stabilisé. Sur le code final, `RoomAtlasTest`, `RoomReliefTest`, `RoomSurveyTest` et `RoomMemoryTest` passent, ainsi que les trois comparaisons ci-dessus. L’audit complet fait aussi partie des contrôles GitHub sur `develop`.
- Les tests couvrent les chaînes de transformations, les boucles contradictoires, les motifs répétés, les coupures de profondeur et de hauteur, les surfaces fragiles et la vérification d’un raccord sur des vues réservées. Une paire sans aucune profondeur est ignorée. La pièce synthétique contient 172 triangles au sol, 48 sur le plateau, 100 verticaux et une lacune centrale. Les légendes distinguent une surface anonyme et une table probable.
- Les contrôles Gradle `:core:check`, `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleDebugAndroidTest`, `:app:lintRelease` et `:app:assembleRelease` passent. Le contrôle statique conserve 25 avertissements, dont ceux sur les textes intégrés au code et les vues Android créées directement. Aucun n’est compté comme une erreur.
- `tools/check-package.py` vérifie le paquet signé contre les RC10 et RC11. Certificat identique, version croissante, configuration privée, lanceur unique, trois modes, débogage désactivé. Les formats des poids et des expositions restent inchangés.
- Les 22 tests instrumentés Android de l’archive, du plan, de la perception et du modèle embarqué passent sur l’émulateur sans caméra. Les essais du plan emploient une pièce synthétique et vérifient notamment le rapprochement des visites, les gestes, le placement, l’annulation et l’oubli.
- Lors d’une exécution en parallèle d’une compilation, un test a comparé une étiquette tardive à une vue périmée. Le calcul de profondeur avait duré 821 ms. Au-delà de 675 ms, le maintien d’une vue immobile pouvait déjà la rafraîchir. Le [test corrigé](https://github.com/goldaj/arpet/commit/48161ea739c50a7b9e41ba29aae060db62ed2c8f) attend une nouvelle mesure après cette étape et vérifie que la réponse tardive conserve exactement sa date, son modèle et sa géométrie. La logique de suivi livrée reste identique.

Paquet signé du commit `929de4d` · 24 546 476 octets · SHA-256 `8ab5f6c01362c609ba5f62a7791fe459ad7c2f7ba65899bdc75ca3cb969da86f`.

Un contrôle de volume sur la JVM a répété neuf fois les deux parcours alternés de la scène publique de bureau. Il utilise `RoomAtlasReplay.visit` et `add` en variant l’identifiant de visite de 1 à 18, puis un seul assemblage. Les 3 870 vues sont toutes comptées et situées, avec 1 405 points et 3 044 faces sans placement manuel. Le tas de la JVM était limité à 128 Mio. Il s’agit du même parcours répété, sur ordinateur. Cette mesure vérifie la lecture au-delà du nombre de vues de la prise, sans prédire les délais sur téléphone ni la précision sur dix-huit visites différentes.

Les mises à jour signées depuis les codes 28 et 29 ont été installées séparément sur l’émulateur de test. L’accueil du code 30 conserve la date de première installation, le profil témoin et sa progression dans les deux cas. Avec la caméra refusée, **Mes cartes 3D** s’ouvre depuis l’accueil. Le profil de mise à jour ne contient aucune visite du propriétaire. La migration des archives et le placement de données synthétiques sont vérifiés séparément dans les tests Android.

La recette sur téléphone reste ouverte pour la fidélité des volumes, le raccord des anciennes visites, la fluidité et les occultations. Aucun changement de serveur ou du suivi en direct dans cette livraison.
