# AR Pet — Backlog priorisée

## Suite spatiale de la RC8

**15 décembre 2026 · [Mesures et relecture RC13](ESSAIS_RC13.md) · [Plan unique de la RC12](ESSAIS_RC12.md) · [Plan et mesures de la RC11](ESSAIS_RC11.md) · [Résultats et limites de la RC10](ESSAIS_RC10.md) · [RC9](ESSAIS_RC9.md).** [Relais pour le prochain agent](RELAIS_SPATIAL.md) · [Trois premières prises](RETOUR_RC8.md) · [Mémoire évolutive](MEMOIRE_EVOLUTIVE.md) · [Décisions et limites](VERSION_1.md#cible-spatiale-après-la-rc8)

Ces vingt tickets détaillent les travaux spatiaux. Ils complètent les vingt priorités produit de même rang du 13 décembre. Les niveaux P0 à P2 proposent un ordre technique. Les dépendances désignent les tickets SP. La colonne d’état donne le niveau de preuve au 15 décembre. Les critères de sortie restent les objectifs de recette.

**État en RC13.** SP-01 conserve les compléments à leur exposition et les oublie avec le lieu. SP-03 reste à qualifier sur les vues éloignées et les reprises. SP-16 relit les échantillons fins et les repères sans profondeur, cadre la pièce et précise l’origine des points. SP-17 mesure le débit des lots et des reprises. Le banc compte 4 214 puis 11 474 points sur les mêmes archives et 13 160 avec la seconde passe disponible à chaque occasion. Ces nombres ne mesurent pas la couverture d’un logement. Contrôler le gain réel, les faux reliefs, la fluidité et la taille de l’archive sur le téléphone. La relecture vidéo sur serveur reste une idée examinée, les images restent locales.

**État en RC12.** Le propriétaire fixe la pièce comme unité unique. Les visites du même nom complètent un seul plan. SP-01, SP-03, SP-16 et SP-17 disposent de la continuité d’origine, de l’assemblage entre visites et de l’aperçu facultatif des mesures à placer. Le lecteur peut composer des raccords confirmés et rejeter un circuit contradictoire. Les placements manuels sont révocables et restent privés au dessin. [Mesures et limites](ESSAIS_RC12.md) · [Contrôle sur téléphone](DIAGNOSTIC.md#campagne-100-rc12-du-15-décembre-2026).

**État en RC11.** SP-16 et SP-17 disposent du plan manipulable, des mesures au toucher et de repères de reprise. Les cases vides restent des inconnues. SP-03 et SP-12 conservent leurs contrôles de raccord. SP-05 et SP-15 restent à vérifier à la table et sur le sol, notamment quand les poses sont bruitées. Sur les deux prises RC10, aucune ancienne zone n’a fourni de prédiction. La reconnaissance du lieu seule reste insuffisante. [Recette courte](DIAGNOSTIC.md#campagne-100-rc11-du-15-décembre-2026).

**État en RC10.** Les prises réelles de la RC9 comportent six recalages confirmés sans prédiction exploitable. SP-03, SP-12 et SP-16 bénéficient désormais des vues espacées, du contrôle après une pause et du rapprochement des anciennes zones à la consultation. SP-18 garde le calcul sur l’appareil. SP-04 distingue un glissement du curseur d’une calibration. SP-05 et SP-15 suivent les pertes de projection et la reprise à l’arrêt. Pour SP-20, séparer les propositions et les marches revérifiées dans chaque prise.

**Prochain contrôle sur téléphone.** Refaire la traversée de la table basse de SP-05 et SP-15, avec flexion et remontée pour SP-04. Comparer les retours sur le lieu avant et après un changement, puis le passage au pied du meuble en Libre. Distinguer une localisation refusée, une silhouette sans distance et un masque mal placé. [Campagne RC10](DIAGNOSTIC.md#campagne-100-rc10-du-14-décembre-2026) · [Plan initial](RELAIS_SPATIAL.md#ordre-de-réalisation).

| ID | Priorité et état | Dépendances | Travail recommandé | Critère de sortie |
|---|---|---|---|---|
| SP-01 | P0 · Réalisé sur banc | 02, 04 | Ajouter une carte privée par lieu, versionnée, avec toutes ses visites, surfaces et observations sources. Migrer les vues anciennes comme signatures non localisées. | Relance et migration sans perte. Une absence de mesure reste distincte d’un passage libre. L’oubli efface les dérivés. |
| SP-02 | P0 · Réalisé sur banc | RC8 | Relier la vue retenue à son exposition, sa génération, sa pose, sa calibration, son recadrage et ses incertitudes. | Une pose arrivée en retard rejoint uniquement la bonne vue. Une vue sans pose reste utilisable pour proposer un lieu. |
| SP-03 | P0 · Recalage à confirmer | 01, 02, 04 | Reconnaître une partie déjà parcourue de la pièce, vérifier la géométrie et corriger la dérive progressivement. | Réduire l’écart de retour sans saut, sans faux recalage sur des motifs répétés et sans déplacer l’ancre Fixe. |
| SP-04 | P0 · Flexion à confirmer | RC8 | Estimer séparément hauteur, translation et orientation. Contrôler les saturations et les désaccords entre géométrie et inertie. | Sur parcours de hauteur connue, réduire les erreurs en flexion et au retour, sans écraser un changement de hauteur réel. |
| SP-05 | P0 · Couverture partielle | RC8 | Expliquer les divergences relief–masque. Projeter les portions opaques confirmées en profondeur optique et contrôler leur validité au rendu. | Sur meuble annoté, mieux cacher puis révéler le corps et l’ombre. Préserver les trous et le cas où Moka passe devant. |
| SP-06 | P0 · Volumes à confirmer | 05, 07 | Partager une géométrie datée entre navigation, carte et rendu. Tester le volume balayé par le corps en tenant compte des hauteurs. | Détour devant un pied, passage seulement si gabarit et sol le permettent. L’immobilité en Fixe est conservée. |
| SP-07 | P0 · Plans partiels | 04 | Rapprocher les fragments coplanaires soutenus sous plusieurs angles, conserver contours et ouvertures. | Un plateau reste stable lors d’un tour. Deux étagères superposées restent distinctes. |
| SP-08 | P0 · Ouvertures partielles | 04, 07 | Déduire sols, parois, angles et ouvertures par jonctions, verticales et parallaxe. | Pas de remontée apparente sur un mur. Une porte ouverte reste franchissable si le passage est confirmé. |
| SP-09 | P0 · Associations partielles | 01, 06, 13 | Associer les observations à des volumes par parties, y compris sans classe connue, avec état de confiance. | Le même meuble vu de plusieurs côtés garde une identité compatible. Deux exemplaires voisins ne sont pas confondus. |
| SP-10 | P1 · Comparé sur PC | 15 | Comparer un modèle intérieur compact au modèle courant sur les catégories réellement utiles. | Mesurer confusions, distances utiles, retard, charge et gain d’occultation sur scènes réservées. Conserver un repli local. |
| SP-11 | P1 · Comparé sur PC | 04, 05 | Étudier une profondeur monoculaire basse résolution, recalée sur des appuis métriques indépendants. | Amélioration nette à l’échelle réelle et sur les bords. Refus des extrapolations incohérentes et retour immédiat au chemin local. |
| SP-12 | P1 · Réemploi à confirmer | 03, 09 | Rechercher les anciennes vues même après sélection manuelle. Réutiliser les surfaces validées et anticiper les parties invisibles avec des poids distincts. | Un lieu choisi ne vaut pas recalage. Une prédiction initiale est confrontée à une observation indépendante plus tard. |
| SP-13 | P1 · Classes partielles | 02 | Séparer structure, mobilier, parties mobiles, accessoires et présences dynamiques. Estimer la stabilité observée de chaque partie. | Un plaid retiré laisse le canapé identifiable. Une personne de passage ne devient pas un repère durable. |
| SP-14 | P1 · Accès partiels | 06, 09 | Distinguer pieds, assises, plateaux, dossiers et volumes libres. Évaluer les appuis et les accès séparément. | Autoriser un passage démontré, refuser une table trop basse et protéger les espaces entre deux pieds. |
| SP-15 | P1 · Instrumenté | RC8 | Corriger les compteurs d’obstacles, expliciter l’origine des surfaces et la cause d’absence d’un masque. | Les traces de la prise C expliquent un plateau présent, un compteur nul ou une attente en Libre. L’affichage reste lisible. |
| SP-16 | P1 · Plan unique et détails sur banc · recette ouverte | 01, 03 | Afficher un seul modèle 3D par pièce, hors caméra, avec toutes les visites, le relief, les repères et les incertitudes. | Aucune subdivision à choisir. Zoom, rotation, consultation des mesures encore à situer, ajustement et annulation sans modifier les observations. Aucune capture à son insu. |
| SP-17 | P1 · Débit et couverture locale · recette ouverte | 01, 08 | Calculer une couverture géométrique dans toute la pièce, selon les positions, les angles et la qualité, sans prétendre connaître la surface totale invisible. | Une rafale identique n’augmente pas la couverture. Localiser les prises à compléter sur le plan sans bloquer la visite. |
| SP-18 | P1 · Comparé en local | 02, 03, AP-SUITE-30 | Mesurer hors ligne le gain possible d’une consolidation différée et le comparer au correcteur de pose existant. | Coût et gain de bout en bout documentés. Aucune donnée de visite transférée dans le cadre actuel. Hors ligne inchangé. |
| SP-19 | P2 · Révisions partielles | 09, 12, 13 | Détecter déplacement, retrait, remplacement et transformation structurelle. Réviser les poids et versions localement. | L’ancien emplacement redevient libre après preuve. Une occultation temporaire ne supprime rien. Une rupture de pose ne réécrit pas le lieu. |
| SP-20 | P2 · Préférence à évaluer | 06, 12, 19 | Utiliser passages habituels, endroits familiers et curiosité pour la promenade. Garder la preuve actuelle prioritaire. | Sur une visite inédite, moins de détours et d’attentes inutiles sans nouvelles traversées, regard autonome, rayon respecté. |

**Rattachement aux tickets existants.** AP-SUITE-05, 08, 10 et 41 couvrent la carte et les lieux. AP-SUITE-09, 47 et 48 couvrent le masquage, les objets et le mobilier. AP-SUITE-20 à 23, 51 et 52 couvrent la promenade. AP-SUITE-29 à 31, 34 et 36 couvrent calcul, performance et diagnostic. Garder leurs critères lors des changements de statut. Inscrire la version, la preuve et les réserves propres au téléphone.

## Vingt priorités du 13 décembre

**Reprise demandée · [Cadrage](VERSION_1.md#reprise-du-13-décembre-2026) · [Journal](CONVERSATIONS.md#reprise-des-vingt-priorités) · [Référence RC5](ESSAIS_RC5.md)**

Les dix-huit tickets sélectionnés dans les [cinquante propositions](#suite-de-la-rc5) et les deux ajouts ci-dessous ont **la même priorité**. Les rubriques historiques P0 à P4 indiquent uniquement le classement d’origine. Les prérequis techniques déterminent l’ordre des essais.

Les vingt points sont intégrés à la [RC6 livrée le 13 décembre 2026](ESSAIS_RC6.md#livraison-du-13-décembre-2026). La colonne État distingue les [contrôles réalisés](ESSAIS_RC6.md#vérification-de-la-candidate-signée) de la [validation physique sur le téléphone](DIAGNOSTIC.md#quatre-prises-courtes-pour-le-redmi), qui reste à faire. La demande distincte de nettoyage du VPS a été exécutée le même jour. Aucun accès privé ne figure ici.

La [RC7](ESSAIS_RC7.md) reprend ces changements et approfondit le relief et les occultations sous charge ainsi que les trajets libres et l’anticipation des croisements (points 2, 3, 9 et 12). Elle ajoute un contrôle des changements de vitesse verticale et une évaluation indépendante du prédicteur. Les versions dans la colonne État indiquent la dernière intervention sur chaque groupe. La mention « à essayer » concerne le téléphone réel.

La [RC12](ESSAIS_RC12.md) approfondit les points 1, 2, 4 et 17 pour la consultation de la pièce. Les annotations de meubles restent des hypothèses. Les autres priorités gardent leur niveau de preuve antérieur.

La [RC11](ESSAIS_RC11.md) poursuit les points 1 à 4, 9, 11, 12, 16 et 17. Le plan, les arêtes retrouvées dans les vues et les surfaces de consultation restent privés. Contrôler la précision de la carte, les superpositions et les résultats des trajets qui parviennent après l’arrêt de la marche.

La [RC10](ESSAIS_RC10.md) relie les six prises suivantes aux vingt priorités. Les occultations et les raccords progressent sur les scènes de référence avec une hausse mesurée de certains masquages erronés. Les poids évoluent entre les lancements sur le téléphone. La qualité de l’apprentissage réellement appliqué et celle des trajets restent à vérifier par prise.

La [RC8](ESSAIS_RC8.md) reprend les points 1, 3, 17 et 18. Vérifier la réouverture de la même pièce enrichie avant, pendant et après une prise, le rattachement différé et la couverture de Moka derrière un meuble. Le [retour du 14 décembre](RETOUR_RC8.md) confirme la collecte continue pendant les prises. Les défauts de géométrie et d’occultation restent ouverts.

| Groupe | AP-SUITE | Dépendances et contrôle de reprise | État |
| --- | --- | --- | --- |
| Décor et lieux familiers | 05, 08, 10, 41, 47 | Vérifier les retours dans la pièce, les volumes, les obstacles, les catégories et l’oubli volontaire. | RC12 · plan unique, raccords et annulation sur banc, réemploi réel à vérifier |
| Intégration dans l’image | 09, 13, 14, 16 | Rejouer l’occultation partielle, la lumière changeante, l’appui et les expressions sans déplacer l’ancre. | RC10 · maintien à l’arrêt sur banc, bords et sol à vérifier |
| Autonomie | 20, 21, 22, 23, 48, 51, 52 | Utiliser la carte pour explorer, ralentir, contourner, interagir avec le mobilier ou attendre. Comparer à la prise RC5 en Libre. | RC10 · propositions et marches revérifiées distinguées |
| Calculs et apprentissage | 29, 30, 31 | Comparer les erreurs et le coût complet, réserver des séances à l’évaluation et vérifier la reprise hors ligne. | RC10 · progression des quatre compteurs observée en RC9, gains par prise à confirmer |
| Vie hors caméra | 49 | Retrouver l’activité et la progression du compagnon entre deux visites sans suivi caméra en arrière-plan. | RC6 · à essayer |

| ID ajouté | Objectif | État | Dépendances | Vérification |
| --- | --- | --- | --- | --- |
| AP-SUITE-51 | Bouton de réglage du rayon en Libre | RC6 · à essayer | 20, AP-V1-07 | Changer le rayon, vérifier la mémorisation et le retour progressif sans téléportation ni disparition. |
| AP-SUITE-52 | Dissocier orientation, regard et présence de l’utilisateur | RC6 · à essayer | 16, 20, 23 | Vérifier les initiatives quand on regarde Moka, le rappel, l’observation rapprochée et le verrou Fixe. |

## Suite de la RC5

**13 décembre 2026 · [Décision et retour du propriétaire](CONVERSATIONS.md#suite-de-la-rc5) · [Cadrage V1](VERSION_1.md) · [Tickets déjà livrés ou à vérifier](#première-version-android)**

Le propriétaire constate une nette amélioration par rapport à son essai précédent et demande de conserver cette liste pour la suite. Ce classement date de la pause. La sélection ultérieure figure [en tête du document](#vingt-priorités-du-13-décembre). Le périmètre de la version stable reste à arbitrer.

### Passage de relais

**Référence à préserver.** Android `1.0.0-rc.5` (23), [code de la candidate](https://github.com/goldaj/arpet/tree/83392941cdd3d2510c6658ad156ba2669af28397), [mesures de référence](audit/mesures-rc5.csv) et [protocole sur téléphone](DIAGNOSTIC.md#campagne-100-rc5-du-12-décembre-2026). Le retour positif est qualitatif. La précision sur le Redmi, notamment pendant une flexion et un tour complet, reste à mesurer.

Les trois axes recommandés regroupent les tickets ci-dessous.

1. **Comprendre la pièce en 3D pendant toute la session.** Relier les [repères mémorisés](MEMOIRE_LITE.md), les [contours et la parallaxe](SCENE_LITE.md) et la [carte locale](CARTE_LITE.md). Commencer par les points 01 à 08 et 10. La conservation entre deux lancements relève du point 41.
2. **Intégrer Moka dans l’image.** Vérifier en priorité les occultations, l’ombre de contact et l’éclairage sur la même scène (09, 13, 14).
3. **Rendre son comportement autonome crédible.** Utiliser les obstacles confirmés pour choisir un trajet, un détour ou une attente en Libre (20 à 24).

**Premier contrôle à la reprise.** Relire les [résultats de la RC5](ESSAIS_RC5.md) et comparer les deux jeux de mesures depuis la racine du dépôt. Cette commande lit les CSV existants hors ligne.

~~~sh
python -B tools/compare-room.py --base docs/audit/mesures-rc4.csv --read docs/audit/mesures-rc5.csv
~~~

- Sur 88 parcours synthétiques, le 95ᵉ percentile de l’erreur d’appui (p95) a diminué sur 55, stagné sur 25 et augmenté sur 8. Examiner les régressions du trajet 602 et de la variante bruitée du 183. Préserver le gain du tour 526. Comparer toute la trajectoire, y compris la taille apparente pendant la descente et la remontée.
- Garder [Lite](AR_LITE.md) prioritaire et utilisable hors ligne. En Fixe, la caméra se déplace tandis que la position et le cap de Moka restent verrouillés sauf placement volontaire. En Libre, le rayon choisi, initialement de 2 m, limite l’errance autonome. Moka reste visible au-delà si la caméra le cadre. Conserver son diamètre de référence de 48 cm.
- Le [recalage distant](RECALAGE_DISTANT.md) est déjà déployé et facultatif. Sur [sept trajets synthétiques avec le VPS réel](ESSAIS_RC5.md#comparaison-avec-le-vps-réel), aucun gain de p95. Mesurer l’effet des corrections réellement appliquées. Préserver les autres services. Aucun entraînement ni transfert supplémentaire de données n’est décidé ici.
- Pour chaque ticket repris, actualiser son état et rattacher les preuves datées au commit testé. Séparer résultats de synthèse, essais Android émulés et observation physique. Conserver films, journaux personnels et accès privés hors du dépôt public.

**Lecture des tableaux.** Parmi les 50 propositions de la RC5, 18 sont intégrées à la RC6 et 32 restent ouvertes. Les deux tickets ajoutés à la reprise figurent en tête. La mention « à essayer » indique une implémentation et des vérifications ciblées, avec recette sur téléphone encore ouverte. « À améliorer » désigne un acquis de la RC5 à approfondir, « À vérifier » une preuve à obtenir et « À étudier » une piste dont la faisabilité ou le périmètre reste à décider. Les numéros courts renvoient à `AP-SUITE-XX`. Les appuis et les critères de vérification sont proposés pour la reprise. Les tickets des campagnes précédentes gardent leurs propres statuts.

### P0 — Finaliser l’intégration au monde réel

| ID | Objectif | État | Appuis et dépendances | Vérification proposée |
| --- | --- | --- | --- | --- |
| AP-SUITE-01 | Réduire les glissements en Fixe | À améliorer | AP-V1-02, AP-V1-03 | Mesurer l’écart entre l’appui et un repère réel au repos et en mouvement. |
| AP-SUITE-02 | Affiner le déplacement de la caméra sur les trois axes | À améliorer | AP-LITE-010, AP-V1-02 | Comparer séparément les écarts latéral, vertical et en profondeur sur un trajet connu. |
| AP-SUITE-03 | Suivre l’approche et les changements de hauteur | À améliorer | 02, AP-LITE-012 | Contrôler l’appui et la taille apparente pendant l’approche, la flexion et la remontée. |
| AP-SUITE-04 | Fiabiliser les tours à 360° autour de Moka | À améliorer | 02, AP-LITE-013 | Mesurer la dérive en cours de tour et au retour dans les deux sens. |
| AP-SUITE-05 | Mémoriser et reconnaître le décor en session | RC8 · à essayer | AP-LITE-011 | Retrouver une zone sous un autre angle, même si seule une partie reste visible. |
| AP-SUITE-06 | Récupérer après une perte de repères | À améliorer | 05, AP-LITE-009 | Après flou ou masquage, retrouver l’appui sans saut ni nouveau placement. |
| AP-SUITE-07 | Automatiser la calibration de hauteur et de distance | À étudier | AP-V1-03, AP-V1-10 | Comparer les estimations à des mesures réelles, avec et sans feuille A4 facultative. |
| AP-SUITE-08 | Reconstruire la pièce en trois dimensions | RC8 · relief instable, SP-07 | 02, 05, AP-LITE-014 | Vérifier qu’un même volume observé de plusieurs côtés reste au même endroit. Contrôler le relief avec une reconnaissance lente. |
| AP-SUITE-09 | Occulter Moka derrière un meuble ou une personne | RC8 · défaut observé, SP-05 | 08, 10 | Masquer seulement la partie cachée, puis la révéler sans déplacer Moka. Vérifier les silhouettes reçues en retard. |
| AP-SUITE-10 | Mieux détecter les surfaces et obstacles | RC8 · obstacles incomplets, SP-06 | AP-LITE-014, AP-LITE-015 | Distinguer sol, parois et mobilier, y compris lorsqu’un obstacle disparaît. |

### P1 — Renforcer le réalisme visuel

| ID | Objectif | État | Appuis et dépendances | Vérification proposée |
| --- | --- | --- | --- | --- |
| AP-SUITE-11 | Affiner le modèle 3D de Moka | À améliorer | AP-V1-04, AP-R17 | Examiner silhouette, volume et appui de près et sous plusieurs angles. |
| AP-SUITE-12 | Améliorer l’aspect et la physique du pelage | À améliorer | 11, AP-R19 | Comparer relief et mouvement des mèches au repos et après une réception. |
| AP-SUITE-13 | Renforcer les ombres de contact au sol | RC6 · à essayer | AP-R17, AP-R20 | Vérifier que l’ombre suit l’appui, se détache au saut et se resserre à la réception. |
| AP-SUITE-14 | Adapter l’éclairage à la pièce | RC6 · à essayer | AP-R20 | Comparer ombre, pelage et reflets lorsque l’éclairage change. |
| AP-SUITE-15 | Fluidifier les animations et leurs transitions | À améliorer | AP-R21 | Enchaîner repos, marche, jeu et arrêt sans rupture de pose. |
| AP-SUITE-16 | Nuancer respiration et micro-expressions | RC6 · à essayer | 15, AP-R21 | Observer un repos prolongé sans cycle trop perceptible ni déplacement de l’appui. |
| AP-SUITE-17 | Rendre le regard et le suivi de l’utilisateur plus naturels | À améliorer | AP-V1-04, AP-R18 | Suivre une approche et un passage latéral sans modifier le cap en Fixe. |
| AP-SUITE-18 | Affiner la physique des déplacements, sauts et réceptions | À améliorer | 15, AP-V1-01 | Vérifier accélération, trajectoire et amortissement au retour au sol. |
| AP-SUITE-19 | Accorder le rendu à l’image de la caméra | À améliorer | 11, 14 | Comparer netteté, contraste et bruit du pelage au décor en lumière forte et faible. |

### P1 — Donner davantage de vie au compagnon

| ID | Objectif | État | Appuis et dépendances | Vérification proposée |
| --- | --- | --- | --- | --- |
| AP-SUITE-20 | Améliorer les déplacements autonomes en Libre | RC7 · à essayer | AP-V1-01, AP-LITE-016 | Distinguer une approche de l’objectif d’un déplacement du marcheur. |
| AP-SUITE-21 | Exploiter la topographie mémorisée | RC6 · à essayer | 10, AP-LITE-015 | Contourner un obstacle déjà vu et permettre le passage après confirmation de son retrait. |
| AP-SUITE-22 | Anticiper les collisions | RC7 · à essayer | 20, 21 | Ralentir, contourner ou attendre sans traversée ni téléportation. |
| AP-SUITE-23 | Développer la curiosité pour l’environnement | RC6 · à essayer | 21, 22 | Observer une exploration variée qui respecte les limites du mode Libre. |
| AP-SUITE-24 | Enrichir les réactions aux mouvements de l’utilisateur | À améliorer | 20, AP-V1-05 | Distinguer passage, rapprochement et immobilité sans fuite systématique. |
| AP-SUITE-25 | Faire évoluer les humeurs et la personnalité | À étudier | 28, AP-V1-06 | Comparer des historiques différents et observer des réactions cohérentes sans pénaliser l’absence. |
| AP-SUITE-26 | Varier les interactions et les comportements spontanés | À améliorer | AP-V1-05 | Alterner initiatives et réponses aux gestes en laissant la priorité aux commandes. |
| AP-SUITE-27 | Ajouter des réactions sonores | À étudier | 26 | Vérifier la synchronisation avec les gestes et la possibilité de rester silencieux. |
| AP-SUITE-28 | Développer la mémoire des interactions | À étudier | AP-V1-06 | Retrouver après relance une préférence issue de gestes passés et vérifier son effet. |

### P2 — Exploiter le VPS et optimiser les performances

| ID | Objectif | État | Appuis et dépendances | Vérification proposée |
| --- | --- | --- | --- | --- |
| AP-SUITE-29 | Améliorer le correcteur distant en temps réel | RC6 · à essayer | AP-V1-09 | Comparer l’appui avec et sans aide sur les mêmes trajets, en tenant compte du retard. |
| AP-SUITE-30 | Déporter certains calculs lourds si le gain est démontré | RC6 · à essayer | 29, 34 | Mesurer le gain net après transport et vérifier la continuité hors ligne. |
| AP-SUITE-31 | Entraîner un modèle prédictif à partir des sessions | RC6 · à essayer | 36, données autorisées | Définir les données utilisables et évaluer le modèle sur des sessions distinctes de l’entraînement. |
| AP-SUITE-32 | Évaluer une petite IA locale de perception spatiale | À étudier | AP-V1-02, 34 | Comparer précision, délai, mémoire et énergie au suivi actuel sur le Redmi. |
| AP-SUITE-33 | Réduire la consommation de batterie | À améliorer | AP-R22 | Comparer la décharge à luminosité, durée et parcours identiques. |
| AP-SUITE-34 | Limiter la chauffe et les ralentissements | À améliorer | AP-R22 | Suivre température, cadence et retard du suivi sur une session prolongée. |
| AP-SUITE-35 | Optimiser les calculs pendant la capture vidéo | À améliorer | 34, AP-APP-002 | Rejouer le même trajet avec et sans capture et comparer retards, pertes et dérive. |
| AP-SUITE-36 | Automatiser l’analyse des essais | À améliorer | AP-APP-002, AP-R25 | Produire par version un bilan reproductible des écarts et signaler les données manquantes. |

### P3 — Finaliser l’expérience utilisateur

| ID | Objectif | État | Appuis et dépendances | Vérification proposée |
| --- | --- | --- | --- | --- |
| AP-SUITE-37 | Peaufiner l’interface et l’ergonomie | À améliorer | AP-V1-07 | Vérifier la lisibilité et l’accès aux commandes sur petit écran avec texte agrandi. |
| AP-SUITE-38 | Simplifier la première utilisation | À améliorer | 37, AP-V1-03 | Observer une première installation jusqu’au placement de Moka sans aide extérieure. |
| AP-SUITE-39 | Finaliser le transfert automatique des vidéos et journaux | À vérifier | AP-APP-005, AP-V1-07 | Après accord, vérifier la présence des deux fichiers sur Drive après plusieurs prises et une coupure. |
| AP-SUITE-40 | Mieux conserver le vécu de Moka entre les sessions | À améliorer | AP-V1-06 | Retrouver profil, préférences et progression après fermeture et mise à jour. |
| AP-SUITE-41 | Mémoriser les pièces et endroits familiers entre les sessions | RC8 · vues conservées, recalage ouvert | 05, 08 | Distinguer deux pièces semblables après relance et définir la conservation et l’effacement des repères. |
| AP-SUITE-42 | Enrichir la personnalisation du compagnon | À étudier | 40 | Vérifier que les choix proposés sont réversibles et retrouvés au prochain lancement. |
| AP-SUITE-43 | Développer les activités et les jeux | À améliorer | 26, AP-V1-05 | Tester lancement, interruption et retour au calme en respectant le mode choisi. |
| AP-SUITE-44 | Tester les longues sessions, interruptions et reprises | À vérifier | AP-R16, 34, 35 | Vérifier caméra, ancrage, enregistrement et profil après interruption et retour. |
| AP-SUITE-45 | Préparer la version 1.0 stable | À vérifier | AP-V1-08, AP-R26, 44 | Fixer le périmètre retenu, vérifier la mise à jour signée et consigner la recette physique et les limites. |

### P4 — Évolutions ultérieures

| ID | Objectif | État | Appuis et dépendances | Vérification proposée |
| --- | --- | --- | --- | --- |
| AP-SUITE-46 | Exploiter ARCore et Depth sur un téléphone compatible | À étudier | AP-R15, appareil réel | Comparer placement, profondeur et occultations à Lite sur les mêmes scènes. |
| AP-SUITE-47 | Reconnaître les objets du quotidien | RC8 · détections partielles, SP-10 | 08, 10 | Évaluer les catégories reconnues et les confusions sous différents angles. |
| AP-SUITE-48 | Permettre à Moka d’utiliser le mobilier réel | RC6 · à essayer | 22, 47 | Vérifier qu’un support utilisable est distingué d’un obstacle ou d’une zone incertaine. |
| AP-SUITE-49 | Faire évoluer Moka en dehors des sessions caméra | RC6 · à essayer | 40, cadrage hors caméra | Définir ce qui évolue entre deux visites et vérifier l’effet au retour. |
| AP-SUITE-50 | Explorer les interactions entre plusieurs compagnons et utilisateurs | À étudier | [Vision](CONCEPTION.md) | Décrire un scénario partagé et vérifier la cohérence des positions et des interactions pour chacun. |

## Première version Android

**12 décembre 2026 · [Périmètre V1](VERSION_1.md) · [Preuves de la RC5](ESSAIS_RC5.md) · [Preuves de la RC4](ESSAIS_RC4.md) · [Preuves de la RC3](ESSAIS_RC3.md) · [Essais V1](ESSAIS_V1.md) · [Journal](CONVERSATIONS.md)**

| ID | Priorité | Dépendances | Problème et solution | Résultat et vérification restante |
| --- | --- | --- | --- | --- |
| AP-V1-01 | P0 | AP-LITE-012, 016 | Approche en Libre interprétée comme intrusion. Distinguer pieds, main et objectif, permettre un examen rapproché et conserver une sortie si le marcheur traverse la position. | **Corrigé et rejoué**. Sur l’extrait d’approche, le trajet autonome passe de 84 à 0 cm à caméra enregistrée identique. Vérifier la réaction en Libre sur Redmi. |
| AP-V1-02 | P0 | AP-LITE-010 à 014 | Le suivi lent perd la parallaxe et dérive en hauteur. Suivre la scène entre deux recherches complètes et contrôler l’échelle. | **Implémenté et mesuré**. Lecture anticipée, mouvements rapides, joints, mémoire du sol, relais inertiel, correction du balayage et [contrôle du pivot](ESSAIS_RC3.md#extrapolation-pendant-le-pivot). [Mesures devant le mobilier](ESSAIS_RC4.md#suivi-habituel-en-présence-de-mobilier), [parallaxe, direction et flexion en diagonale](ESSAIS_RC5.md). Vérifier glissement physique, échelle, cadence et chauffe. |
| AP-V1-03 | P0 | AP-R07, 12, 14, 16 | Rendre le placement, le retour au point fixe et la calibration accessibles et fiables. | **Implémenté et testé**. Réglage initial mémorisé, Fixe par défaut, placement explicite, [référence corrigée](ESSAIS_RC3.md#apprendre-à-partir-de-la-bonne-pose), appui A4 facultatif et reprise. Mise à jour Android émulée. Vérifier la distance réelle au premier appui. |
| AP-V1-04 | P1 | AP-R17 à 21 | Améliorer le contact, l’éclairage, les mouvements et le regard en vue proche. | **Implémenté et testé**. Regard, paupières, ombre de contact, lumière et coût adaptatif du pelage. Géométrie et transitions vérifiées sur PC. Avis sur téléphone attendu. |
| AP-V1-05 | P1 | AP-V1-01 | Proposer des interactions volontaires, des commandes et du jeu sans déplacement imposé en Fixe. | **Implémenté et testé**. Câlin, sieste, réveil, rappel en Libre, trois étoiles et danse. Position et cap fixes pendant les gestes. Essais de détour et d’attente sur obstacles simulés. |
| AP-V1-06 | P1 | AP-V1-05 | Donner au compagnon un nom et un vécu local sans obligation d’entretien. | **Implémenté et testé**. Crayon, nom, progression locale et conservation entre relances. Sauvegarde Android exclue. Les journaux n’exportent pas le nom. |
| AP-V1-07 | P1 | AP-V1-03 à 06, AP-APP-003 à 005 | Réunir la première utilisation, l’écran compagnon, la caméra, le profil et les outils avancés. | **Implémenté et testé**. Accueil illustré, accès aux trois modes selon compatibilité, petite largeur et police à 140 %, vue dégagée, carte déplaçable, capture et [copie groupée vérifiée en ZIP](ESSAIS_RC5.md#contrôles-android-et-livraison). Essai du paquet sur Redmi et ARCore matériel encore ouverts. |
| AP-V1-08 | P0 | AP-V1-01 à 07 et 09, AP-R22 à 26 | Assembler et livrer la V1 Android. Préserver la mise à jour, les essais reproductibles et les preuves de chaque version. | **Candidate privée remise**. 1.0.0-rc.5, code 23, mise à jour signée vérifiée en émulation et sur le fichier privé. [Code et contrôles](ESSAIS_RC5.md#contrôles-android-et-livraison). Recette physique ouverte. |
| AP-V1-09 | P0 | AP-LITE-017, AP-V1-02 | Activer maintenant l’assistance distante sur le réseau privé. Recalculer une fenêtre de mesures, puis reporter au présent une correction datée. | **Déployé et testé**. Service dédié, correction datée, prise en compte du bruit et du délai, test depuis l’accueil et reprise après coupure. [Essais de rupture](ESSAIS_V1.md#calcul-sur-le-serveur-et-retard) et [sept trajets avec le service réel](ESSAIS_RC5.md#comparaison-avec-le-vps-réel). Aucun gain de p95 sur ces sept trajets. Effet sur téléphone à établir. |
| AP-V1-10 | P1 | AP-V1-02, 03 et 07 | Donner une mesure physique facultative au mode Fixe sur sol peu texturé. Utiliser une feuille A4 contrastée après activation explicite. | **Implémenté et testé sur scènes calculées**. Quatre côtés, trois confirmations, hauteur, reprise et sortie volontaire. [Tests des formes, des tours et des flexions](ESSAIS_RC4.md#résultats-avec-feuille). Viseur et annulation vérifiés sur Android émulé. Attente du téléphone pour la précision et la cadence. |

Les tickets antérieurs restent consultables. Leurs priorités d’époque concernent les campagnes citées.

## Backlog prioritaire de reprise du POC

**12 décembre 2026 · [Audit, preuves et protocole](audit/README.md) · [Journal](CONVERSATIONS.md)**

**Priorité actuelle sur Redmi**. Commencer par les parcours A, B et C en Lite Fixe, puis D en Libre. Vérifier les reprises Android en E. Réserver la validation ARCore au téléphone compatible et traiter l’endurance ainsi que l’avis artistique en F.

Les 28 tickets AP-R détaillent les travaux sur les parents existants. Cette section donne l’ordre de reprise courant à périmètre inchangé. Les 33 AP-POC historiques, AP-LITE-001 à 009 et AP-APP-001 gardent leurs identifiants, statuts et critères. Les parents reportés restent reportés. Les priorités de reprise mesurent l’impact des défauts actuels. Elles ne rouvrent pas les décisions artistiques ou fonctionnelles.

**Priorité Lite 0.9.7 du 12 décembre 2026** · [Essai en Libre et critères de reprise](ESSAIS_097.md). Vérifier sur le Redmi la vue Tout et la présence des deux fichiers dans Drive (AP-APP-003 et 005). Mesurer hauteur et appui (AP-LITE-012), puis sortie de marge et rattrapage (015 et 016). La piste distante AP-LITE-017 a ensuite été intégrée en AP-V1-09.

**Campagne Lite 0.9.6 du 12 décembre 2026** · AP-LITE-016 et AP-APP-005. Retrouver le compagnon hors champ, améliorer le premier placement en marche, identifier les prises par version et simplifier leur dépôt volontaire.

**Campagne Lite 0.9.5 du 12 décembre 2026** · [Mémoire des obstacles en Libre et reprise de caméra](CARTE_LITE.md). AP-LITE-015 traite les obstacles hors champ. La correction des à-coups reste suivie dans AP-LITE-013 et la confirmation de pose par arêtes dans AP-LITE-014.

**Campagne Lite 0.9.4 du 12 décembre 2026** · [Contours de la pièce, parallaxe et retours sur une vue connue](SCENE_LITE.md). AP-LITE-014 étend les observations au-delà du sol sur le téléphone existant. Mesurer aussi la fluidité et la dérive au retour.

**Campagne Lite 0.9.3 du 12 décembre 2026** · [Tour complet, déplacement latéral et reprise après rejet](ORBITE_LITE.md). AP-LITE-013 traite le glissement encore signalé sur 0.9.2. Contrôler le virage pendant le trajet et à l’arrêt avec le même appui au sol.

**Campagne Lite 0.9.2 du 12 décembre 2026** · [Descente, approche et remontée](HAUTEUR_LITE.md). AP-LITE-012 répond à l’échec de la 0.9.1 sur les grandes variations de hauteur. Contrôler l’appui et la taille au point bas, pendant le mouvement et au retour. Validation physique ouverte.

**Campagne Lite 0.9.1 du 12 décembre 2026** · [Premier essai réel de la 0.9.0, mémoire et protocole de retour](MEMOIRE_LITE.md). Amélioration perçue, dérive physique encore ouverte. AP-LITE-011 traite les pertes de référence et le retour dans une zone connue. AP-R26 reste à valider sur téléphone.

**Retour sur 0.8 et campagne 0.9 du 12 décembre 2026** · Le placement reste perçu comme collé à l’écran sur téléphone. La recette physique du mode Fixe a échoué pour ce parcours. Les [mesures comparatives et la procédure de capture](DIAGNOSTIC.md) concernent le [code 93c415c](https://github.com/goldaj/arpet/commit/93c415cf98f9ca6aec14ce249f333faa363c122a). Les compléments AP-LITE-010, AP-APP-002 et AP-APP-003 détaillent la correction et les outils de diagnostic.

**Première reprise du 12 décembre 2026** · [5af4309](https://github.com/goldaj/arpet/commit/5af4309fc282a76b23b0ce60415900b3b11c3885) · [Tests comparatifs, limites et décision](REPRISE.md). Les lignes conservent les constats et critères initiaux de l’audit. Les statuts « En validation » indiquent une correction intégrée avec la preuve disponible et le contrôle restant. La recette physique demeure ouverte. Les preuves datées et le commit ci-dessus s’appliquent à toutes les lignes. Les références P, L et A désignent AP-POC, AP-LITE et AP-APP. Après le point médian, les nombres renvoient aux AP-R préalables. Voir les [parcours A à F](audit/README.md#recette-sur-appareil).

### P0 — Stabiliser la présence et supprimer les sauts

| Ticket | Priorité | Sujet | Constat et piste | Critère de sortie proposé | Parents · dépendances de reprise | État au 12 décembre · preuve et suite |
| --- | --- | --- | --- | --- | --- | --- |
| AP-R01 | P0 | Lite · identifier chaque saut | L’indication « Ancre 0 cm » peut accompagner une dérive visible. Séparer position et cap du pet, caméra brute et corrigée, hauteur, propriétaire, âge image/pose, référence, session et motif de masque ou déplacement. | Sur les parcours A à D, attribuer chaque rupture à un événement ou la noter inexpliquée. Mesurer aussi l’écart au repère physique. Mesures locales sans image ni position géographique. Vidéo sur demande distincte. | L006/009, P027 · départ | **En validation** · Journal, vidéo et tracés recoupables. Écart physique à relever. |
| AP-R02 | P0 | Lite · supprimer les rafales de pas | Le repli accéléromètre peut appliquer deux pas en 220 ms. Rejouer les événements à leur date, déduire ce que la vision a déjà mesuré, borner la pose résultante et écarter les rattrapages périmés. | Rejouer les deux pics, des arrivées groupées, le capteur matériel et des gestes assis. Aucun franchissement artificiel de l’ancre, pas de double comptage, marche continue préservée. | L002/006/009 · 01 | **En validation** · Pics et pas groupés rejoués. Vérifier la cadence réelle. |
| AP-R03 | P0 | Lite · reculer et tourner autour | Le cap des pas est déduit de l’orientation du téléphone. Donner priorité à la translation visuelle fiable, estimer la direction sur plusieurs observations et réduire la part de déplacement non observable en repli. | À visée constante, distinguer avant, arrière et côtés quand ils sont observables. En perte, garder la caméra active et l’ancre fixe, sans projection systématique vers le pet. Tester les deux sens de rotation. | L002/007/009 · 02, 04 | **En validation** · Approche et orbite sur sols synthétiques peu contrastés. Repli à mesurer. |
| AP-R04 | P0 | Lite · associer image et pose | Une correction peut être dite fraîche 2,7 s après la capture. Vérifier les horloges Camera2, interpoler les orientations qui encadrent l’image, dater la confiance à la capture et réduire progressivement le poids d’un résultat ancien ou incohérent. | Injecter retard, trames répétées, horloges non comparables et arrêt du capteur. Aucun résultat périmé n’est annoncé fiable. Aucun décalage accumulé ne se libère d’un coup. | L006/009 · 01 | **En validation** · Horloges et faible avance du flux testées, pilote réel à vérifier. |
| AP-R05 | P0 | Lite · garder le sol entre deux images espacées | À mouvement égal, doubler l’intervalle fait perdre presque tout le tour synthétique. Essayer une recherche grossière puis fine, prédire la zone depuis le dernier mouvement fiable, répartir les points et adapter le coût au temps disponible. | Améliorer les parcours à 300 et 450 ms, en approche et sous faible contraste, sans régresser à 150 ms ni accepter un faux sol uniforme ou répétitif. Publier pertes consécutives, erreur et coût sur Redmi. | L003/007/008, P026 · 04 | **En validation** · Sol satiné simulé, 29/29 et 44/45. Coût Redmi inconnu. |
| AP-R06 | P0 | Lite · retrouver une vue déjà connue | Une référence conservée peut ne jamais être retentée. Au redémarrage, une image de référence peut aussi survivre sans sa pose. Explorer les vues par roulement, garder l’origine, diversifier les angles et valider ensemble image et pose par génération de flux. | Retrouver la deuxième des quatre vues, reprendre après occultation et interruption du premier calcul. Aucune référence orpheline, aucun changement d’origine ou de pet lors de la reprise. | L007/008/009 · 04 | **En validation** · Reprise locale après 33° et retour à l’origine contrôlés. Occultation réelle à tester. |
| AP-R07 | P0 | Lite Fixe · verrouiller aussi le cap | Le rendu tourne le corps entier vers le propriétaire. Mémoriser le cap monde au verrouillage ou au placement et dissocier le regard. Garder respiration et clignement. | Depuis la même pose du pet, observer face, deux profils et dos en faisant le tour. Position et cap invariants, perspective et taille apparente cohérentes. Libre repart de cet emplacement. | L005/008, P016/019 · départ | **En validation** · Point et cap conservés en test. Tour sur sol réel attendu. |
| AP-R08 | P0 | Libre · prévenir les disparitions de proximité | La caméra sert de centre du propriétaire. Un mouvement de main peut déclencher une fuite. Sous 90 cm, le retrait peut être entièrement masqué. Stabiliser le centre de marche, anticiper le retrait et limiter le masque au chevauchement réellement inévitable. | Bras seul sans fuite ni rattrapage. En approche réelle, retrait continu sans traversée. Distinguer et mesurer les masquages résiduels. Aucun masque dû aux 2 m, à la seule perte visuelle Lite ou à la proximité en Fixe. | L005/009, P020/022 · 02, 03 | **En validation** · Retrait anticipé testé. Chevauchement forcé encore masqué brièvement. |
| AP-R09 | P0 | Lite · empêcher les obstacles fantômes | Le calcul peut mélanger hauteur nominale et pose corrigée. Reprojeter les deux observations dans un même repère, qualifier la parallaxe et la cohérence temporelle, réévaluer les zones après correction ou expiration. | Rejouer la hausse de 20 %, une chaise, un fond mobile et une occultation. Le passage libre de la sonde reste libre, la barrière crédible bloque. Aucune observation ne déplace l’ancre. | L004, P020 · 04, 06 | **En validation** · Hauteurs et passage libre testés. Mobilier à éprouver. |
| AP-R10 | P0 | Libre · contourner à toutes les cadences | Le prochain incrément décide trop tard du détour. L’anticipation dépend aussi des 8 mm par image. Utiliser une vitesse sur une durée, un horizon en mètres, tester les tangentes admissibles et stabiliser le côté choisi. | À 15, 30, 60 et 90 Hz, contourner la barrière de la sonde et revenir dans la zone, sans couper les marges. Si le passage est fermé, attendre sans saut sur place puis repartir. Vérifier aussi la marche lente. | L004, P019/020 · 08, 09 | **En validation** · Détour et mur fermé testés. Vérifier les obstacles réels. |
| AP-R11 | P0 | Commun · terminer les rebonds | Un obstacle soudain ou une trame répétée peut supprimer 15 à 16 cm de hauteur d’un coup. Séparer freinage horizontal et réception, planifier une fin de saut au sol, conserver la phase sur une image dupliquée. | Le doublon temporel ne change aucune pose en vol. L’obstacle stoppe la progression, la descente reste continue. Rejouer les 74 arrêts et l’entrée en Fixe en plein saut, sans chute instantanée ni glissade. | P017/019/020, L004 · départ | **En validation** · 74 arrêts rejoués. Réception à apprécier sur appareil. |
| AP-R12 | P0 | Lite · éviter tout replacement involontaire | Chaque reprise Lite efface le placement et redemande le centre en Fixe. Un toucher sans image peut être projeté plus tard sur une autre vue. Distinguer pause, redémarrage de flux et lancement. Lier le geste à sa vue et rendre caduque une commande devenue ambiguë. | Tester permission, pause courte, surface recréée, flux figé puis rotation, 20 touches et passage Libre. Seul un placement explicite valide change le point en Fixe dans une session. Signaler une nouvelle session. | L005/008/009, P023 · 01, 06 | **En validation** · Touches périmées rejetées et reprise émulée. Tester le pilote. |
| AP-R13 | P0 | ARCore · éviter le tirage d’une nouvelle position | Perte définitive de l’ancre ou reprise après délai peuvent réinitialiser le pet. Distinguer perte temporaire, transfert et rupture. Transformer la pose quand les deux repères sont reliés. Sinon suspendre, signaler la rupture et reprendre sans saut visible. | Sur Pixel, éprouver pause, arrêt de suivi, plan fusionné, trou de sol et transfert au-delà de 4 m. Conserver pose, cap, destination et phase lors du transfert. Aucun tirage aléatoire visible à la reprise. | P008/011/012/022 · départ | **En validation** · Continuité vérifiée en JVM. Essai ARCore requis. |

### P1 — Rendre le POC crédible et vérifiable

| Ticket | Priorité | Sujet | Constat et piste | Critère de sortie proposé | Parents · dépendances de reprise | État au 12 décembre · preuve et suite |
| --- | --- | --- | --- | --- | --- | --- |
| AP-R14 | P1 | Lite · étalonner le placement | Première focale déclarée, cadrage estimé et hauteur manuelle peuvent fausser les rayons. Comparer focale active, recadrage effectif et matrice de texture. Utiliser les paramètres disponibles et signaler une approximation. | Placer au centre et aux quatre bords, vérifier distance connue, parallaxe, taille, hausse et retour. Distinguer une erreur de calibration d’une perte de repères. | L001/007/008 · 01 | **En validation** · Champ variable et recadrage testés. Échelle réelle à mesurer. |
| AP-R15 | P1 | ARCore · choisir un sol stable et visible | Une table peut mieux correspondre au score que le sol. Le moteur tire ensuite une position au hasard. Privilégier un plan bas, étendu et stable, puis utiliser le point cadré validé et vérifier toute l’empreinte au niveau du plan. | Sol et table ensemble, bord, surfaces fragmentées et changement de niveau. Apparition cadrée au point choisi, aucun appui dans le vide, attente si doute. | P009/012 · 13 | **En validation** · Empreinte et sol virtuel testés. Essai table et sol sur Pixel requis. |
| AP-R16 | P1 | Android · fiabiliser caméra et changements de mode | Le contrôle de flux Lite dépend du rendu GL. Une panne de lecture peut désactiver la vision durablement. Séparer réception, rendu et analyse, réessayer la seule étape défaillante de façon bornée et libérer ARCore hors du fil d’interface après pause. | Simuler retard GL, perte de surface et caméra occupée. Vérifier récupération, budget de relances, arrêt au départ du mode et ouverture répétée des trois modes sans gel ni double session. | A001, L009, P007 · 06, 12 | **En validation** · Flux et retours émulés en partie. Caméra occupée et ARCore à tester. |
| AP-R17 | P1 | Modèle · asseoir la fourrure au sol | Le pelage neutre flotte de 23 à 26 mm. Calculer l’appui sur l’enveloppe réelle par niveau et déformation. Associer une zone tassée à l’ombre de contact et respecter les 48 cm nominaux. | Contrôler le sommet le plus bas et la zone d’appui de profil pour les trois qualités, respiration, réception et deux repos. Aucun vide ou enfoncement sensible, échelle comparée à un objet connu. | P014/015/021 · départ | **En validation** · Appui géométrique testé. Taille réelle à comparer. |
| AP-R18 | P1 | Yeux · conserver le volume à la fermeture | Globes saillants et aplatis en disques. Réduire la saillie, rapprocher iris et pupille de la surface, masquer progressivement avec une paupière ou un cache et faire suivre le reflet. | Vérifier face, profil et trois quarts à pleine ouverture, mi-course, fermeture et repos profond. Aucun disque détaché, iris traversant ou reflet coupé net. | P014/016/018 · départ | **En validation** · Planche de face et de profil. Avis artistique attendu. |
| AP-R19 | P1 | Pelage · donner du relief à l’anthracite | En Léger, pointes éparses sur un centre sombre presque uni. Travailler le sens des mèches, les petites touffes, la densité apparente, les extrémités et les nuances du sous-poil à coût comparable. | Comparer les trois niveaux en mouvement, de près et à 2 m, sur fond clair et sombre. Silhouette douce et stable, volume lisible de dos, sans scintillement gênant ni dégradation du suivi. | P014/015/021/026 · 17 | **En validation** · Trois qualités comparées. Scintillement réel à vérifier. |
| AP-R20 | P1 | Rendu · relier lumière, yeux et ombre | Les reflets utilisent des directions constantes et l’ombre varie surtout en opacité. Calculer le reflet selon la vue, adoucir les variations de luminance et dissocier noyau de contact et pénombre au décollage. | Tour complet et rebonds en intérieur et extérieur. Reflet plausible de côté, ombre ancrée et progressive, pelage lisible sans pompage d’exposition ni nouveau capteur. | P015/021 · 17, 18 | **En validation** · Ombre et regard vérifiés sur PC. Éclairage réel à éprouver. |
| AP-R21 | P1 | Animation · adoucir les changements d’état | Changement instantané de cap, deux repos sans transition, respiration uniforme, clignement périodique. Interpoler le cap en Libre, répartir compression et détente, varier les intervalles en gardant les six intentions. | Revoir une séquence autonome à caméra indépendante. Pas de demi-tour instantané, de changement de volume brutal ni de glissement. Rattrapage prioritaire même à la sortie du repos. | P016/017/018/019 · 07, 11 | **En validation** · Temps et cap rejoués. Naturel des transitions à apprécier. |
| AP-R22 | P1 | Téléphone · protéger le temps de suivi | Lecture GPU synchrone, conversion sur le fil GL et calculs de correspondance concurrencent l’affichage. Chronométrer séparément, réutiliser les tampons, tester le transfert des maillages en mémoire GPU et adapter le coût selon les mesures. | Sur Redmi à froid et à chaud, comparer âge des poses, pertes, temps médians et p95, mémoire, chauffe et cadence des images distinctes. Ne retenir un gain graphique que si la continuité tient. | P026, L009 · 01, 05 | **En validation** · Tampons et mesures intégrés. Chauffe et temps sur Redmi à mesurer. |
| AP-R23 | P1 | Interface · expliquer la perte sans couvrir le sol | Le hors-champ vertical est indiqué à gauche ou à droite. Proximité et défaut de sol sont confondus en ARCore. Distinguer causes, indiquer l’action utile et compacter les panneaux de test. | Tester quatre bords, arrière, blocage, vision faible, proximité et lecture sur petit écran avec grande police. Le besoin de relance doit correspondre à une panne réelle. | A001, P025, L009 · 01, 08 | **En validation** · Directions testées et panneaux repliables. Lisibilité à confirmer. |
| AP-R24 | P1 | Android · vérifier permissions et localisation | Un abonnement inactif peut être marqué actif et une mesure réseau appelée GPS. Distinguer refus, source, désactivation et fraîcheur, proposer une issue au refus durable. Garder la localisation hors de la pose. | Vérifier menu, caméra seule, pas refusés, GPS approximatif, désactivé puis rétabli, changement Wi-Fi/mobile et coupure réseau. Ni GPS dans Lite, ni accès avant choix, ni coordonnées publiées. | A001, P007/010/011/024 · départ | **En validation** · Permissions et diagnostic révisés. Matrice réelle incomplète. |
| AP-R25 | P1 | Tests · couvrir la chaîne réellement livrée | Plusieurs tests portent sur des correcteurs historiques ou une référence épinglée hors du parcours courant. Extraire une boucle rejouable, intégrer les cas de l’audit au fil des corrections et ajouter des essais de lancement et de reprise. | Démontrer l’échec avant correction et la réussite après. Inclure dérive, faux positifs, rotation du repère, trames doublées, permissions, menus et retour du flux. Conserver lint, APK et signature. | P027/028, A001 · 01 puis chaque correctif | **En validation** · Parallaxe en CI, capture et journaux contrôlés en émulation. Appareil à vérifier. |
| AP-R26 | P1 | Recette · décider sur des preuves distinctes | La réussite sur téléphone reste ouverte. Comparer la base à chaque candidat sur le même trajet, d’abord sur le téléphone existant, puis séparément sur Pixel avec ARCore. | Renseigner les protocoles A à F, les cinq critères du POC, les échecs et les limites. Marche réelle de dix minutes, contrôle intérieur et extérieur, appréciation artistique du propriétaire et décision documentée. | P001/004/028/029/030 · relevé initial dès 01, décision après 01–25 | **À reprendre sur appareil** · Échec de présence perçu sur 0.8. Vidéo et journal 0.9.0 analysés, amélioration perçue mais glissement résiduel. Sur 0.9.1, retour observé mais glissement pendant les flexions. Sur 0.9.2, glissement toujours présent en virage. Sur 0.9.3, progrès perçu encore insuffisant et contours absents. La prise 0.9.4 montre des reprises brusques après perte et un suivi des arêtes. Deux marches en 0.9.4 ont surtout montré un compagnon hors champ. La vidéo intérieure en 0.9.5 est en Fixe, avec retour de glissement possible. L’essai de 0.9.6 est en Libre avec sorties de champ, carte absente de Tout et deux remontées incertaines. Refaire A à C en 0.9.7, tester les détours en Libre et compléter D à F. |

### P2 — Faciliter les prochaines itérations

| Ticket | Priorité | Sujet | Constat et piste | Critère de sortie proposé | Parents · dépendances de reprise | État au 12 décembre · preuve et suite |
| --- | --- | --- | --- | --- | --- | --- |
| AP-R27 | P2 | Simulation · rendre les comparaisons fidèles | La vue rapprochée suit le cap, les aperçus ignorent les transitions et une avance peut modifier le monde caché. Isoler les commandes, réinitialiser la graine et rejouer à caméra indépendante. | Deux réinitialisations produisent le même parcours. Perte du sol, aperçu et avance n’altèrent pas silencieusement le scénario autonome. Comparer au moins une vraie transition avec l’aperçu. | P033 · 21 | **Vérifié localement** · Parcours reproductible, contrôles isolés et vue indépendante vérifiés. |
| AP-R28 | P2 | Maintenance · limiter les confusions de version | Anciens APK, modes et chemins de calcul restent présents dans les notices et les tests. Identifier explicitement l’historique, référencer une procédure actuelle et isoler les correcteurs inutilisés après couverture. | Depuis le README, trouver sans ambiguïté la branche, le seul APK, ses trois modes et les tests qui exercent le code actif. Conserver les décisions et les preuves antérieures. | A001, P028/033 · 25 | **Vérifié localement** · Entrée unique, outils de test et archives distingués. |

---

**Version initiale : 9 décembre 2026. 33 tickets historisés : 31 actifs (11 P0, 17 P1, 3 P2), 2 reportés hors POC.**

Proposition PO évolutive fondée sur le [cadrage du POC](POC.md) et la [vision produit](CONCEPTION.md). Les statuts figurent dans l'index. Le propriétaire autorise le développement avant réception du Pixel 8a, avec recette physique différée. Les priorités, dépendances et critères d'acceptation restent révisables ; choix techniques et arbitrages non tranchés restent à instruire, aucune dépense autorisée par défaut. Les arbitrages et seuils encore ouverts restent à valider par le propriétaire.

## 1. Objectif et limites

Démontrer la présence crédible d'un compagnon 3D de grande qualité, autonome dans un rayon limité, visible via caméra et AR locale avec GPS, en intérieur et extérieur ; détecter le sol uniquement. Six intentions d'animation : déplacement lent/rapide par rebonds (au lieu de marche/course), respiration, clignement et deux postures de repos adaptées à la morphologie (tassement et aplatissement) ; comportements aléatoires prédéfinis. Accompagner le propriétaire lors d'une promenade de dix minutes. Observation sans interaction, pas de sauvegarde entre lancements, solo, caméra et animal uniquement. Fonctionnement au premier plan uniquement ; suspension sûre lors de la sortie et reprise propre, sans simulation ni localisation en arrière-plan. Cible prévue : Google Pixel 8a uniquement, recette sur exemplaire réel différée. Internet peut être obligatoire via Wi-Fi, réseau mobile ou toute autre connexion appropriée, jamais exclusivement via un réseau Wi-Fi local.

Hors périmètre : activité métier en arrière-plan, personnalité évolutive, apprentissage, affection, voix, ordres, jeux, caresses, compte, multijoueur, amitiés, sauvegarde de progression, collection, économie, choix de plusieurs animaux, météo, jour/nuit, végétation, eau, personnes et animaux réels, détection avancée d'obstacles, iOS/lunettes, distribution publique. Ne pas les supprimer de la vision finale. Les messages système strictement nécessaires ne sont pas une interface de jeu.

## 2. Revue pluridisciplinaire

Panel simulé de regards métiers, sans consultation de professionnels réels ni preuve de faisabilité.

| Regard | Recommandation intégrée |
| --- | --- |
| Product management / PO | Séparer POC, première version, vision ; critères, priorités et arbitrages traçables. |
| AR / spatial | Qualifier matériel, sol, repères, dérive et reprise avant finition. |
| Android | Clarifier suspension/reprise au premier plan et permissions minimales ; arrière-plan reporté. |
| Architecture | Comparer les solutions sans en choisir ici ; isoler suivi, comportement, animation et rendu. |
| Art 3D | Un modèle de qualité avec brief, droits et contraintes de rendu vérifiés. |
| Animation / gameplay | Transitions naturelles et autonomie sans IA ; cohérence des poses et des déplacements. |
| UX / accessibilité | Caméra et animal, messages strictement nécessaires ; sécurité pendant la promenade. |
| Performance | Mesurer sur le téléphone cible, optimiser sans dégrader la présence. |
| Sécurité / vie privée / juridique | Permissions minimales, pas de publication de données GPS/caméra ou d'assets sans droits. |
| QA | Tests par ticket, scénarios réels et critères traçables ; distinguer preuve matérielle et simulation. |
| DevOps | Installation fiable, build reproductible et provenance des artefacts. |

Références de faisabilité consultées le 9 décembre 2026, non constitutives d'un choix :
- [Android Developers : restrictions des services en arrière-plan](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start), à qualifier selon OS, permissions et scénario.
- [Google for Developers : appareils certifiés ARCore](https://developers.google.com/ar/devices), exemple de compatibilité spécifique à une approche candidate, sans preuve concernant l'appareil cible et sans sélection d'ARCore.

## 3. Priorisation et jalons proposés

**État sur la branche de travail :** AP-POC-005 instruit dans [ADR-001](architecture/ADR-001.md), Android Java + ARCore + OpenGL ES retenus comme base révisable d'implémentation. Première boucle verticale, simulation, rendu candidat et cycle de vie codés. Le [rapport de développement](DEVELOPPEMENT.md) et le [plan de recette](RECETTE_POC.md) distinguent les preuves disponibles et les points encore ouverts. Ne pas considérer J1 ni le POC comme validés sur le Pixel.

**P0** : critique, lever les inconnues, réaliser les fondations et démontrer la boucle verticale et les risques de suivi spatial. Un échec critique appelle un arbitrage avant investissement supplémentaire. **P1** : indispensable à la réussite du POC, non facultatif. **P2** : amélioration facultative au-delà de la recette minimale. Les dépendances priment sur le rang numérique. Priorité P0 bloquante : 001 (compatibilité documentaire), 008–012 (AR/sol/GPS/suivi), et premières mesures du rendu dans 012 ; P0 structurant : 003–007. Les tickets 002 et 013 sont reportés et ne bloquent plus. Les travaux peuvent avancer avant la réception, après arbitrage des choix nécessaires ; aucune preuve simulée ne valide la recette physique.

| Jalon | Condition de passage |
| --- | --- |
| J0 — cadrage et faisabilité (001, 003–005) | Pixel 8a documenté (GO conditionnel), brief animal et contrat de recette instruits ; solution soumise au PO. Recette sur téléphone différée. |
| J1 — preuve verticale (006–012) | Caméra, sol, GPS/AR, référence spatiale et suivi implémentés ; tests automatisés et émulateur si disponible ; premiers tests de charge représentative et mesures sur Pixel à réception. Référence provisoire interne possible, pas le livrable. |
| J2 — compagnon final (014–021) | Animal de qualité approuvée, six animations naturelles, comportement autonome et rendu crédible. Développement possible avant validation matérielle sous risque accepté, sans déclarer J1 validé sur appareil. |
| J3 — robustesse et livraison (022–028) | Reprises, sessions, connectivité, UX, tests et artefact ; préparation et mesures simulées possibles avant réception. Les performances et installation réelles restent à valider. |
| J4 — recette et décision (029–030) | Essais réels, cinq critères évalués et décision PO explicite. |
| Optionnel (031–033) | Améliorations indépendantes ; à prioriser après couverture des exigences sauf décision contraire. |

## 4. Index de la backlog

| ID | Priorité | Domaine | Type | Élément | Dépendances | Statut |
| --- | --- | --- | --- | --- | --- | --- |
| AP-POC-001 | P0 | AR / Android | Spike | [Qualifier le téléphone cible](#ap-poc-001) | Aucune | En validation (GO documentaire conditionnel) |
| AP-POC-002 | P0 historique | Android / Produit | Arbitrage / spike | [Cadrer et qualifier l'arrière-plan](#ap-poc-002) | AP-POC-001 | Reporté (hors POC) |
| AP-POC-003 | P0 | Art 3D / Produit | Arbitrage | [Cadrer l'animal unique du POC](#ap-poc-003) | Aucune | Terminé (cadrage) |
| AP-POC-004 | P0 | Produit / QA | Arbitrage | [Définir les règles de déplacement et le contrat de recette](#ap-poc-004) | AP-POC-001, AP-POC-003 | En cours (comportements validés ; recette technique à compléter) |
| AP-POC-005 | P0 | Architecture | Étude / décision | [Comparer les approches et soumettre l'architecture](#ap-poc-005) | AP-POC-001, AP-POC-003, AP-POC-004 (cadrage fonctionnel suffisant pour étude) | En validation (ADR proposée, implémentation initiale) |
| AP-POC-006 | P0 | Android / DevOps | Enabler | [Créer le socle installable](#ap-poc-006) | AP-POC-005 | En validation (build AR initial réussi ; installation réelle et variante test à vérifier) |
| AP-POC-007 | P0 | Android / Sécurité | Enabler | [Gérer les permissions et le cycle de vie](#ap-poc-007) | AP-POC-006 | En validation (cycle de vie implémenté, tests Android ouverts) |
| AP-POC-008 | P0 | AR | Story technique | [Afficher la caméra et suivre sa pose](#ap-poc-008) | AP-POC-007 | En validation (caméra/pose implémentées) |
| AP-POC-009 | P0 | AR | Story technique | [Détecter le sol](#ap-poc-009) | AP-POC-008 | En validation (plans et heuristique sol à éprouver) |
| AP-POC-010 | P0 | Localisation | Story technique | [Acquérir la position GPS](#ap-poc-010) | AP-POC-007 | En validation (GPS premier plan, essais réels ouverts) |
| AP-POC-011 | P0 | AR / Localisation | Story technique | [Articuler GPS et repère AR local](#ap-poc-011) | AP-POC-009, AP-POC-010 | En cours (repère local + contexte GPS, recette réelle ouverte) |
| AP-POC-012 | P0 | AR / Gameplay | Story verticale | [Démontrer placement et suivi de proximité de bout en bout](#ap-poc-012) | AP-POC-004, AP-POC-006, AP-POC-011 | En cours (boucle verticale codée, non démontrée sur appareil) |
| AP-POC-013 | P0 historique | Android / AR | Story / preuve | [Démontrer la continuité en arrière-plan](#ap-poc-013) | AP-POC-002, AP-POC-007, AP-POC-011, AP-POC-012 | Reporté (hors POC) |
| AP-POC-014 | P1 | 3D / Juridique | Story | [Acquérir ou produire le modèle 3D final](#ap-poc-014) | AP-POC-003, AP-POC-005 | En cours (candidat procédural, modèle final non approuvé) |
| AP-POC-015 | P1 | 3D / Rendu | Story | [Intégrer le modèle final dans la scène AR](#ap-poc-015) | AP-POC-012, AP-POC-014 | En cours (candidat intégré, asset final ouvert) |
| AP-POC-016 | P1 | Animation | Story | [Animer respiration et clignement des yeux](#ap-poc-016) | AP-POC-015 | En validation (candidat procédural) |
| AP-POC-017 | P1 | Animation | Story | [Animer les rebonds de déplacement lent et rapide](#ap-poc-017) | AP-POC-015 | En validation (candidat procédural) |
| AP-POC-018 | P1 | Animation | Story | [Animer les deux postures de repos (tassement et aplatissement)](#ap-poc-018) | AP-POC-015 | En validation (candidat procédural) |
| AP-POC-019 | P1 | Gameplay / Animation | Story | [Orchestrer les comportements prédéfinis](#ap-poc-019) | AP-POC-016, AP-POC-017, AP-POC-018 | En validation (machine à états, tests JVM) |
| AP-POC-020 | P1 | Gameplay / AR | Story | [Faire vivre l'animal dans son rayon](#ap-poc-020) | AP-POC-012, AP-POC-019 | En validation (seuils et suivi simulés) |
| AP-POC-021 | P1 | 3D / UX | Story | [Soigner l'intégration visuelle](#ap-poc-021) | AP-POC-015, AP-POC-020 | En cours (éclairage et ombre de travail, qualité ouverte) |
| AP-POC-022 | P1 | AR / Résilience | Story | [Traiter pertes et reprises du suivi](#ap-poc-022) | AP-POC-011, AP-POC-020 | En cours (suspension et réapparition cachée, preuves réelles ouvertes) |
| AP-POC-023 | P1 | Session | Story | [Réinitialiser lors d'un nouveau lancement](#ap-poc-023) | AP-POC-019, AP-POC-022 | En validation (état en mémoire, tests Android ouverts) |
| AP-POC-024 | P1 | Réseau | Story / recette | [Garantir la compatibilité Wi-Fi et réseau mobile](#ap-poc-024) | AP-POC-006, AP-POC-010 | En validation (sans serveur applicatif ni LAN) |
| AP-POC-025 | P1 | UX / Accessibilité | Story | [Livrer une expérience caméra-animal minimale](#ap-poc-025) | AP-POC-007, AP-POC-022, AP-POC-023, AP-POC-024 | En validation (caméra et messages indispensables) |
| AP-POC-026 | P1 | Performance | Enabler / recette | [Optimiser fluidité et stabilité](#ap-poc-026) | AP-POC-006, AP-POC-021, AP-POC-022, AP-POC-024, AP-POC-025 | En cours (diagnostics de cadence, mesures réelles ouvertes) |
| AP-POC-027 | P1 | QA / DevOps | Enabler | [Consolider la non-régression](#ap-poc-027) | AP-POC-019, AP-POC-020, AP-POC-022, AP-POC-023, AP-POC-024, AP-POC-025 | En cours (contrats JVM et CI des deux variantes, recette Android ouverte) |
| AP-POC-028 | P1 | DevOps / Livraison | Story | [Préparer un livrable Android installable](#ap-poc-028) | AP-POC-026, AP-POC-027 | En cours (build AR initial réussi, deux variantes et contrôle CI) |
| AP-POC-029 | P1 | QA terrain | Recette | [Réaliser la recette terrain](#ap-poc-029) | AP-POC-028 | À faire |
| AP-POC-030 | P1 | Produit / QA | Jalon | [Statuer sur la réussite du POC](#ap-poc-030) | AP-POC-029 | À faire |
| AP-POC-031 | P2 | 3D / Animation | Amélioration | [Raffiner les microvariations visuelles](#ap-poc-031) | AP-POC-030 | À faire |
| AP-POC-032 | P2 | QA terrain | Étude | [Étendre les essais d'endurance](#ap-poc-032) | AP-POC-030 | À faire |
| AP-POC-033 | P2 | QA / Outillage | Amélioration | [Faciliter le diagnostic local](#ap-poc-033) | AP-POC-027 | En cours (simulateur de test isolé) |

## 5. Détail des éléments

### AP-POC-001

**Qualifier le téléphone cible** — P0 · AR / Android · Spike · En validation (GO documentaire conditionnel)

**Dépendances :** Aucune (autorisation de la phase toujours requise).

**Décision :** Pixel 8a prévu, compatibilité ARCore/Depth documentée. [Rapport](faisabilite/AP-POC-001.md). Développement possible avant réception, installation/suivi/sol/performance réels non validés.

**Critères d'acceptation proposés :**

- Identifier modèle exact, variante, version Android, capteurs, caméra et capacités de rendu sans publier d'identifiant personnel.
- Comparer la compatibilité des approches candidates ; après autorisation, vérifier les capacités minimales sur le téléphone réel.
- Rapport compatible / incompatible / à vérifier avec preuves et limites ; si blocage, arbitrage PO avant changement de téléphone ou de périmètre.

### AP-POC-002

**Cadrer et qualifier l'arrière-plan** — P0 · Android / Produit · Arbitrage / spike · Reporté (hors POC)

**Décision du 9 décembre 2026 :** arrière-plan exclu du POC ; critères et dépendances ci-dessous conservés à titre historique pour la vision future, sans bloquer les tickets actifs.

**Dépendances :** AP-POC-001 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Définir ce qui continue quand une autre application est utilisée : localisation, état, déplacement, temps ; distinguer écran éteint, suspension, arrêt effectif et reprise.
- Étudier permissions, restrictions OS, économies d'énergie et faisabilité sur appareil ; aucun maintien de caméra ni survie illimitée présumés.
- Contrat d'états approuvé et rapport de faisabilité ; échec critique soumis au PO, sans réduction silencieuse du périmètre.

### AP-POC-003

**Cadrer l'animal unique du POC** — P0 · Art 3D / Produit · Arbitrage · Terminé (cadrage)

**Dépendances :** Aucune.

**Critères d'acceptation et résultat du cadrage :**

- Direction et maquette approuvées : boule de poils noire/anthracite, minimaliste en réaliste doux, grands yeux, fourrure visible, sans pieds, oreilles ni queue. Locomotion par rebonds ; six intentions d'animation adaptées.
- Échelle nominale de 48 cm au repos, pelage compris, validée le 9 décembre 2026. Qualité attendue : fidélité à la maquette, proportions, silhouette, rendu du pelage, contact au sol et naturel.
- [Brief artistique](DIRECTION_ARTISTIQUE_POC.md) approuvé pour un seul animal du POC, sans figer la vision finale.

**Clôture du cadrage :** les choix du propriétaire sont documentés. Les travaux qui relevaient de l'acquisition (coût, droits/licences et provenance des assets) sont suivis dans AP-POC-014, déjà responsable de ces critères ; aucun coût ou licence n'est déclaré validé. Technique et budgets de rendu restent à instruire en 005/026. Aucun modèle 3D n'a été livré ni vérifié ; le fichier image original de la maquette n'est pas encore versé.


### AP-POC-004

**Définir les règles de déplacement et le contrat de recette** — P0 · Produit / QA · Arbitrage · En cours (comportements validés ; recette technique à compléter)

**Dépendances :** AP-POC-001 (GO documentaire conditionnel), AP-POC-003 (cadrage terminé).

**Critères d'acceptation et état courant :**

- **Cadrage validé le 9 décembre 2026 :** diamètre nominal 48 cm, rayon autonome/cible 2 m ; réglages initiaux : zone privilégiée 0,9 à 1,65 m, rattrapage dès 1,75 m, retour vers 1,25 m ; quatre comportements simples attente, promenade, rattrapage, repos, suivi prioritaire ; suspension des déplacements si sol/suivi indisponible. Voir [contrat fonctionnel](POC.md#2-bis-dimensions-et-comportement-du-compagnon--ap-poc-004).
- Les cinq critères de réussite POC-V01 à V05 sont validés ; les scénarios POC-R01 à R08 du cadrage détaillent les vérifications proposées (intérieur/extérieur, taille, comportement, seuils, suivi, promenade de dix minutes, cycle de vie).
- **Reste à compléter :** vitesse et amplitude/fréquence des rebonds, temporisations, placement initial, tolérances sans obstacles, perte/reprise, seuils quantifiés de dérive, sauts, fluidité et récupération. À instruire avec les experts techniques/QA ; les propositions ne sont pas des seuils approuvés et aucun test matériel n'est effectué.

**Décision de séquencement PO proposée :** ne pas bloquer l'étude d'architecture AP-POC-005 sur les mesures qui nécessitent justement une solution technique et un appareil réel. Le cadrage fonctionnel de 004 est suffisant pour démarrer la comparaison ; finaliser la grille de recette en parallèle, au plus tard avant les validations concernées. Le ticket reste en cours jusqu'au contrat de recette détaillé ; aucun critère n'est supprimé.


### AP-POC-005

**Comparer les approches et soumettre l'architecture** — P0 · Architecture · Étude / décision · En validation (ADR proposée, implémentation initiale)

**Dépendances :** AP-POC-001 (GO documentaire, preuve physique différée par décision du propriétaire), AP-POC-003 (brief terminé), AP-POC-004 (règles fonctionnelles validées ; recette détaillée en validation). Ces éléments permettent l'étude, pas encore l'implémentation sans arbitrage d'architecture.

**Critères d'acceptation proposés :**

- Comparer options selon compatibilité Pixel 8a, AR locale, sol, GPS, animation simple par rebonds et déformations, rendu de fourrure réaliste doux, cycle de vie au premier plan, performances, coûts, licences et maintenabilité. Inclure la testabilité sans appareil, puis la mesure réelle à réception.
- Décrire responsabilités et interfaces entre positionnement, comportement, animation, rendu et cycle de session ; justifier toute dépendance réseau, sans présumer de serveur.
- Dossier comparatif, recommandation argumentée, risques et décision PO tracée avant développement ; préciser les paramètres/seuils de recette dépendant de l'architecture, sans les présenter comme approuvés. Si nécessaire, proposer un essai technique borné.

### AP-POC-006

**Créer le socle installable** — P0 · Android / DevOps · Enabler · En validation (socle, build/installation à vérifier)

**Dépendances :** AP-POC-005 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Après autorisation, mettre en place structure, dépendances versionnées, build reproductible et séparation des secrets.
- Installer et lancer une application de contrôle sur le téléphone cible ; documenter prérequis, build et installation.
- Preuve d'installation ; diagnostics techniques locaux minimaux (erreurs, état de suivi, durée, métriques) sans images ni coordonnées précises publiées.

### AP-POC-007

**Gérer les permissions et le cycle de vie** — P0 · Android / Sécurité · Enabler · En validation (cycle de vie implémenté, tests Android ouverts)

**Dépendances :** AP-POC-006 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Demander caméra et localisation uniquement pour le premier plan ; aucune permission de localisation en arrière-plan ni service de suivi continu requis.
- Refus, révocation, changement d'application et arrêt ne causent ni crash ni accès non consenti ; suspendre simulation, caméra, rendu et acquisition de localisation en quittant le premier plan ; reprendre proprement au retour.
- Matrice de permissions et tests des états ; pas de collecte superflue, de publication de données GPS ou d'images.

### AP-POC-008

**Afficher la caméra et suivre sa pose** — P0 · AR · Story technique · En validation (caméra/pose implémentées)

**Dépendances :** AP-POC-007 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Afficher le monde réel sans déformation gênante et avec orientation cohérente.
- Suivre rotations et translations du téléphone dans un repère local ; détecter la perte de suivi.
- Essai sur téléphone : une référence immobile ne suit pas artificiellement l'écran lors des mouvements de caméra.

### AP-POC-009

**Détecter le sol** — P0 · AR · Story technique · En validation (plans et heuristique sol à éprouver)

**Dépendances :** AP-POC-008 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Identifier une surface au sol exploitable en intérieur et extérieur ; obtenir hauteur et orientation cohérentes.
- Distinguer sol disponible, inconnu et perdu ; appliquer le comportement arbitré plutôt que placer arbitrairement l'animal.
- Preuves de placement sur appareil ; aucune détection des murs, objets ou escaliers ajoutée.

### AP-POC-010

**Acquérir la position GPS** — P0 · Localisation · Story technique · En validation (GPS premier plan, essais réels ouverts)

**Dépendances :** AP-POC-007 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Obtenir position géographique, qualité et actualisations disponibles ; traiter données anciennes, précision insuffisante et refus.
- Vérifier acquisition en extérieur et limites en intérieur sans présumer de précision uniforme.
- Mesures anonymisées et scénarios de perte de localisation ; ne pas publier de trajets ou coordonnées.

### AP-POC-011

**Articuler GPS et repère AR local** — P0 · AR / Localisation · Story technique · En cours (repère local + contexte GPS, recette réelle ouverte)

**Dépendances :** AP-POC-009, AP-POC-010 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Appliquer le rôle des deux repères décidé en 005 ; éviter de repositionner brutalement le compagnon sur chaque variation GPS.
- Distinguer rotation du téléphone et déplacement réel du propriétaire ; correction des écarts et comportement en cas de perte conformes au contrat.
- Essais statiques et dynamiques sur appareil, avec relevés de stabilité ; aucune persistance entre lancements exigée.

### AP-POC-012

**Démontrer placement et suivi de proximité de bout en bout** — P0 · AR / Gameplay · Story verticale · En cours (boucle verticale codée, non démontrée sur appareil)

**Dépendances :** AP-POC-004, AP-POC-006, AP-POC-011 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- À l'aide d'une référence 3D interne provisoire si nécessaire, vérifier placement au sol, ancrage lors des mouvements de caméra et accompagnement dans le rayon arbitré.
- Suivre la position réelle du propriétaire, pas le centre de l'écran ; observer arrêt, marche et changement de direction en intérieur et extérieur.
- Preuve simulée et premier essai de charge 3D représentative si environnement disponible ; mesure et preuve sur appareil différées. Décision de passage au contenu final sous risque accepté ; la référence de test n'est jamais le livrable animal de qualité exigé.

### AP-POC-013

**Démontrer la continuité en arrière-plan** — P0 · Android / AR · Story / preuve · Reporté (hors POC)

**Décision du 9 décembre 2026 :** arrière-plan exclu du POC ; critères et dépendances ci-dessous conservés à titre historique pour la vision future, sans bloquer les tickets actifs.

**Dépendances :** AP-POC-002, AP-POC-007, AP-POC-011, AP-POC-012 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Sur téléphone, ouvrir une autre application, se déplacer puis revenir ; respecter le contrat d'arrière-plan 002.
- Vérifier les ressources accessibles et retrouver un état et un repère cohérents selon contrat, sans réinitialiser indûment une session active.
- Preuve réelle et limites ; si non réalisable, arbitrage PO avant poursuite du chantier concerné.

### AP-POC-014

**Acquérir ou produire le modèle 3D final** — P1 · 3D / Juridique · Story · En cours (candidat procédural, modèle final non approuvé)

**Dépendances :** AP-POC-003, AP-POC-005 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Un seul animal correspondant au brief approuvé : boule noire de 48 cm environ, sans appendices, pelage visible, deux yeux, six intentions d'animation, avec géométrie/textures et mécanismes de déformation adéquats. Coûts, provenance et licences restent des prérequis d'acquisition.
- Vérifier droits d'utilisation, modification et redistribution, coûts autorisés ; ne pas publier un asset dont la licence l'interdit.
- Asset approuvé, inventaire de provenance/licences et contrôle de compatibilité avec téléphone.

### AP-POC-015

**Intégrer le modèle final dans la scène AR** — P1 · 3D / Rendu · Story · En cours (candidat intégré, asset final ouvert)

**Dépendances :** AP-POC-012, AP-POC-014 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Importer matériaux, textures, articulation, orientation et dimensions physiques conformes au brief.
- Vérifier taille apparente, appuis au sol et cohérence visuelle sous plusieurs angles ; aucune référence provisoire dans le POC livré.
- Démonstration du modèle final sur téléphone.

### AP-POC-016

**Animer respiration et clignement des yeux** — P1 · Animation · Story · En validation (candidat procédural)

**Dépendances :** AP-POC-015 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Respiration et clignement observables et naturels pour l'animal choisi, sans boucle visuellement saccadée.
- Compatibilité avec les poses prévues ; pas de déplacement parasite ou variation incohérente de taille.
- Contrôle des boucles d'inactivité sur appareil.

### AP-POC-017

**Animer les rebonds de déplacement lent et rapide** — P1 · Animation · Story · En validation (candidat procédural)

**Dépendances :** AP-POC-015 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Rebonds lents et rapides distincts ; fréquence et amplitude cohérentes avec déplacement, impulsion et réception au sol, sans pieds ni appendices.
- Démarrage, arrêt et changement de direction sans glissement gênant ; orientation crédible selon recette.
- Démonstration des deux allures sur téléphone.

### AP-POC-018

**Animer les deux postures de repos (adaptation à valider)** — P1 · Animation · Story · En validation (candidat procédural)

**Dépendances :** AP-POC-015 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Deux postures de repos distinctes : tassement et aplatissement de la boule de poils, conformément à la maquette validée ; transitions naturelles, paramètres à définir.
- Contact plausible avec le sol, pas de déplacement pendant les poses immobiles ; reprise des rebonds cohérente.
- Séquences de posture validées sur appareil.

### AP-POC-019

**Orchestrer les comportements prédéfinis** — P1 · Gameplay / Animation · Story · En validation (machine à états, tests JVM)

**Dépendances :** AP-POC-016, AP-POC-017, AP-POC-018 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Quatre états validés (attente, promenade, rattrapage, repos), sélection aléatoire sous contraintes, respiration/clignement superposables aux états compatibles ; aucune IA ni interaction. La perte de suivi/sol suspend les déplacements ; le rattrapage est prioritaire sur les autres comportements.
- Empêcher les combinaisons incohérentes : déplacement pendant une posture de repos, pose impossible, mouvement sans animation adaptée.
- Table de transitions et tests reproductibles ; moyen de QA interne sans bouton métier dans le POC.

### AP-POC-020

**Faire vivre l'animal dans son rayon** — P1 · Gameplay / AR · Story · En validation (seuils et suivi simulés)

**Dépendances :** AP-POC-012, AP-POC-019 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Zone privilégiée 0,9 à 1,65 m dans un rayon horizontal cible de 2 m autour du propriétaire ; déplacements par rebonds et pauses automatiques ; pas de pilotage utilisateur.
- Suivre le déplacement réel du propriétaire, sans réagir à la seule rotation de la caméra. Rattrapage dès 1,75 m et retour vers 1,25 m ; en cas de dépassement temporaire de 2 m, accélérer pour revenir sans téléportation ni masquage causé par le dépassement. Tester le trajet entier et l'évitement de la zone personnelle du propriétaire estimé.
- Essais des scénarios arrêt/marche/virage/reprise, avec anomalies documentées.

### AP-POC-021

**Soigner l'intégration visuelle** — P1 · 3D / UX · Story · En cours (éclairage et ombre de travail, qualité ouverte)

**Dépendances :** AP-POC-015, AP-POC-020 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Optimiser proportions apparentes, matériaux, contact au sol et rendu selon le brief ; étudier les effets de contact ou d'éclairage utiles à l'illusion.
- Observer en intérieur et extérieur, à plusieurs angles et distances, sans artefact rédhibitoire selon la recette.
- Évaluation visuelle PO sur appareil ; aucune simulation météo ni occlusion avancée imposée.

### AP-POC-022

**Traiter pertes et reprises du suivi** — P1 · AR / Résilience · Story · En cours (suspension et réapparition cachée, preuves réelles ouvertes)

**Dépendances :** AP-POC-011, AP-POC-020 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Gérer absence ou perte de sol, GPS insuffisant, caméra masquée et repère local perdu conformément au contrat.
- Au retour d'un suivi exploitable, restaurer un placement cohérent sans duplication ni saut arbitraire ; signaler seulement si nécessaire.
- Matrice de cas et mesures de récupération, y compris changements intérieur/extérieur ; limites explicites.

### AP-POC-023

**Réinitialiser lors d'un nouveau lancement** — P1 · Session · Story · En validation (état en mémoire, tests Android ouverts)

**Dépendances :** AP-POC-019, AP-POC-022 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Après arrêt effectif, nouvelle session sans sauvegarde des comportements ou relations.
- Lors du retour au premier plan, reprendre proprement selon l'arbitrage fonctionnel ; aucune simulation pendant l'absence. Distinguer arrêt système et nouveau lancement.
- Tests de fermeture/relance/reprise ; les caches techniques ne constituent pas une sauvegarde de l'animal.

### AP-POC-024

**Garantir la compatibilité Wi-Fi et réseau mobile** — P1 · Réseau · Story / recette · En validation (sans serveur applicatif ni LAN)

**Dépendances :** AP-POC-006, AP-POC-010 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Vérifier le fonctionnement via Wi-Fi et réseau mobile disponible ; toute autre connexion Internet appropriée reste acceptable.
- Si Internet est nécessaire, aucune dépendance au LAN, au Wi-Fi domestique ou au PC de développement ; si pas de dépendance, le constater sans imposer le hors-ligne.
- Tester perte et changement de réseau selon contrat ; documenter les réseaux réellement testés, dépendances et limites.

### AP-POC-025

**Livrer une expérience caméra-animal minimale** — P1 · UX / Accessibilité · Story · En validation (caméra et messages indispensables)

**Dépendances :** AP-POC-007, AP-POC-022, AP-POC-023, AP-POC-024 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- En fonctionnement normal, caméra et animal uniquement ; ni compte, ni menu métier, ni bouton d'interaction, ni collection.
- Permissions, erreurs indispensables et notifications système requises sont minimales, claires et respectueuses de la confidentialité.
- Recette lancement/observation/reprise/arrêt ; éviter d'inciter à regarder l'écran dans des conditions de marche dangereuses.

### AP-POC-026

**Optimiser fluidité et stabilité** — P1 · Performance · Enabler / recette · En cours (diagnostics de cadence, mesures réelles ouvertes)

**Dépendances :** AP-POC-006, AP-POC-021, AP-POC-022, AP-POC-024, AP-POC-025 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Mesurer temps d'image, interruptions, latence observable, mémoire, échauffement et consommation pendant les essais.
- Optimiser selon les mesures en préservant la qualité visuelle approuvée ; comparer avant/après.
- Rapport appareil, respect des seuils arbitrés en 004 et traitement des crashs/blocages ; aucun seuil de batterie inventé.

### AP-POC-027

**Consolider la non-régression** — P1 · QA / DevOps · Enabler · En cours (16 contrats JVM réussis, non-régression Android ouverte)

**Dépendances :** AP-POC-019, AP-POC-020, AP-POC-022, AP-POC-023, AP-POC-024, AP-POC-025 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Écrire les tests au fil des tickets ; couvrir transitions, rayon, session, permissions, localisation, suivi, réseau.
- Séparer tests automatiques et essais matériels ; une simulation ne prouve pas l'AR réelle.
- Suite et rapport reproductibles, limites et scénarios sur téléphone ; pas de régression critique non traitée.

### AP-POC-028

**Préparer un livrable Android installable** — P1 · DevOps / Livraison · Story · En cours (CI et artefact debug prévus)

**Dépendances :** AP-POC-026, AP-POC-027 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Produire artefact installable identifié par version/commit et procédure d'installation/désinstallation.
- Installer et lancer sur téléphone sans environnement de développement ni Wi-Fi local obligatoire ; aucune publication Play Store requise.
- Preuve d'installation, droits des assets et absence de secrets/données privées vérifiés, limites connues.

### AP-POC-029

**Réaliser la recette terrain** — P1 · QA terrain · Recette · À faire

**Dépendances :** AP-POC-028 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Vérifier intérieur/extérieur, modèle final, six animations, échelle de 48 cm, rayon 2 m et seuils 0,9–1,65 / 1,75 / 1,25 m, quatre comportements, mouvements de caméra, promenade de dix minutes dans des conditions sûres.
- Tester suspension lors du passage à une autre application, reprise sans exigence d'accompagnement en arrière-plan, réinitialisation, Wi-Fi/réseau mobile, refus de permissions et pertes de suivi.
- PV pour chaque cas réussi/échoué/non testé, preuve non identifiante et anomalies ; aucune réussite déclarée sans essai réel.

### AP-POC-030

**Statuer sur la réussite du POC** — P1 · Produit / QA · Jalon · À faire

**Dépendances :** AP-POC-029 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Évaluer les cinq critères POC-V01 à V05 et la conformité aux 17 orientations ; examiner les écarts et anomalies.
- Tracer résultats, limites, dette technique, éventuelles révisions du cadrage et enseignements.
- Décision explicite PO : réussi, partiellement concluant avec actions, ou non concluant ; pas de passage automatique au multijoueur ni à la V1.

### AP-POC-031

**Raffiner les microvariations visuelles** — P2 · 3D / Animation · Amélioration · À faire

**Dépendances :** AP-POC-030 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Améliorer variation des comportements déjà retenus et qualité de contact visuel au sol si bénéfice perceptible.
- Comparer avant/après sans compromettre la fluidité ni étendre le périmètre.
- Validation comparative, facultative pour le POC initial.

### AP-POC-032

**Étendre les essais d'endurance** — P2 · QA terrain · Étude · À faire

**Dépendances :** AP-POC-030 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Tester éventuellement des parcours plus longs ou des conditions de lumière différentes sur téléphone.
- Mesurer dégradations, interruptions et consommation sans transformer ces essais en exigences obligatoires.
- Rapport complémentaire et pistes de backlog futur.

### AP-POC-033

**Faciliter le diagnostic local** — P2 · QA / Outillage · Amélioration · En cours (simulateur de test isolé)

**Dépendances :** AP-POC-027 (autorisation de la phase toujours requise).

**Critères d'acceptation proposés :**

- Prévoir si utile un export technique optionnel pour les essais internes, invisible dans le parcours normal.
- Expurger coordonnées, images, identifiants et secrets ; contrôler un exemple d'export.
- Procédure et exemple ; aucune collecte distante ou analytics produit sans arbitrage.

## 6. Matrice de traçabilité

| Orientation de cadrage | Tickets principaux (préfixe AP-POC) |
| --- | --- |
| POC-Q01 : présence, animation et accompagnement | 004, 008–012, 015–022, 026, 029–030 |
| POC-Q02 : modèle unique de qualité | 003, 014–015, 021, 026 |
| POC-Q03 : six animations | 016–019, 029 |
| POC-Q04 : intérieur et extérieur | 009–012, 021–022, 029 |
| POC-Q05 : AR locale et GPS | 008–012, 022 |
| POC-Q06 : rayon 2 m et règles de suivi | 004, 012, 020 |
| POC-Q07 : sol seul | 009, 012, 021–022 |
| POC-Q08 : aucun autre élément environnemental | 004, 021, 029 |
| POC-Q09 : quatre comportements prédéfinis et rattrapage prioritaire | 019–020 |
| POC-Q10 : observation sans interaction | 019, 025, 029 |
| POC-Q11 : réinitialisation | 023, 029 |
| POC-Q12 : premier plan uniquement, suspension/reprise | 007, 022–023, 025, 029 ; 002 et 013 reportés |
| POC-Q13 : solo | 005, 025, 029 |
| POC-Q14 : Internet par tout réseau approprié | 005, 024, 028–029 |
| POC-Q15 : caméra + animal | 008, 015, 025 |
| POC-Q16 : téléphone cible | 001, 006, 026, 028–029 |
| POC-Q17 : cinq critères de réussite | 004, 029–030 |

| Critère de réussite | Tickets de réalisation | Validation finale |
| --- | --- | --- |
| POC-V01 : présence crédible | 009, 011–012, 015, 020–021 | 029–030 |
| POC-V02 : animations naturelles | 016–019 | 029–030 |
| POC-V03 : promenade de dix minutes | 004, 012, 020, 022, 026 | 029–030 |
| POC-V04 : stabilité lors des mouvements de caméra | 008–012, 022 | 029–030 |
| POC-V05 : fluidité et stabilité | 006–007, 022–027 | 029–030 |

## 7. Registre initial des risques

| Risque | Importance proposée | Réponse |
| --- | --- | --- |
| Téléphone incompatible avec une approche AR viable | Critique | Pixel 8a retenu, certifié ARCore/Depth ; vérifier l'exemplaire à réception (001, 005). |
| Arrière-plan non réalisable selon attentes | Hors POC | Risque reporté à la vision finale (002, 013) ; suspension/reprise sûre en 007 et 023. |
| Repères GPS et AR incohérents, surtout en intérieur | Critique | Mesurer, arbitrer, vérifier la boucle verticale (004, 008–012, 022). |
| Modèle de grande qualité trop coûteux ou mal animé | Élevée | Brief, licence, acquisition contrôlée et mesure (003, 014–019, 026). |
| Sol seul insuffisant pour la crédibilité | Élevée | Limites acceptables, essais sans extension implicite des collisions (004, 009, 021–022). |
| Glissement, transitions incohérentes ou suivi artificiel | Élevée | Coupler animations et mouvement dans les contrats et la recette (004, 017–020). |
| Performances, chauffe, batterie | Élevée | Premier essai de charge représentative dès 012, mesures réelles dès réception, optimisation finale en 026. |
| Fuite GPS/caméra/secrets ou asset non redistribuable | Élevée | Minimisation et droits vérifiés (007, 010, 014, 027–029). |
| Dépendance réseau local | Élevée | Tester réseau mobile et Wi-Fi, pas de LAN obligatoire (005, 024, 028–029). |
| Dérive du périmètre ou validation uniquement simulée | Élevée | Traçabilité, preuve réelle, décision PO (004, 027–030). |

## 8. Règles de gestion

- Source de vérité : ce fichier pour le travail POC, POC.md pour le cadrage propriétaire, CONCEPTION.md pour la vision. IDs stables. Une future issue GitHub éventuelle référence l'ID sans créer une seconde source de vérité.
- Statuts : À faire, À arbitrer, Prêt, En cours, Bloqué, En validation, Terminé, Reporté, Abandonné. Les statuts évoluent ; En validation peut signaler une preuve sur appareil différée. Une question ouverte n'autorise pas une décision autonome.
- **Definition of Ready :** objectif et périmètre clairs, dépendances levées ou tâche explicitement bornée pour les lever ; jusqu'à réception, une dépendance dont seule la validation physique est différée peut permettre une réalisation sous risque explicitement accepté, critères compréhensibles, risque identifié, autorisation adéquate. Une étude peut être prête sans connaître sa conclusion.
- **Definition of Done :** critères satisfaits ou écarts explicitement acceptés par le PO ; preuves et tests adaptés (dont appareil réel si requis), pas de régression critique non traitée, documentation actualisée, commit/artefact traçable, confidentialité/licences respectées. Pour un arbitrage, décision datée ; pour un spike, résultat documenté même négatif. Aucun « terminé » sur seule déclaration.
- Gestion du changement : ajouter les items au fil de l'eau avec ID inédit, objectif, priorité, dépendances et critères ; reclasser en conservant l'historique. Une priorité peut évoluer ; un ticket différé ne change pas le cadrage sans accord du propriétaire.
- Recette : la promenade de dix minutes est un critère retenu par le propriétaire ; autres seuils quantifiés (FPS, dérive, latence, autonomie, chauffe) restent à convenir. Ne pas transformer les suggestions d'experts en contraintes définitives.
- Estimations : pas de charge, coût ou calendrier arbitraire. Estimer après J0 et réviser après J1.
- Avant réception : implémenter et tester autant que possible (tests unitaires, build et émulateur compatible s'il est disponible), sans assimiler validation logicielle à preuve sur Pixel. Aucun ticket nécessitant l'appareil réel n'est terminé sur la seule foi d'un simulateur.

## 9. Journal

12 décembre 2026 · Revue de `6442529` à la demande du propriétaire. La [file de reprise](#backlog-prioritaire-de-reprise-du-poc) détaille les sous-tickets AP-R01 à AP-R28 avec pistes, dépendances et critères. Le téléphone existant reste un cas de test prioritaire, avec contraintes de cadence et de qualité d’image. Aucun changement de fonctionnalité ni validation physique.

| Date | Modification | Statut |
| --- | --- | --- |
| 2026-12-09 | Initialisation : 33 tickets détaillés, priorités proposées, dépendances, critères d'acceptation, jalons, risques et traçabilité. | Proposition évolutive, aucun développement lancé. |
| 2026-12-09 | AP-POC-001 : [qualification documentaire initiale](faisabilite/AP-POC-001.md). Absence du modèle présumé dans la liste certifiée ARCore ; compatibilité et essai réel à confirmer. | En cours ; GO de réalisation non prononcé. |
| 2026-12-09 | Pixel 8a cible prévue ; développement autorisé avant réception. POC limité au premier plan : 002 et 013 reportés, dépendances actives révisées ; premier essai de charge dès 012. | 31 tickets actifs ; AP-POC-001 en validation, GO conditionnel. |
| 2026-12-09 | AP-POC-003 : [direction artistique](DIRECTION_ARTISTIQUE_POC.md) acquise ; rebonds et morphologie simplifiée, adaptation des animations à préciser. | En cours ; détails du brief à arbitrer. |
| 2026-12-09 | AP-POC-003 : maquette noire minimaliste / réaliste doux approuvée ; six intentions d'animation retenues. | En cours pour taille, coût et licences ; budgets techniques et performances non validés. |
| 2026-12-09 | AP-POC-004 : hauteur de cheville et rayon 3 m retenus ; quatre comportements simples et paramètres de départ proposés dans POC.md. | En cours ; diamètre précis, transitions et recette à arbitrer. |
| 2026-12-09 | Maquette confirmée, diamètre doublé à 24 cm, rayon 3 m conservé ; quatre états, distances et priorités de comportement validés. Critères des tickets liés alignés. | 003 terminé (arbitrage artistique), 004 en validation pour recette technique, 005 prêt pour étude ; aucune implémentation réalisée. |
| 2026-12-09 | Validation du personnage à 24 cm (doublement de la taille seule), des quatre comportements et des règles de distance. Ajout des scénarios QA proposés dans POC.md. | 003 terminé pour le cadrage ; 004 en cours (contrat de recette à compléter) ; 005 prêt pour étude ; 014 conserve coût/licences. 001 reste en validation physique différée. |
| 2026-12-09 | Première implémentation modulaire sur `feat/poc-foundation` : ADR-001, modules Java et Android, six animations procédurales, ancrage local/GPS, cycle premier plan, tests et CI. | 16 contrats JVM réussis sur le commit `07d505b` ; compilation Android et recette réelle à confirmer. Statuts reflètent le travail sur la branche ; aucun ticket de preuve matérielle clôturé. |
| 2026-12-09 | Demande propriétaire : deux APK. Variante ARCore et variante simulation sans ARCore, source sets séparés, même moteur de comportement et rendu, commandes de recette, tests et CI de packaging. | 006/027/028/033 enrichis ; aucune validation matérielle acquise. |
| 2026-12-09 | Retour du propriétaire après essai simulation : plus de détails dans le pelage. V2 : double couche procédurale, poils courbés/effilés, variations et trois qualités, tests de géométrie. | 014/015/021/026/033 en cours de validation visuelle et performance ; aucun changement de périmètre ni preuve AR réelle. |

## Chantier expérimental AR Lite (hors périmètre de recette du POC ARCore)

Voir [AR_LITE.md](AR_LITE.md) pour le périmètre, les contrats et la procédure de test. Ne pas modifier le total des 33 tickets AP-POC ; les tickets AP-LITE sont un chantier parallèle explicitement demandé, à suivre séparément.

| Ticket | Priorité dans le chantier | Dépendances | Statut |
| --- | --- | --- | --- |
| AP-LITE-001 — caméra, orientation, sol estimé, avatar animé | P0 | Socle et rendu V2 | Terminé (V1 validée par le propriétaire) |
| AP-LITE-002 — estimation translation, promenade et rattrapage | P0 | AP-LITE-001 validé | Essayé par le propriétaire ; retours traités en V3 |
| AP-LITE-003 — correction visuelle de dérive | P1 | AP-LITE-002 | Essayé sur Redmi ; retours navigation en V4 (validation complète ouverte) |
| AP-LITE-004 — estimation des obstacles et navigation prudente | P1 | AP-LITE-003 | En validation (V4 implémentée, recette réelle ouverte) |
| AP-LITE-005 — mode fixe/libre de diagnostic | P1 | Socle partagé | En validation (V4 implémentée, recette réelle ouverte) |

Le POC ARCore reste à valider sur Pixel 8a. Ne pas clôturer AP-POC-008–012/029 sur une preuve Lite.

Révision du 9 décembre 2026 : diamètre 48 cm validé (au lieu de 24 cm) ; impact AP-POC-003/004/014/015/021/029 et variantes partagées. Rayon alors maintenu à 3 m (historique, remplacé par 2 m en V3). Contrôle visuel à refaire, sans rouvrir le cadrage artistique.

9 décembre 2026 : validation utilisateur de V1, démarrage V2 sur branche dédiée, diamètre partagé 48 cm. À ce stade (historique) AP-LITE-003 non commencé ; l'odométrie V2 ne constitue pas un suivi visuel.

9 décembre 2026 — révision Lite V3 : 2 m de rayon au lieu de 3, 48 cm inchangé, rebonds ralentis et évitement de la personne ; aucun masquage au seul dépassement. AP-POC-004/017/019/020/022/027/029 et AP-LITE-003 concernés. Tests synthétiques verts sur cd6c615 ; recette matérielle V3 ouverte, voir AR_LITE.md.

10 décembre 2026 — V4 : demande propriétaire d'évitement des obstacles, comportement calme en espace restreint et commande fixe/libre temporaire. AP-LITE-004/005 ajoutés ; AP-POC-019/020/033 bénéficient du contrat de navigation partagé, pas d'acceptation de recette physique ni de cartographie ARCore. Voir AR_LITE.md pour les limites et critères.

10 décembre 2026 — incident V4 en mode fixe : déplacement apparent malgré propriétaire assis immobile, Vision active. **AP-LITE-006 — P0 — stabiliser le repère au repos et diagnostiquer le verrou** ; dépend de AP-LITE-003/005, en validation logicielle puis matérielle. Causes possibles : faux pas, dérive visuelle intégrée, incohérence d'horodatage, réinitialisation d'ancre. Critères : ancre virtuelle inchangée, pas de dérive accumulée sur signaux/images statiques, rejet des événements isolés, suivi réel maintenu en fixe et reprise libre sans téléportation. Voir recette V4.1 dans AR_LITE.md. Ne pas clôturer l'incident avant essai réel du propriétaire.

10 décembre 2026 — **AP-LITE-007 — P0 — recalage des petites translations sur une référence visuelle locale**. Retour utilisateur après V4.1 : glissement en mode fixe lors de légers déplacements de la main et traversées apparentes d'obstacles. Dépend de AP-LITE-006. Contrat : ancre virtuelle inchangée, caméra translatée selon la scène, correction de hauteur locale, absence de dérive cumulative sur les mêmes correspondances, maintien de référence pendant perte brève et continuité du repli. V4.2 implémentée ; validation sur Redmi ouverte. Voir AR_LITE.md.

10 décembre 2026 — **AP-LITE-008 — P0 — ancrage monde et placement tactile en mode fixe**. Dépend de AP-LITE-005/007. Centre écran par défaut, toucher une autre position téléporte le compagnon en Fixe uniquement ; Libre reprend depuis la même ancre et utilise le même repère. Ajuster les variations verticales de caméra, apparier image et pose, conserver les références lors d'une perte. V5 implémentée, 80 tests synthétiques réussis ; validation physique ouverte. Voir AR_LITE.md.

10 décembre 2026 — **AP-LITE-009 — P0 — continuité caméra et compagnon malgré perte du repère visuel.** Retour V5 : apparition puis disparition quasi immédiate après placement, puis écran noir après plusieurs touches ; micro-mouvements font perdre les repères. Vision devient facultative dans tous les cas, capteurs en repli continu, pas de replacement/masquage dû à la seule perte du repère, reprise progressive ; caméra directe, aucun reset sur touche, récupération de caméra bloquée bornée. Critères : rester visible en mode fixe quand le téléphone bouge et que la vision est perdue ; toucher plusieurs fois sans bloquer le flux ; reprendre librement sans téléportation automatique ; tester marche en repli et reprise visuelle. Cause matérielle de l'écran noir non instrumentée. V5.1 implémentée, recette physique ouverte.

**AP-APP-001 — P0 — une branche, un APK, trois modes.** Demande propriétaire : tout consolider sur une seule branche de travail ; tableau de bord avant ouverture des modes ARCore, Simulation et Lite. Critères : package unique, un launcher, ARCore optionnel vérifié dynamiquement, aucune caméra/GPS au menu, fermeture propre de chaque mode, changement de mode via Menu/Retour, compilation et signature uniques, test sur appareil non certifié puis compatible. En validation logicielle/matérielle. Voir [UNIFIED.md](UNIFIED.md).

## Retour de terrain et diagnostic du 12 décembre 2026

[Essais du candidat 0.9 et limites](DIAGNOSTIC.md) · [Code 93c415c](https://github.com/goldaj/arpet/commit/93c415cf98f9ca6aec14ce249f333faa363c122a)

| Ticket | Priorité | Dépendances | Problème et solution | Critères et état |
| --- | --- | --- | --- | --- |
| AP-LITE-010 | P0 | AP-LITE-009, AP-R03 à 06 et 20 | La caméra estimée peut rester sur place pendant un déplacement. Renforcer le détail utile, conserver les références et calculer un déplacement relatif entre deux vues après rupture. Rendre l’ombre de contact lisible en plongée. | **En validation sur téléphone**. Approche, recul et arc dans les deux sens sans pas, angle initial différent et retour au repère. Comparer l’appui en cours de trajet à une marque physique. Rejeter le bruit et le sol uni. Ne pas déplacer le compagnon. |
| AP-LITE-011 | P0 | AP-LITE-010, AP-APP-002 et 003, AP-R03 à 06 | Sur la session 0.9.0, aucune des 872 solutions retenues ne retrouve la référence protégée. Mémoriser les vues locales confirmées, vérifier deux retours cohérents, synchroniser la pose et l’exposition, contrôler la hauteur par l’accélération et les pas tardifs par une impulsion récente. | **Vérification partielle sur téléphone**. [Code et mesures](MEMOIRE_LITE.md). 375 réutilisations locales et une reconnaissance confirmée, effet réel à mesurer. Vérifier retour sur marque après occultation, flou et changement de vue, rejet de textures ambiguës, continuité de la position et du cap en Fixe. Contrôler les retours, la hauteur, le coût des recherches et le comportement pendant un recul sans vision sur Redmi. |
| AP-LITE-012 | P0 | AP-LITE-011, AP-APP-002, AP-R03 à 06 et 26 | Taille insuffisante et glissement lors de la descente puis au relèvement. Estimer ensemble échelle et translation, libérer les variations de hauteur cohérentes et utiliser un relais vertical court pendant les pertes. | **Validation partielle**. [Analyse et essais](HAUTEUR_LITE.md). Sur 0.9.2, 24 relais verticaux mesurés et amélioration générale perçue. En [0.9.7](ESSAIS_097.md), tester la reprise d’une montée déjà mesurée après un retard isolé. Les deux remontées difficiles de 0.9.6 restent à résoudre. L’appui et la taille restent à contrôler. Contrôler diamètre projeté et glissement avec et sans référence initiale, plan peu contrasté, vue partiellement masquée et arrêt au point bas. Préserver la position et le cap en Fixe. Rejeter les secousses, interrompre le relais sur trou capteur et mesurer le coût réel. |
| AP-LITE-013 | P0 | AP-LITE-010 à 012, AP-APP-002 et 003, AP-R26 | [Glissement en tournant autour du compagnon](ORBITE_LITE.md). Conserver le déplacement latéral sur les rejets isolés, compenser le délai de la caméra en deux dimensions et confirmer les retours sur une référence protégée. | **Implémenté, en validation sur téléphone**. Vérifier deux sens de rotation, changement de sens et tour complet avec et sans pas. Contrôler l’appui en mouvement et à chaque pause, le retour, le coût des recherches, les images répétées et le repli après perte. Aucune correction du compagnon en Fixe. Relecture partielle favorable sur trois virages de 0.9.2. La prise 0.9.3 montre encore un risque de fausse vitesse au retour. Prise 0.9.4 avec à-coups de pas pendant une perte brève. Comparer les reprises et les petites dégradations de la médiane en 0.9.5. |
| AP-LITE-014 | P0 | AP-LITE-010 à 013, AP-APP-002 et 003 | [Détecter les bords et exploiter la parallaxe de la pièce](SCENE_LITE.md). Dessiner les segments et jonctions dans toute l’image, suivre les arêtes confirmées, aider les reprises et limiter la latence. | **Implémenté, en validation sur téléphone**. Vérifier les bords sous plusieurs angles, l’absence de profondeur sur rotation pure, les doublons, le flou, les reprises et le coût avec et sans tracés. Mesurer l’aide au suivi sur la trajectoire, la stabilité de l’appui en Fixe et le retour. 0.9.4, 17 aides proposées, aucune utilisée. En 0.9.5, une confirmation sur neuf propositions pendant la vidéo en Fixe. Vérifier l’effet réel sur les reprises et le coût. La reconnaissance des catégories d’objets reste une piste. |
| AP-LITE-015 | P0 | AP-LITE-004, 009, 013, 014, AP-APP-003 | [Mémoriser les obstacles locaux en Libre](CARTE_LITE.md). Retenir les montants observés depuis plusieurs positions, contrôler le trajet complet, retirer les hypothèses contredites ou périmées, afficher la carte et journaliser les décisions. | **Implémenté, en validation sur téléphone**. Tester le contournement hors champ, une chaise déplacée, un passage étroit, le retour au point initial, le changement de mode, la perte et la reprise. Deux emplacements confirmés puis oubliés en Fixe sur 0.9.5. En [0.9.6](ESSAIS_097.md), certaines marges recouvrent le compagnon. En 0.9.7 vérifier la sortie progressive quand le corps est libre, l’arrêt si le corps est engagé et la disparition du signal de blocage. Le détour reste à tester en Libre. Aucun mouvement forcé. Écarter parquet, étagères hautes et observations uniques. Vérifier les faux positifs, le coût et la stabilité physique sur Redmi. |
| AP-APP-002 | P0 | AP-APP-001, AP-R01 et 22 | Distinguer les pertes du suivi et du rendu. Journal local automatique par lancement, chronologie par image et par mesure. Bouton de capture volontaire sans audio. | **En validation**. Refuser puis accepter, lire la vidéo avec interface, arrêter et relancer, confirmer le lien chronologique et le fichier distinct. Premier MP4 exploitable et journal sans perte sur 0.9.0 après une tentative vide. Prises exploitables de 120,4 s sur 0.9.1 et 158 s sur 0.9.2 puis 229,6 s sur 0.9.3 et 225,1 s sur 0.9.4, journaux sans perte signalée. Prises supplémentaires en 0.9.4 et 0.9.5 exploitables. Code 17 lu dans les quatre journaux 0.9.6. En 0.9.7 contrôler aussi le journal associé à la prise, les relances, la chauffe et le coût sur téléphone. |
| AP-APP-003 | P1 | AP-APP-002, AP-R25 | Superposer les traits de calcul et leur légende. Conserver les séries géométriques même masquées et reconstruire une image à un instant du journal. | **En validation**. Basculer sans réinitialiser la scène, filmer, retrouver les coordonnées dans le fichier, comparer la projection exportée et contrôler le coût dans chaque mode. Lite filmé sur téléphone en 0.9.0. Traces des comparaisons reçues en 0.9.1. Indicateurs de distance et de hauteur présents en 0.9.2. En 0.9.3 les mesures de virage sont présentes. La vue Tout et la mesure des arêtes sont confirmées en 0.9.4. L’essai 0.9.5 affiche Contours. En 0.9.6 la carte manquait dans Tout et certains contours 2D étaient remplacés. Vérifier [Tout en tête](ESSAIS_097.md), le cadran avec ses hypothèses, les chevrons, la superposition des lignes, le défilement et la légende sur appareil. Simulation observée en émulation, ARCore sur appareil compatible reste ouvert. |
| AP-APP-004 | P2 | AP-APP-001 | Ajouter un logo reconnaissable à l’application mobile. Icône adaptative et version monochrome, rappel sur le tableau de bord. | **Implémenté**. [Identité visuelle](UNIFIED.md#identité-visuelle-du-12-décembre-2026). Lanceur et menu vérifiés en émulation Android 13. Contrôler le thème sur le téléphone. |
| AP-APP-005 | P1 | AP-APP-002 | Identifier la version, le code et la session. Proposer le MP4 et son journal ensemble dans Drive, dans un dossier ou dans un ZIP. Mémoriser le dossier et l’accord de copie du lot. | **Implémenté, [vérification partielle](ESSAIS_097.md)**. Vidéo seule reçue en 0.9.6. Contrôler sur Redmi les deux noms et contenus jusqu’à la fin de chaque prise, plusieurs prises, reprise, refus, changement et révocation du dossier, fournisseur indisponible et journal coupé. Conserver les originaux. Une ancienne autorisation vidéo seule ne vaut pas accord pour les journaux. |
| AP-LITE-016 | P0 | AP-LITE-008, 009, 013 et 015 | Deux prises extérieures en Libre montrent de longues périodes hors champ et des placements impossibles. Guider le cadrage et chercher un premier appui visible admissible. | **Implémenté, [en validation](ESSAIS_097.md)**. Contrôler les tentatives de reprise après analyse tardive et rejeter les mesures périmées. Vérifier en déplacement, devant, derrière et hors écran. Préserver la zone de placement, les commandes en Fixe et le compagnon déjà placé. En 0.9.7, tester un rattrapage par le côté après trois pas cohérents avec une voie libre. Vérifier qu’une rotation seule ne le lance jamais. Chiffrer les pertes de suivi indépendamment de la visibilité. |
| AP-LITE-017 | P2 | AP-LITE-011 à 014, AP-APP-002, AP-R26 | [Étudier le recalage distant d’une observation passée](RECALAGE_DISTANT.md) en complément de l’apprentissage différé. | **Étude hors ligne réalisée, suite dans AP-V1-09**. Comparer les erreurs de retour et d’appui avec et sans correction datée sur des parcours mesurés. Vérifier le rejet des réponses périmées, inversées ou dupliquées et le fonctionnement hors connexion. Évaluer coût, qualité et confidentialité avant tout choix d’intégration. Voir les résultats V1 pour le déploiement. |
