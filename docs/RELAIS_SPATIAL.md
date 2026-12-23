# Relais spatial après la RC8

**Mise à jour du 14 décembre après reprise.** Ce document conserve le diagnostic et les idées antérieures. Lire [les résultats RC9](ESSAIS_RC9.md), [les indicateurs actuels](DIAGNOSTIC.md#campagne-100-rc9-du-14-décembre-2026) et [l’état des tickets](BACKLOG.md#suite-spatiale-de-la-rc8) avant la prochaine modification.

**14 décembre 2026 · Dernière application livrée, RC8 (26)** · [Code de référence](https://github.com/goldaj/arpet/commit/bd3b2fdcd8c4ecb9d43e46c93ecf1c57d8735bbd) · [CI de la livraison](https://github.com/goldaj/arpet/actions/runs/49146700731)

**À la reprise, commencer par la table basse.** De 5 min 10 à 5 min 14 sur la prise C, la carte place des surfaces devant Moka, le rendu estime une couverture nulle et la position virtuelle reste au sol. Expliquer le désaccord avant de demander au propriétaire de scanner à nouveau la pièce. Les preuves existantes suffisent pour ouvrir ce travail.

| Besoin | Lecture |
|---|---|
| Comprendre les demandes et les limites | [Journal expurgé](CONVERSATIONS.md#retour-de-la-rc8-et-mémoire-évolutive) · [Cadrage](VERSION_1.md#cible-spatiale-après-la-rc8) · [Consignes](../AGENTS.md) |
| Retrouver les observations, les mesures et la méthode | [Trois prises RC8](RETOUR_RC8.md) · [Banc de référence](ESSAIS_RC8.md) |
| Choisir les tickets et suivre leur état | [SP-01 à SP-20](BACKLOG.md#suite-spatiale-de-la-rc8) · [Priorités produit](BACKLOG.md#vingt-priorités-du-13-décembre) |
| Comprendre la dernière intuition du propriétaire | [Poids, anticipation et réapprentissage](MEMOIRE_EVOLUTIVE.md) |

La demande du 14 décembre porte sur la documentation. Les paragraphes de conception sont des recommandations à éprouver lors de la prochaine reprise. Aucune nouvelle version ni extension de la collecte distante n’est décidée ici.

## Expérience visée

1. **Entrée dans un lieu.** Proposer une pièce, laisser choisir une fiche existante, en créer une ou rester sans attribution. Apprendre en continu au premier plan, même avant ou après une vidéo. Pouvoir rattacher le brouillon à l’arrêt. Distinguer à l’écran « lieu choisi », « lieu reconnu » et « carte recalée ».
2. **Présence.** En Fixe, faire le tour, s’approcher, se baisser et se relever sans déplacement virtuel ni rotation imposée à Moka. Le sol, la taille apparente, l’ombre et le premier plan doivent rester cohérents à chaque étape. Un piétinement, une perte visuelle ou un retour caméra ne justifient pas un nouveau placement.
3. **Volumes.** Quand l’objectif passe derrière un meuble, le bord réel cache progressivement les parties correspondantes du compagnon. Le corps reste visible à travers une ouverture. Un meuble haut peut offrir un abri si le passage et le dégagement sont prouvés. Un plateau, son pied et son dessous ont des fonctions différentes.
4. **Vie autonome.** En Libre, prévoir les collisions, explorer, se détourner ou attendre sans téléportation. Moka peut s’intéresser à l’utilisateur puis reprendre sa propre activité. La limite de promenade réglable ne limite pas le rendu. Conserver le diamètre nominal de 48 cm et le comportement de retour à pied.
5. **Visite suivante.** Profiter de l’historique avant de tout revoir, vérifier le repère local, réviser ce qui a changé et conserver ce qui tient encore. L’utilisateur peut comprendre ce qui est connu, incertain ou manquant, corriger une attribution et oublier un lieu.

## Premier correctif

**SP-05 et SP-15.** Mon hypothèse prioritaire est que la géométrie disponible pour la carte se perd ou n’est jamais utilisée dans le chemin de masquage. L’autre explication sérieuse est un plateau mal reconstruit. Les deux défauts peuvent coexister. La [relecture des 20 mesures](RETOUR_RC8.md#reproduire-le-désaccord-de-la-table) permet de les séparer.

1. Reproduire le contrôle indépendant hors Git. Identifier la dernière pose et la dernière observation avant chaque dessin. Relever les retards, la génération, le recadrage et les ruptures de suivi. Comparer les temps d’exposition et de présentation.
2. Suivre une surface depuis les points stéréo, le regroupement, la segmentation et la reprojection jusqu’à la texture de profondeur et au dessin. Journaliser des motifs disjoints pour absence de mesure, incompatibilité de repère, masque périmé, pixels rejetés, profondeur derrière le corps, points hors champ et masque utilisable. Ne pas recopier une scène privée dans la télémétrie.
3. Sur banc, tracer séparément la projection du plateau, la partie soutenue par des points fiables, les pixels de profondeur conservés et la fraction du corps attendue derrière. Vérifier l’axe vertical, le recadrage, les unités et la comparaison en profondeur optique, y compris à l’approche du bord du champ.
4. Tester une contribution des seules portions opaques confirmées. Exiger une cohérence de pose, d’apparence et de profondeur récentes. Conserver les trous et les discontinuités. Fusionner avec la profondeur actuelle au premier plan fiable le plus proche. Une silhouette arrivée tard garde sa date, sans créer une mesure supplémentaire ni prolonger un masque.
5. Vérifier le sens inverse du mouvement, Moka devant le meuble, une ouverture, une personne mobile, un bord fin, un changement de vue rapide et la perte d’analyse. Aucun nouveau masquage ne doit modifier la pose virtuelle. Mesurer aussi la disparition et le retour de l’ombre.

**Quand s’arrêter sur ce correctif** — Si une projection correctement datée reste décalée, reprendre SP-04 et SP-07 avant d’élargir le masque. Si la géométrie est juste mais la texture vide, corriger l’alimentation ou le rejet. Si la texture est juste et l’image fausse, examiner les coordonnées de texture et la comparaison dans le shader. Ne pas régler le problème en allongeant toutes les expirations.

## Où intervenir dans la RC8

Les liens pointent sur les sources du dépôt. Pour reproduire exactement les chiffres, employer le commit indiqué en tête.

| Chaîne | Fichiers et comportement à vérifier |
|---|---|
| Lieu et attribution | [LiteActivity](../app/src/lite/java/fr/arpet/app/lite/LiteActivity.java) propose aussi la fiche unique comme raccourci. [PlaceBook](../app/src/lite/java/fr/arpet/app/lite/PlaceBook.java) distingue brouillon et sélection. Une sélection manuelle entraîne la déduplication et l’ajout, sans recherche normale d’autres lieux. Un indicateur `known=false` est donc possible pendant l’apprentissage. La suggestion peut survivre à la preuve qui l’a créée. |
| Vues | [PlaceShelf](../app/src/lite/java/fr/arpet/app/lite/PlaceShelf.java) prélève selon la charge. [ScenePerception.offer](../app/src/lite/java/fr/arpet/app/lite/ScenePerception.java) échantillonne les aperçus avant la mesure géométrique éventuelle. Un masque voisin peut avoir jusqu’à 550 ms de décalage. Ne pas attribuer automatiquement la pose du dernier rendu à l’image. |
| Stockage | [PlaceVault](../app/src/lite/java/fr/arpet/app/lite/PlaceVault.java) utilise SQLite hors sauvegarde. [PlaceBook.View](../app/src/lite/java/fr/arpet/app/lite/PlaceBook.java) conserve des points et descripteurs 2D. [PlaceArchive](../app/src/lite/java/fr/arpet/app/lite/PlaceArchive.java) concerne la reprise privée. L’index en mémoire parcourt l’historique pour choisir quelques comparaisons fines. Le coût augmente avec la base. |
| Suivi | [LiteRenderer](../app/src/lite/java/fr/arpet/app/lite/LiteRenderer.java), [LivePoseFusion](../app/src/lite/java/fr/arpet/app/lite/LivePoseFusion.java), [SceneTriangulation](../app/src/lite/java/fr/arpet/app/lite/SceneTriangulation.java) et [DepthSweep](../app/src/lite/java/fr/arpet/app/lite/DepthSweep.java). Séparer translation, hauteur, mouvement du marcheur et rotation de l’objectif. Surveiller les bornes actuelles de 0,40 à 2,40 m et les changements de repère. |
| Relief | [SurfaceAtlas](../app/src/lite/java/fr/arpet/app/lite/SurfaceAtlas.java) regroupe des appuis et construit des blocs et plateaux. La carte locale plafonne à 1 280 cellules. Sans reconfirmation, retrait après 2,1 s pour une hypothèse, 14 s pour une cellule active sans catégorie ou 24 s si étiquetée. Une rupture de plus de 2 s entre mises à jour peut vider l’atlas. Ces règles ne plafonnent pas les vues du lieu. |
| Sémantique | [SceneObjects](../app/src/lite/java/fr/arpet/app/lite/SceneObjects.java) connaît 21 classes, fond inclus. Il manque notamment mur, porte, bibliothèque et armoire. [ObjectRanges](../app/src/lite/java/fr/arpet/app/lite/ObjectRanges.java) distingue pied apparent, borne, stéréo et combinaison. Une borne lointaine utilisable pour masquer n’est pas une position de collision. |
| Rendu | [SpatialDisplay.occlusion](../app/src/lite/java/fr/arpet/app/lite/SpatialDisplay.java) sélectionne les couches récentes, avec des contrôles jusqu’à 850 ms. [DepthMatte](../app/src/lite/java/fr/arpet/app/lite/DepthMatte.java) et [SurfaceCover](../app/src/lite/java/fr/arpet/app/lite/SurfaceCover.java) construisent et reprojettent les profondeurs. [PetRenderer.cover](../app/src/main/java/fr/arpet/app/render/PetRenderer.java) sonde au plus 49 points. [PetArt.behindScene](../app/src/main/java/fr/arpet/app/render/PetArt.java) décide du rejet effectif des fragments. Le rectangle d’un plateau n’est pas directement dessiné comme un cache. |
| Déplacements | [RoomMap](../app/src/lite/java/fr/arpet/app/lite/RoomMap.java), [RoomTerrain](../app/src/lite/java/fr/arpet/app/lite/RoomTerrain.java), [LiteWorld](../app/src/lite/java/fr/arpet/app/lite/LiteWorld.java) et [PetController](../core/src/main/java/fr/arpet/core/PetController.java). Le trajet tient déjà compte du terrain et de plusieurs familles d’obstacles. Les distances aux blocs restent surtout planaires. Les barrières immédiates expirent à 650 ms. Pour certains meubles elles exigent la source `BOTH`. La familiarité augmente le poids du support courant sans restaurer les meubles. |
| Interface et mesures | [LiteMapView](../app/src/lite/java/fr/arpet/app/lite/LiteMapView.java) affiche aussi du relief. Le compteur « obstacle » de [LiteRenderer](../app/src/lite/java/fr/arpet/app/lite/LiteRenderer.java) ne compte que `tracking.obstacles.confirmed()`. Séparer à l’écran appuis, blocs, silhouettes, volumes persistants réobservés, prédictions et raison d’attente. Le [journal de la prise](../app/src/main/java/fr/arpet/app/ScreenRecordingService.java) peut être arrêté avant le choix présenté par [VideoDelivery](../app/src/main/java/fr/arpet/app/VideoDelivery.java). |

## Ordre de réalisation

| Étape proposée | Tickets | Preuve recherchée avant de généraliser |
|---|---|---|
| A · Expliquer et corriger le premier plan | SP-05, 15 | Cas de la table expliqué, meilleur recouvrement sur zones opaques annotées, ouvertures et avant-plan négatif préservés. |
| B · Fiabiliser les observations | SP-02, 04, 07, 08 | Pose liée à la bonne exposition, échelle stable sur approche et flexion, niveaux du meuble distincts, mur et porte correctement séparés. |
| C · Partager et conserver les volumes | SP-01, 06, 13, 09, 14 | Carte privée migrable. Le rendu et le déplacement utilisent les mêmes surfaces datées, chacun avec ses critères. Sol libre sous un meuble vérifié. |
| D · Revenir dans une pièce et la réviser | SP-03, 12, 19, 20 | Recalage indépendant, correction progressive et changements locaux fiables. Comparaison des poids sur une visite tenue à l’écart. |
| E · Rendre l’apprentissage vérifiable | SP-16, 17 | Distinguer ce qui est vu, prédit et inconnu. Guider une exploration utile sans lui donner de durée imposée. |
| F · Évaluer les calculs supplémentaires | SP-10, 11, 18 | Gain démontré après transport et calcul, mémoire et fluidité acceptables. Un résultat négatif justifie de garder la solution légère. |

Les étapes peuvent se chevaucher. Définir les identifiants, les états d’incertitude et les changements de version avant d’écrire le nouveau stockage. Livrer par étapes testables. Garder la première correction d’occultation indépendante d’une migration, d’un serveur ou d’un changement de modèle.

## Architecture recommandée

### Enregistrer la preuve et sa qualité

- Lier chaque observation à un identifiant local de lieu, une visite, une génération de caméra, une exposition monotone, une calibration et un recadrage. Conserver la pose et son incertitude quand elles existent, les indices de profondeur et leur provenance, la zone de visibilité et les références aux surfaces soutenues. Les instants monotones ne sont comparables que dans leur domaine d’horloge.
- Garder une file bornée pour rattacher une pose mesurée tardive à la même exposition. Sur échec de jointure, laisser la vue disponible pour reconnaître l’apparence. Les signatures RC7 et RC8 n’ont aucune pose récupérable à partir de leurs seuls octets.
- Ajouter des tables versionnées par transaction. Préserver les fiches, les noms normalisés, les visites, les signatures et le marqueur de reprise. Tester mise à jour interrompue, réouverture et oubli. Invalider les écritures tardives après suppression. Une vue ne doit jamais changer de pièce à cause d’une tâche asynchrone.
- Indexer les signatures sur disque et charger les candidates à la demande. Écrire progressivement les nouvelles preuves. Garder une fenêtre de travail en mémoire, sans quota fonctionnel sur le nombre de vues ni arrêt arbitraire de l’apprentissage. Signaler explicitement une impossibilité d’écrire.

### Retrouver le repère sans déformer la scène

1. Distinguer repère de scène, repère de chaque sous-carte et repère du lieu. Conserver la transformation, sa version, sa qualité et les références utilisées. Une sélection de lieu restreint la recherche mais ne fournit aucune transformation.
2. Chercher même en sélection manuelle, en excluant l’image courante et les voisines de la même rafale. Comparer plusieurs zones et les lieux concurrents. Un quadrillage de sol ou plusieurs étagères identiques peuvent donner un excellent faux résultat.
3. Lorsque des points 3D fiables existent, essayer une estimation robuste de pose par correspondances 2D–3D et contrôler les résidus de reprojection, la dispersion dans l’image, la gravité, l’échelle et la cohérence temporelle. Une correspondance 2D isolée ne donne pas une translation métrique. Attendre une base suffisante plutôt que de fusionner deux origines douteuses.
4. Pour une boucle confirmée, répartir la correction entre poses de référence et borner la transition affichée. Séparer la correction du repère caméra de la position de Moka. Éviter de consommer deux fois un même déplacement via vision, pas et correcteur distant. Revenir au suivi relatif si la confiance chute.
5. Comparer avant fusion. En cas de conflit, conserver la sous-carte en attente. Un décalage global suggère une mauvaise pose. Un écart local répété suggère un changement réel. Voir [la mise à jour des poids](MEMOIRE_EVOLUTIVE.md#première-règle-de-mise-à-jour-à-tester).

### Faire servir les mêmes observations à deux décisions

Je commencerais par des surfaces locales avec contours vérifiés et des colonnes permettant plusieurs intervalles occupés en hauteur. Un sol et un unique sommet par cellule ne décrivent pas le vide sous une table. Une grille 3D dense de toute la pièce me semble prématurée sur ce téléphone. Comparer le coût et la fidélité avant de choisir la représentation définitive.

- **Rendu.** Reprojeter les régions opaques cohérentes dans l’image courante. Une prédiction seule ne cache rien. Une vitre peut gêner la marche tout en laissant voir Moka.
- **Marche.** Tester le volume balayé, le gabarit du compagnon, l’appui du sol et le dégagement. Une ombre peut modifier l’image sans fermer un trajet. Distinguer passage libre, occupé et inconnu. Ralentir, contourner ou attendre si la décision reste fragile.
- **Mémoire.** Les données durables servent à chercher, anticiper et réévaluer les observations. Les objets dynamiques et les vieux masques ne deviennent jamais des surfaces fixes par simple répétition. Un retrait confirmé rouvre le passage.

## Mes doutes et les choix que je testerais

| Hypothèse | Pourquoi j’hésite | Expérience qui permet de trancher |
|---|---|---|
| La perte de relief provient du téléphone. | Le cas de la table présente déjà une incohérence avec les données disponibles. Plus de puissance pourrait seulement produire plus vite la même erreur. | Rejouer les mêmes poses et mesures hors ligne en isolant masque, association et échelle. Mesurer séparément le coût sur l’appareil. |
| Un modèle intérieur plus riche suffira. | Une étiquette correcte sans profondeur ni stabilité reste inutilisable pour le trajet. L’inférence actuelle revient déjà tard. | Comparer un petit modèle intérieur sur vues clés, un suivi léger entre deux résultats et la géométrie seule. Mesurer distances réellement utilisables et retards au 95ᵉ percentile. |
| Une profondeur monoculaire réglera les surfaces lisses. | Son échelle peut varier selon le cadrage. Les reflets et les textures répétitives sont trompeurs. | Recaler sur des profondeurs indépendantes, vérifier les bords sur des vues réservées, refuser localement les écarts et conserver le repli sans IA. |
| Une mémoire plus longue rendra tout stable. | Un ancien meuble peut occuper longtemps un passage vide. Une mauvaise boucle peut contaminer la pièce entière. | Déplacer un meuble et changer de lumière. Mesurer fausses fusions, délai de retrait et erreurs de retour, avec et sans pondération. |
| Le VPS peut corriger la scène en direct. | Le service de pose existant travaille sur du mouvement relatif. Il n’a pas les signatures ni la carte de la pièce. Une réponse retardée peut amplifier la dérive. | Conserver la voie locale, comparer les corrections à temps, tardives et perdues. Étudier une consolidation de carte séparée uniquement si le gain et le cadre de données le permettent. |

### Limite du calcul distant

Le [correcteur ARP3 documenté](RECALAGE_DISTANT.md) reste distinct d’un service de cartographie. Respecter les contrôles de génération, d’ordre et d’âge dans [PoseAdjustment](../app/src/lite/java/fr/arpet/app/lite/PoseAdjustment.java). Garder le suivi de la caméra, le rendu, la marche immédiate et la possibilité de désactivation sur le téléphone. Les plafonds documentés du service ne constituent pas une réserve de calcul disponible pour un modèle lourd.

Pour SP-18, commencer par une comparaison hors ligne sur des scènes de test autorisées. Si un futur choix explicite modifie la règle actuelle de conservation locale, prévoir un canal et un budget distincts, des versions de carte, des réponses rattachées à leurs observations, une validation locale, un retour arrière et l’effacement. Une réponse prévue pour une carte ancienne ne remplace jamais l’état courant. Aucune visite privée ne part au VPS dans le cadre actuel. Laisser le bot de production et les autres services intacts.

## Validation et remise

- Garder la RC8 comme référence des trois prises et la RC5 comme référence historique de stabilité. Réutiliser [les commandes du banc](DEVELOPPEMENT.md#rejouer-les-essais-de-perception-du-13-décembre-2026), les scènes RGB-D et les tests [de masque](../tools/tests/fr/arpet/app/lite/DepthMatteTest.java), [de mobilier](../tools/tests/fr/arpet/app/lite/FurnitureTest.java), [de lieu](../tools/tests/fr/arpet/app/lite/PlaceBookTest.java) et [de cycle Android](../app/src/androidTest/java/fr/arpet/app/lite/PerceptionCycleTest.java). Ajouter un cas ciblé par mécanisme modifié.
- Comparer sur les mêmes séquences la couverture correcte, les faux masquages, le délai de révélation, les erreurs de hauteur, la dérive au retour, les collisions, les attentes injustifiées, le coût de stockage, la latence et la fluidité. Publier effectifs, exclusions, version et contre-exemples. Ne pas réutiliser toutes les prises pour le réglage et l’évaluation.
- Sur le téléphone actuel, ne demander ensuite que ce qui manque. Un passage devant puis derrière la table, un tour avec flexion, une relance sous un autre angle, puis un objet déplacé et un accessoire retiré. Contrôler Fixe et Libre, suivi local et perte réseau. Les vidéos existantes ne suffisent pas à établir la précision métrique réelle.
- Conserver Camera2 à deux lectures et le repli sans analyse. Priorité au suivi et au rendu. Réduire les calculs secondaires sous charge. Ne pas masquer Moka à cause d’un repère perdu. Garder les tracés désactivables, la capture volontaire et le partage vidéo avec son journal associé.
- Pour toute prochaine livraison, suivre [la procédure privée](DEVELOPPEMENT.md#mise-à-jour-privée-du-13-décembre-2026), la CI sur `develop` et les [consignes du dépôt](../AGENTS.md). Une seule application. Aucune donnée personnelle dans Git. Distinguer résultat logiciel, contrôle sur banc et validation physique. Présenter les vingt priorités produit dans leur ordre d’origine avec les trois états lors des bilans de développement.
