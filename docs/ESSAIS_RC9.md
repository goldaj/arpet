# AR Pet 1.0.0-rc.9 · Ce que Moka retient d’une visite à l’autre

**14 décembre 2026 · Android · code 27** · [Code de la candidate](https://github.com/goldaj/arpet/commit/ab5ed52245f76bf3ea077c8e6d3d1dc6885c0e24) · [Protocole sur téléphone](DIAGNOSTIC.md#campagne-100-rc9-du-14-décembre-2026) · [Reproduire](DEVELOPPEMENT.md#mise-à-jour-privée-du-14-décembre-2026) · [SP-01 à SP-20](BACKLOG.md#suite-spatiale-de-la-rc8)

L’essai le plus révélateur reste la table basse. La RC8 pouvait retrouver le lieu et détecter un plateau tout en dessinant Moka devant. La RC9 vérifie sa profondeur depuis plusieurs positions, transporte le relief jusqu’au rendu et distingue les passages libres des parties solides. Sur six séquences RGB-D, la couverture du premier plan progresse de **20,62 à 26,91 %**. La majorité des masquages attendus manque encore sur ce banc. Le retour sur téléphone est indispensable.

Deux mémoires se complètent. La géométrie appartient à chaque lieu choisi. Quatre petits modèles apprennent aussi pendant les visites sans nom, dans toutes les pièces. Ils évaluent le suivi, la crédibilité du relief, le sol où se poser et les trajets. Les vidéos restent facultatives.

## Les six prises de la RC8

Les trois nouveaux films ont été examinés séparément par échantillonnage, avec des retours ciblés sur les passages difficiles. Les mesures de ce tableau portent sur l’intervalle d’enregistrement de chaque journal. Elles complètent [l’analyse des trois premières prises](RETOUR_RC8.md). Les lettres ne codent aucune identité de lieu. Une même table peut produire de multiples occurrences.

| Prise | Ce qui attire l’attention | Vues affichées ou attribuées | Analyses de relief | Occurrences fixes avec distance utilisable |
|---|---|---:|---:|---:|
| A · 2 min 18 | Parois proches, contours et reflets | 60 → 208 | 580 | 1/4 |
| B · 1 min 30 | Hauteur au plancher logiciel vers 49–57 et 58–63 s | 220 → 382 | 173 | 9/18 |
| C · 7 min 19 | Plateau traversé par la ligne de vue, sans effet au rendu entre 310 et 314 s | 385 → 1 365 | 1 079 | 46/84 |
| D · 3 min 56 | Placements en Fixe, passage en Libre vers 50 s. Sol carrelé, table, grands dégagements | 1 520 → 1 977 | 938 | 52/92 |
| E · 1 min 01 | Sélection vers 4 s, rotation puis vues plongeantes sur le mobilier. Moka souvent hors champ | 2 049 → 2 191 | 139 | 6/9 |
| F · 2 min 22 | Écran, rayonnages, porte, canapé et plantes. Lieu suggéré avant le choix vers 51 s | 2 363 après attribution → 2 627 | 391 | 18/25 |

- **C.** Avec `tools/check-space.py`, les 20 mesures sur ces quatre secondes signalent un plateau. Sur 13, le rayon vers le centre passe au moins 3 cm à l’intérieur du contour estimé. Sur les 123 tentatives de projection, 74 sont vides. Aucun des 210 rendus évaluables n’indique de couverture. Une intersection calculée ne suffit pas à prouver que le dessus occupe toute la surface ni que son bord est au bon endroit.
- **D.** La table est reconnue 68 fois, avec 46 distances jugées utilisables. Aucune des 938 analyses ne fournit de plateau. Sur les 58 expositions étiquetées « table » associables à une mesure, 51 n’ont aucun point vérifié. Le décalage médian de ces résultats approche 484 ms. Élargir simplement une silhouette aussi tardive risquerait de cacher le mauvais côté.
- **E.** Dans 38,3 % des mesures de pose, la hauteur estimée atteint au moins 2,35 m pour une borne de 2,40 m. Cette proportion vaut 20,2 % en D et 17,1 % en F. Une dérive est plausible. Aucune règle graduée ne donne la hauteur physique dans ces films.
- **F.** Avant le choix, le signal de reconnaissance est positif 172 fois. Le brouillon contient 173 vues utilisables sur 179 au moment de l’attribution. La croissance du compteur confirme la collecte. La RC8 conservait des signatures d’apparence. Impossible de reconstituer fidèlement les positions métriques des 2 627 vues à partir de ces signatures ou d’un écran filmé avec des tracés.

Sur D, E et F, **979 des 1 468 analyses** n’ont aucun point confirmé par un autre angle. Parmi les 126 occurrences fixes, une seule fournit une distance stéréo seule et aucune ne combine stéréo et appui. Les autres distances exploitables reposent sur le bas de l’objet ou une borne. Le délai médian des analyses de relief vaut respectivement 169, 177 et 173 ms. Moka a son centre dans l’image sur 79,0 %, 17,8 % et 16,1 % des projections de centre. Les fractions de rendus évaluables avec couverture positive sont de 905/9 936, 3/629 et 26/1 432. Ces compteurs ne mesurent pas la justesse visuelle.

## Apprendre dans toutes les pièces

L’ancien prédicteur de perte de suivi, entraîné hors ligne, reste la première référence. En Lite, `SessionLearning` ajuste séparément quatre régressions logistiques de neuf coefficients chacune. Une prédiction est datée, comparée au résultat ultérieur, puis utilisée pour mettre à jour le modèle. Une cible hors champ ou indécidable ne fournit aucun verdict.

| Modèle | Ce qui fournit la réponse | Effet permis |
|---|---|---|
| TRACK · suivi | Acceptation ou perte de la mesure visuelle suivante | Pondérer le risque d’interruption du suivi |
| DETECT · détection | Un autre angle retrouve la profondeur ou voit nettement à travers | Trier les candidats de relief incertains. Aucune confirmation géométrique par le modèle seul |
| PLACE · placement | Des mesures ultérieures vérifient le sol, ou un volume incompatible | Classer les appuis en Libre et avertir en Fixe. Un toucher explicite conserve la priorité |
| ROUTE · marche | Contrôle du sol en chemin et à destination, progression ou obstacle rencontré | Départager des trajets admissibles. Les collisions, le rayon et l’attente gardent la priorité |

Le modèle commence en observation. Il lui faut au moins 24 réponses, trois de chaque signe et des exemples récents des deux types. Il doit battre à la fois le calcul initial et la fréquence récente. Si cet avantage disparaît, l’influence retombe à zéro. L’ajustement reste plafonné. La géométrie des pièces, les pixels et les positions ne figurent pas dans les **560 octets** de poids et compteurs. Le téléphone sauvegarde ces données dans son stockage privé, périodiquement et à la fermeture de la scène. **Réglages → Voir l’apprentissage de Moka** indique quels modèles agissent. La remise à zéro laisse les lieux intacts. Le compteur de sessions et le nombre de réponses exploitables sont deux mesures différentes.

**Démarrage de la mise à jour privée.** Les six lancements RC8 ont été dédupliqués et relus dans l’ordre, avec reconstruction de l’état entre les lancements. Sur 14 843 paires consécutives, le score de Brier du suivi passe de 0,118844 à 0,118407 avec 9 011 prédictions modifiées. Le gain est faible. Seul TRACK reprend ces résultats. Les anciens journaux ne contiennent pas le détail indépendant nécessaire aux trois autres modèles. Ils commencent sur le téléphone. Aucun poids de scène publique ou synthétique n’est incorporé.

**Contrôle indépendant du mécanisme.** Six séquences RGB-D, état initial vierge, dans l’ordre du tableau ci-dessous. Scores récents à la fin de la dernière séquence, calculés avant apprentissage de chaque réponse. Plus le score de Brier est faible, mieux la probabilité prédit la réponse observée.

| Modèle | Positives / réponses | Calcul initial | Fréquence récente | Modèle proposé | Prévisions ajustées |
|---|---:|---:|---:|---:|---:|
| DETECT | 590/607 | 0,0687 | 0,0534 | 0,0527 | 58 |
| PLACE | 1 035/1 532 | 0,2905 | 0,2218 | 0,1993 | 1 226 |
| ROUTE | 365/1 048 | 0,1940 | 0,2467 | 0,1761 | 565 |

Les résultats de ce banc proviennent de la stéréo ultérieure. Les prévisions ajustées ne comptent ni des décisions différentes ni des collisions évitées. Il reste à observer les vrais trajets de Moka. DETECT apprend la fiabilité d’une mesure de relief. Les catégories visuelles du segmentateur restent celles du modèle embarqué.

## Retrouver un lieu et réviser son contenu

**Acquisition.** Une fiche existante conserve ses signatures 2D et continue d’être proposée. En RC9, la recherche des vues antérieures continue après sélection manuelle. Chaque analyse géométrique retenue rejoint sa propre exposition avec pose, calibration, recadrage, qualité et mesures. Les images de caméra restent hors de la base. Les repères se collectent sur toute la visite, sans quota temporel ou d’angles. Ce flux échantillonné dépend de la cadence, du flou et de la disponibilité de la pose. Une arrivée de segmentation ne crée aucune seconde observation de la même exposition.

**Attribution.** Sans choix initial, le brouillon reste en mémoire. Le choix au cours de la visite ou à l’arrêt de la vidéo rattache aussi les premières vues. Un arrêt forcé du processus avant ce choix peut perdre le brouillon. Une fois la fiche attribuée, les observations sont écrites dans la base privée. Une rupture de suivi ou un recadrage incompatible garde des zones séparées jusqu’à un raccord vérifié. L’oubli du lieu enlève aussi ses dérivés 3D.

**Retour.** Une ressemblance visuelle lance la recherche de correspondances métriques. La comparaison rejette les transformations peu cohérentes et vérifie leur reprojection. Deux vues distinctes doivent confirmer le raccord. Les données de la visite actuelle ne peuvent pas servir de souvenir antérieur. La fermeture de boucle module une correction future de la caméra, au plus 1,8 cm par application. Le mode Fixe conserve la position et le cap de Moka. Un changement important du décor ou une dérive de pose peut justifier un refus de rattachement.

**Changements.** La mémoire distingue les directions et les hauteurs d’observation. Une rafale dans le même secteur de la même visite n’ajoute pas de votes identiques. Les confirmations répétées augmentent le poids. Une observation qui passe clairement à travers un ancien volume suspend son usage prédictif. Une surface cachée ou sortie du champ ne le contredit pas. La révision demande deux votes pour un objet mobile, trois pour le mobilier ou les surfaces ordinaires et quatre pour la structure. Les poids diminuent aussi avec l’ancienneté. Trois confirmations d’une autre catégorie peuvent remplacer celle d’une partie. Les seuils restent des choix d’ingénierie à confronter à la réalité.

**Utilisation.** Une hypothèse ancienne peut favoriser un trajet ou inciter à éviter un volume après recalage. Elle ne crée aucun masque devant Moka, ne déplace pas l’ancre et ne rend pas à elle seule un passage praticable. Les personnes sont exclues des repères durables quand elles sont identifiées. Les regroupements de points peuvent suggérer un meuble déplacé. Une housse et le canapé qu’elle couvre restent difficiles à distinguer. Deux chaises semblables peuvent aussi être confondues.

**Consultation.** Depuis **Mes cartes 3D** à l’accueil, ou la gestion des lieux dans Lite, faire pivoter et agrandir la carte, passer en vue du dessus ou changer de zone. Il s’agit d’un nuage de repères colorés avec date, incertitude et directions observées. Les zones vides sont inconnues. Le compteur de directions ne donne pas une fraction de la pièce reconstruite.

### Recalage sur le banc RGB-D

Six séquences publiques en positions connues, divisées en vues alternées d’archive et de requête. Le banc recherche également parmi les autres séquences. Les poses connues rendent l’essai plus facile qu’une vraie revisite. Un raccord erroné dépasse 16 cm ou 0,09 rad. Les temps sont mesurés sur PC en mémoire, hors SQLite.

| Séquence | Requêtes confirmées | Erreur p95 des confirmations | Durée p95 |
|---|---:|---:|---:|
| cabinet | 19/91 | 6,0 cm | 1,34 ms |
| office | 149/215 | 3,6 cm | 2,31 ms |
| floor | 20/121 | 1,1 cm | 1,41 ms |
| desk | 20/63 | 1,4 cm | 1,29 ms |
| verification | 137/191 | 4,1 cm | 1,90 ms |
| large | 7/100 | 8,1 cm | 0,63 ms |

**352/781** confirmations. Aucun dépassement de seuil parmi ces confirmations et aucun raccord sur une séquence de contrôle différente. Les 429 refus ou absences de confirmation limitent fortement le réemploi. Sur la révision intermédiaire, chercher huit vues donnait 215 confirmations, chercher directement vingt-quatre en donnait 216 et coûtait plus cher. Essayer d’abord huit puis étendre en cas de besoin en donnait 350, avant les derniers ajustements stéréo. Sur téléphone, la seconde recherche est limitée par un budget de lecture. La cadence en situation réelle reste à vérifier.

## Profondeur, occultations et passages

La RC9 corrige les erreurs relatives de deux vues à l’aide du sol avant de trianguler. Cette correction locale laisse la caméra de suivi intacte. Des vues supplémentaires contrôlent la profondeur. Pour un plateau probable, le dessus est comparé au sol et à des profondeurs intermédiaires par accord de texture. La surface conserve ses zones mesurées sur une grille de 8 × 8 et ses ouvertures. La projection tient compte du contour, de la profondeur optique et de l’âge de la source. Une silhouette arrivée en retard ne peut rajeunir la géométrie. Les mêmes volumes distinguent un pied à contourner, un meuble trop bas ou un abri assez haut avec un passage vérifié. Sur le cas de refuge contrôlé, 23 essais sur 24 réussissent.

### Reproduction d’une table basse

`TableOcclusionTest` reproduit le mécanisme de la prise C dans une scène calculée. Le téléphone virtuel contourne une table à 68 cm de hauteur puis revient. Il y a 27 positions évaluables sur 30. Avant la correction de la paire et du plateau, le centre n’était jamais masqué dans la reproduction, même avec la catégorie continue. Le tableau indique les résultats sur le code actuel.

| Erreur de position et de rotation simulée | Catégorie table | Centre caché | Ombre cachée | Corps, points cachés / attendus |
|---|---|---:|---:|---:|
| Aucune | Absente | 16/27 | 23/27 | 1 028/1 485 |
| Aucune | Continue | 27/27 | 27/27 | 1 428/1 485 |
| Aucune | Une vue sur quatre | 25/27 | 25/27 | 1 349/1 485 |
| Aucune | Une vue sur quatre, retard de 440 ms | 20/27 | 23/27 | 1 147/1 485 |
| Jusqu’à 9 mm par axe et environ 0,2° | Même retard | 16/27 | 18/27 | 719/1 485 |
| Jusqu’à 18 mm par axe et environ 0,4° | Même retard | 7/27 | 10/27 | 404/1 498 |

Aucun faux masquage au point témoin placé devant. Jusqu’à onze erreurs hors du bord selon le scénario. L’erreur de pose et le délai des silhouettes restent deux facteurs déterminants. Aucun de ces chiffres ne constitue une relecture complète des images brutes du téléphone.

### Comparaison RC8 et RC9 sur profondeur mesurée

Les 1 614 vues du [banc RGB-D de la TUM](https://cvg.cit.tum.de/data/datasets/rgbd-dataset/download) ont été relues aux mêmes positions. `ReliefReplay` compare le corps virtuel de 0 à 66 cm de haut pour des profondeurs de 1 à 3 m, tous les 25 cm. Un premier plan attendu se trouve à au moins 9 cm du sol et plus de 10 cm devant le corps. La dernière colonne indique la part des masquages où le relief de référence est plus de 10 cm derrière. Les dénominateurs diffèrent.

| Scène | Occurrences de mobilier avec distance utile | Couverture du premier plan | Masquages à tort derrière |
|---|---:|---:|---:|
| cabinet · 229 vues | 9 → 9 sur 15 | 15,61 → 17,00 % | 0,93 → 1,60 % |
| office · 430 vues | 52 → 50 sur 82 | 26,13 → 32,95 % | 1,39 → 1,38 % |
| floor · 245 vues | 0 sur 0 | 0,66 → 0,69 % | 0,88 → 1,27 % |
| desk · 126 vues | 3 → 3 sur 7 | 9,77 → 15,73 % | 1,05 → 0,75 % |
| verification · 382 vues | 22 → 30 sur 40 | 23,56 → 32,53 % | 2,20 → 2,11 % |
| large · 202 vues | 36 → 36 sur 87 | 9,55 → 9,92 % | 5,36 → 5,64 % |
| **Ensemble pondéré** | **122 → 128 sur 231** | **20,62 → 26,91 %** | **1,68 → 1,68 %** |

Sur 57 976 243 points de premier plan attendus, 11 956 470 puis 15 602 573 sont bien masqués. Le nombre d’erreurs derrière augmente de 205 662 sur 12 243 367 à 269 037 sur 15 984 064. La stabilité du pourcentage arrondi cache cette hausse. Les cas « cabinet » et « large » demandent une attention particulière. Sur « floor », une base de siège à environ 16 cm produisait des plateaux. Le seuil de 18 cm pour les dessus la maintient parmi les volumes bas. Le nombre de vues avec un faux plateau passe de 82 à 0 sur cette série intermédiaire de 245 vues.

### Hauteur

Le premier réglage inertiel freinait aussi les vraies flexions. L’audit d’orbite a détecté une erreur relative de taille de 9,6 % sur un cas dont la limite de test est 9,5 %. Le contrôle final cible les dérives vers les butées et les sauts incompatibles avec une immobilité mesurée. La même orbite revient à 2,6 %, comme en RC8, et à 3,9 % à mi-cadence. Une perturbation synthétique de 52 cm laisse 8 cm d’écart. Une flexion de 1,18 m et une remontée de 45 cm restent suivies. Sur les anciennes mesures D à F, 117 des 3 725 intervalles exploitables changeraient de plus d’un centimètre isolément. Il manque la rétroaction du suivi suivant pour en déduire une trajectoire corrigée.

## Deux autres réseaux évalués hors du téléphone

Les essais exploratoires ont utilisé uniquement les séquences publiques. Les modèles et leurs données ne font pas partie de la livraison. Les temps ci-dessous viennent du PC et ne prédisent pas la cadence du téléphone.

- **SP-10, catégories intérieures.** [SegFormer B0 ADE quantifié](https://huggingface.co/Xenova/segformer-b0-finetuned-ade-512-512), révision `d3e5499`, 160 × 224, 38 à 44 ms de médiane selon la série. Parmi 36 images relues manuellement, sur six catégories communes et hors cas ambigus, les bonnes présences passent de 4 à 12, les fausses de 2 à 5 et les absences injustifiées de 29 à 21. Avec un seuil de 120 pixels à plus de 0,64, seuls 49 des 170 objets de mobilier obtiennent une distance utile sur l’ensemble du banc, contre 122/231 sur la référence intermédiaire. La couverture baisse de 23,57 à 22,45 %. Aucun remplacement. [Conditions de diffusion du modèle d’origine](https://github.com/NVlabs/SegFormer/blob/master/LICENSE).
- **SP-11, profondeur monoculaire.** [Depth Anything V2 Small quantifié](https://huggingface.co/onnx-community/depth-anything-v2-small), révision `4472b73`, 140 × 210, 103 à 123 ms. Calage robuste en profondeur inverse sur au moins neuf appuis vérifiés, exclusion des pixels de calage pour le calcul d’erreur. Seulement 469/1 614 vues exploitables. Erreur moyenne absolue de 16,34 cm, de 32,04 cm aux bords. Sur ce sous-ensemble la couverture passe de 30,66 à 81,26 %, mais les masquages erronés derrière passent de 1,03 à 3,08 %. Près d’un bord sur deux présente plus de 20 cm d’erreur. Cette sortie ne commande donc pas l’occultation.

## Délai du correcteur et travail restant

Les journaux des trois nouvelles prises contiennent 2 713 résultats du correcteur ARP3 déjà en service. 294 sont appliqués et deux sont trop anciens. Les autres ne justifient pas tous une correction. Le temps aller-retour médian des réponses retenues est de 40 à 41 ms, le calcul serveur d’environ 1 ms et l’âge médian à la décision de 184 à 195 ms selon la prise. La mesure locale est déjà ancienne quand le serveur reçoit la requête. La priorité est de mesurer ce délai complet sur téléphone en RC9. La recherche de vues supplémentaires a été comparée localement. Un avantage du transfert des cartes au serveur reste à démontrer. La RC9 conserve le service existant et le fonctionnement hors ligne. Aucune intervention sur les services de production.

La prochaine [recette physique](DIAGNOSTIC.md#campagne-100-rc9-du-14-décembre-2026) doit distinguer une erreur de pose au point bas, une vraie absence de relief et une projection décalée. Comparer les visites avant et après déplacement du même objet. Surveiller la cadence, l’échauffement, le temps de recherche et la taille de la base après plusieurs longues visites. Le banc n’établit ni la précision sur le téléphone, ni l’identité de chaque meuble, ni une occultation continue des personnes.

## Contrôles de livraison

- Audit complet du moteur avec `tools/check-core.sh --audit`, contrôles Gradle, 65 tests Python des outils et 12 du service réussis. Lint debug et release sans erreur, neuf avertissements existants sur les orientations et les ressources.
- Émulateur Android 13 isolé, 15 contrôles instrumentés réussis. Reprise des anciennes fiches, brouillon de 35 vues au-delà de douze secondes, rattachement du début de visite, réouverture et oubli, sauvegarde et remise à zéro, cycle de perception et quatre images publiques. Un premier passage sous charge avait dépassé la limite d’âge d’une silhouette. Le cas isolé et les suites suivantes réussissent sans relâcher ce délai.
- Passage de la RC8 signée à la RC9 signée sur cet émulateur, même paquet et même signataire. Ouverture et fermeture des cartes depuis l’accueil sans accès caméra. Version non débogable, trois modes, lanceur unique, configuration privée, reprise chiffrée antérieure et agrégat contrôlés. Les compilations publiques ne contiennent ni données de visite ni poids privés.

APK privé de 24 464 552 octets. SHA-256 `b2237c69716cfb757cbde1d27b7270fe6291a96761af913b4749ce9130961fe6`.
