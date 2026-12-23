# Retour sur six prises et candidate 1.0.0-rc.10

14 décembre 2026 · versionCode 28 · [Code de la candidate](https://github.com/goldaj/arpet/tree/63cf48b17803ccbab69b61cf4d1982638e854e3b) · [Contrôles sur téléphone](DIAGNOSTIC.md#campagne-100-rc10-du-14-décembre-2026) · [Travaux spatiaux](BACKLOG.md#suite-spatiale-de-la-rc8)

## Diagnostic

La pièce est régulièrement reconnue, mais la géométrie arrive par fragments. À l’arrêt de la dernière vidéo, l’application atteint 3 524 signatures d’apparence et 1 529 vues géométriques réparties en 34 zones. À la clôture du fichier de diagnostic, les compteurs atteignent respectivement 3 526 et 1 533, toujours sur 34 zones. Une même zone peut couvrir une partie d’un meuble, une zone peut être vide et plusieurs zones peuvent représenter le même endroit. Le nombre de vues ne donne donc ni le nombre de pièces, ni une proportion scannée. Les six recalages confirmés entre J et L ne donnent aucune prévision de l’ancienne carte exploitable dans les traces. Seule la base privée du téléphone contient les repères nécessaires pour reconstruire les zones entre elles.

L’archive des prises A à F a déjà servi à la [campagne précédente](ESSAIS_RC9.md). Six autres vidéos et leurs journaux, contrôlés par taille et empreinte, ont été étudiés dans l’ordre des lancements. Les vidéos ont fait l’objet d’un échantillonnage sur toute leur durée puis de vérifications ciblées. Les compteurs de la colonne « couverture » dénombrent les dessins évaluables avec au moins une sonde occultée. La valeur attendue dépend du point de vue. On ne peut pas en déduire une précision de segmentation.

| Prise | Version et durée approximative | Mesures sans point confirmé | Mesures avec plateau | Couverture positive | Constat |
| --- | --- | --- | --- | --- | --- |
| G | RC8 · 20 min 51 s | 2 668 / 3 053 | 0 | 35 / 3 137 | Habitacle et arrière-plan mobile. Centre rarement cadré en Libre. Ce lancement a un poids disproportionné en nombre d’images. Il ne valide pas le scan d’une pièce. |
| I | RC8 · 1 min 50 s | 181 / 239 | 0 | 0 / 2 098 | Plateau clair, pieds fins, siège. Le bord est visible vers 52 à 56 s. Le relief reste très incomplet. |
| H | RC8 · 49 s | 118 / 193 | 0 | 0 / 2 186 | Retour en Fixe. Sol, bord du meuble et réglages. La présence du compagnon dans le cadre ne prouve pas qu’il doive être caché. |
| J | RC9 · 3 min 07 s | 238 / 661 | 173 | 689 / 8 154 | Meuble bas en Fixe, passages vers 72–80 et 109–129 s. Plusieurs hauteurs concurrentes pour une même zone. Le masque revient par intermittence. Six changements de calibration avant la reprise de l’activité. |
| K | RC9 · 55 s | 120 / 210 | 0 | 24 / 2 627 | Dessus, objet posé et façade visibles. Aucun plateau géométrique retenu dans la fenêtre. La couverture se concentre vers 21–22 s. |
| L | RC9 · 2 min 02 s | 241 / 451 | 100 | 43 / 4 474 | Passage en Libre. Vers 90–94,5 s, le bord coupe visuellement la trajectoire de Moka. Un petit plateau décalé subsiste sur 19 mesures. Les 78 projections de cet intervalle sont vides. La couverture revient brièvement après une reprise de la parallaxe. |

Les prises J, K et L donnent respectivement 1 812 / 4 115, 771 / 1 264 et 1 380 / 2 380 projections vides. Le canal de plateau sémantique ne produit aucun pixel sur ces prises. Trois ajustements de paire seulement sur 1 322 analyses mesurées. Un masque vide, un masque à côté du compagnon et une profondeur située derrière lui sont trois situations distinctes. Les vidéos comportent déjà le rendu et les guides. Elles ne peuvent pas servir de nouvelles images brutes pour réinjecter un meuble dans la base.

## Ce qui s’accumule vraiment

| Prise RC9 | Expositions 3D du journal complet, préfixe compris | Sans rayon | Sans rayon ni repère localisé | Cumul à l’arrêt puis à la clôture | Zones à l’arrêt puis à la clôture | Recalages dans la vidéo | Prévisions |
| --- | --- | --- | --- | --- | --- | --- | --- |
| J | 779 | 355 | 307 | 754 → 779 | 20 → 21 | 3 | 0 |
| K | 217 | 126 | 91 | 1 002 → 1 006 | 25 → 25 | 0 | 0 |
| L | 523 | 302 | 273 | 1 529 → 1 533 | 34 → 34 | 3 | 0 |

Sur 1 519 expositions, 783 (51,5 %) n’apportent aucun rayon de profondeur à la carte, dont 671 sans repère localisé non plus. Le manque de contraintes communes entre les vues explique en partie la fragmentation. Les signatures d’apparence restent utiles pour retrouver le lieu. Le journal ne permet pas de trancher entre tous les raccords possibles sans les données privées de la carte.

Les compteurs de la pièce peuvent progresser avant le début ou après la fin du MP4. Après la reprise de J, le choix du lieu rattache 25 vues supplémentaires qui étaient provisoires à l’arrêt de la vidéo. Le journal rapporte les cellules de la zone courante. Une valeur finale nulle dans une zone ne démontre aucun effacement des autres. Ces totaux décrivent la collecte, sans certifier la justesse métrique de chaque point. Les anciens scans RC8 conservent leurs signatures. Ils ne contiennent pas le couple pose et profondeur nécessaire pour les transformer en scan 3D complet.

| Dernier état observé | Suivi | Fiabilité du relief | Appui au sol | Trajet |
| --- | --- | --- | --- | --- |
| Agrégat privé initial | 14 843 | 0 | 0 | 0 |
| J | 16 818 | 92 | 280 | 307 |
| K | 17 461 | 108 | 304 | 333 |
| L | 18 840 | 152 | 351 | 438 |

Les quatre compteurs progressent entre les prises. Un lancement Lite peut couvrir plusieurs enregistrements. La dernière lecture du nombre de sessions est 8. Le dernier exemple peut arriver après le dernier relevé périodique. Aucune erreur d’écriture d’apprentissage relevée. Les modèles prédisent des résultats mesurables. Ils n’entraînent pas de nouvelles catégories d’objets.

| Fin de L | Brier initial | Fréquence récente | Modèle proposé | Influence instantanée |
| --- | --- | --- | --- | --- |
| Suivi | 0,1089 | 0,2414 | 0,1125 | 0 % |
| Relief | 0,2596 | 0,2408 | 0,2218 | 54 % |
| Appui | 0,2226 | 0,1741 | 0,1559 | 52 % |
| Trajet | 0,2077 | 0,1728 | 0,1582 | 42 % |

Un Brier plus bas est préférable. Le suivi revient au calcul de base quand le modèle apprend moins bien. Les pourcentages reflètent le mélange de scores à un instant donné. En particulier, les 438 réponses de trajet comprennent des chemins envisagés, dont 62 réponses positives au total. On ne connaît pas le nombre de trajets réellement parcourus en RC9.

La relecture chronologique de douze lancements dédupliqués donne 35 482 paires de mesures et un Brier de suivi de 0,119450 au départ contre 0,119010 avec adaptation. La relecture des six lancements du modèle initial puis de J, K et L donne 18 837 paires contre 18 840 dans l’application. Les écarts de cadence et de durée des séquences empêchent d’assimiler cette simulation à la sauvegarde du téléphone. G apporte à lui seul 14 468 paires. Pour éviter la surreprésentation de ce trajet et le double comptage des trois prises récentes, la mise à jour conserve le modèle privé initial et lit en priorité l’état déjà appris sur l’appareil.

## Ce qui change dans Lite

- **Relief et repères.** La recherche locale conserve plusieurs points de vue séparés sur 2,6 secondes. Cette fenêtre sert au calcul de la parallaxe. Le stockage de la visite se poursuit jusqu’à sa fin. Les nouveaux rayons anonymes nécessitent trois lignes de visée antérieures suffisamment différentes en plus de la vue courante, des profondeurs compatibles et une hauteur plausible. Ils ne peuvent pas réfuter un volume à eux seuls. Les vues antérieures restent lisibles.
- **Raccord.** Lors d’une pause sans parallaxe, des directions visuelles réparties sur l’image et cohérentes après rotation ralentissent la perte d’un recalage déjà démontré. Un saut, une contradiction ou une durée trop longue l’invalident. La précision est évaluée aussi à la position de l’objectif. Un petit groupe de points lointains décrit parfois mal la rotation. La fiche de lieu, seule, ne fournit aucune transformation spatiale.
- **Mémoire pendant une visite.** Une séquence sans relief au démarrage reste archivée et peut rejoindre la première zone compatible. Après retour géométriquement confirmé, une cellule mature d’un passage antérieur de la même visite peut orienter un trajet. Elle doit avoir deux directions d’observation au moins, plus de huit secondes d’ancienneté et aucune contestation. Le journal sépare ces cas des visites antérieures. Le statut signale explicitement un recalage sans appui proche.
- **Consultation.** En ouvrant une carte, le téléphone compare des angles de zones anciennes sur le fil de travail de l’archive. Chaque paire doit fournir au moins sept correspondances avec profondeur des deux côtés. Deux couples indépendants espacés d’au moins 15 cm de chaque côté doivent donner des transformations concordantes. Seuls les raccords directs sont affichés. Les votes, les poses, la navigation et la base d’origine restent inchangés. Le travail de consultation est borné à un échantillon de 896 signatures et 180 propositions. Des rapprochements restent possibles en dehors de cet échantillon. Les zones vides sont comptabilisées à part. Les directions du groupe superposé sont celles de la zone de référence.
- **Occultation.** Si le sol ne suffit pas, la comparaison des points du décor estime l’erreur perpendiculaire aux lignes épipolaires. Au moins neuf correspondances et un nombre suffisant de détails au-dessus du sol sont requis. Le calcul est réservé aux niveaux de charge compatibles. Il n’agit que sur la paire de caméras de la stéréo. Les bords haut et bas d’une façade sont confrontés à l’hypothèse d’un motif au sol. Les petits trous intérieurs peuvent être complétés si les profondeurs alentour, les classes et la luminance restent cohérentes.
- **Pause après mouvement.** Le rendu peut reprendre des pixels statiques pendant 6,5 secondes au maximum avec contrôle photométrique à chaque nouvelle vue. Les pixels gardent la date de leur source pour l’expiration, même si leur projection change. Un trou de suivi, un changement d’apparence ou une classe mobile invalident la reprise. Un passage interpolé, une prédiction de carte ou un masque de personne ne peut pas alimenter cette mémoire. Les seuils de fraîcheur du rendu et le contrôle séparé d’une caméra posée restent en vigueur.
- **Hauteur.** Le curseur en direct prépare la nouvelle valeur. Fermer annule cette modification. Appliquer ou recaler déclenche volontairement la calibration, y compris à valeur inchangée. Le réglage initial du tableau de bord reste direct. Le mode Fixe conserve la position et le cap du compagnon.
- **Apprentissage.** Les mesures de chaque prise évaluent le score effectivement appliqué avant de connaître le résultat. Elles séparent les trajectoires proposées et les segments de marche revérifiés. Un mouvement simulé ou une carte simplement réaffichée ne suffit plus à récompenser une marche. Deux observations récentes du sol ou de l’obstacle sont nécessaires. La fin de la vidéo demande aussi une sauvegarde asynchrone des poids. Désactiver l’apprentissage et l’effacer restent possibles.

## Comparaisons reproductibles

[Protocole RC9 et jeux de référence](ESSAIS_RC9.md) · [Commandes et sources des données](DEVELOPPEMENT.md) · [Nouvelle recette](DIAGNOSTIC.md#campagne-100-rc10-du-14-décembre-2026)

Même ordre des six scènes RGB-D et initialisation vierge pour chaque parcours. Les 1 614 vues représentent 100 267 552 tests de profondeur du compagnon, dont 57 976 243 masquages attendus selon le protocole. Les trois mesures ci-dessous n’ont pas le même dénominateur. La couverture se rapporte aux occultations attendues. La colonne derrière compte les pixels masqués alors que le décor se trouve au moins 10 cm plus loin que le plan testé, rapportés à tous les masquages appliqués. La dernière colonne donne séparément les décisions sur des points proches du sol. Ces cas peuvent se recouper.

| Poses et version | Couverture correcte | Décor derrière | Masquages près du sol |
| --- | --- | --- | --- |
| Référence RC9 | 26,91 % | 1,68 % | 258 386 |
| Référence RC10 | 29,32 % | 1,85 % | 315 250 |
| Perturbation par axe de 9 mm, RC9 | 16,31 % | 1,67 % | 159 739 |
| Même perturbation, RC10 | 21,48 % | 1,83 % | 229 824 |

**Arbitrage à revoir sur téléphone.** La couverture gagne 2,41 points avec les poses fournies et 5,17 points avec l’erreur simulée. La hausse des masquages à tort et des décisions proches du sol est mesurable. Sur les poses fournies, 128 des 231 détections de mobilier restent utilisables. Le gain de couverture vient du calcul de profondeur. Le nombre de catégories du réseau n’a pas changé. Sur une scène de bureau, la couverture passe de 15,73 à 15,35 %. Sur la scène de sol très peu couverte, la première variante perturbée donnait 4,77 % de masquages avec le décor derrière. Exiger des détails au-dessus du sol ramène ce taux à 1,38 % sur cette variante. Les scores ne valent pas une validation physique.

**Arrêt devant un plateau synthétique.** En vérifiant plus de la moitié de 49 sondes du corps derrière la table, la pause passe de 17/35 à 35/35 vues, la légère rotation de 19/35 à 35/35. Aucun échantillon devant la table n’est masqué sur ce parcours. Les essais avec changement de matériau ou passage mobile laissent quelques sondes isolées sans classification. Sur une autre trajectoire avec une classification intermittente livrée 440 ms plus tard, le centre est masqué 21/27 fois avec pose exacte, 16/27 avec 9 mm et petite erreur angulaire, seulement 7/27 avec 18 mm et erreur angulaire doublée. Le test négatif du panneau peu contrasté à plat reproduit 146 pixels erronés sur le code RC9. La nouvelle comparaison les retire mais réduit aussi la détection positive du panneau bas de 20 484 à 15 666 pixels sur 151 748.

**Raccords.** Deux flux entrelacés et indépendants, 781 requêtes. Le critère d’erreur est une autre scène, 16 cm de translation ou 0,09 radian de rotation. La variante perturbée retire les profondeurs stéréo initiales sur une exposition sur deux et modifie chaque axe de 9 mm au maximum.

| Variante | RC9 | RC10 | Erreurs RC10 |
| --- | --- | --- | --- |
| Poses de référence | 352 | 376 | 0 |
| Profondeur raréfiée et poses perturbées | 319 | 327 | 0 |

La première variante à fenêtre étendue acceptait un mauvais raccord avec bruit. Le contrôle de l’erreur à l’objectif l’écarte. Aucune correspondance interscène acceptée sur ces essais. En régime perturbé, les vues espacées ajoutent 1 061 rayons, dont 1 015 avec profondeur de référence. L’écart médian est de 4,1 cm et 78 dépassent 16 cm. Elles fournissent des rayons à 237 des 932 expositions initialement vides. Les expositions des deux flux ne représentent pas deux visites indépendantes d’un logement. Les résultats ne renseignent pas la proportion de la pièce réellement reconstruite.

## Suite

Rejouer les trois passages de J, K et L avec les deux positions du compagnon, derrière puis devant le même meuble. Priorité aux limites de la façade, au sol visible sous le meuble, au retour après une perte et à l’ombre. Vérifier les vues superposées sur l’appareil et les compteurs d’appui après fermeture puis réouverture de Lite. Suivre la fluidité et la latence des paires sur le téléphone. Si le contact au sol se dégrade, réduire d’abord l’extension aux bords dont le fond est ambigu. Les tests de trajets doivent distinguer un trajet effectivement revérifié, un trajet envisagé et une absence de mesure. Le serveur et les autres services n’ont reçu aucune modification.

## Vérifications du 14 décembre 2026

Contrôles locaux sur le [code 63cf48b](https://github.com/goldaj/arpet/commit/63cf48b17803ccbab69b61cf4d1982638e854e3b). La [procédure de compilation et de relecture](DEVELOPPEMENT.md#mise-à-jour-privée-du-14-décembre-2026) sépare le banc, l’APK standard et les entrées privées.

- Audit du moteur et de Lite réussi avec `bash tools/check-core.sh --audit`.
- Gradle a validé `:core:check`, `:app:lintDebug`, `:app:assembleDebug`, `:app:assembleDebugAndroidTest`, `:app:lintRelease` et `:app:assembleRelease`.
- Sur émulateur, 17 contrôles Android réussis, dont 5 sur l’archive, 10 sur le cycle de perception et 2 sur la segmentation. Les contrôles incluent la lecture de l’ancien format, le début de visite sans profondeur, la consultation sans modification des données et les marqueurs d’apprentissage.
- Mise à jour de la RC9 privée vers la RC10 signée sans désinstallation sur émulateur. Ouverture de l’accueil, de **Mes cartes 3D** et retour sans autorisation caméra. Vérification du paquet par `tools/check-package.py` avec la version précédente, la configuration privée, l’archive et le modèle initial.
- APK privé de 24 480 936 octets, SHA-256 `d8b4d9175b98bc54aa416ade8f81f621ad3af12038e4cd2290bff2439098a6c0`. Aucun média ou journal de l’utilisateur n’est publié dans ce dépôt.

Aucun essai sur le téléphone du propriétaire ne confirme encore le rendu ou la fluidité de cette candidate.
