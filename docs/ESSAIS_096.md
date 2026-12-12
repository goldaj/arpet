# AR Pet 0.9.6 · Essais en marche, cadrage et partage des vidéos

**12 décembre 2026** · [Code a032f46, build 17](https://github.com/goldaj/arpet/commit/a032f466e3687e175aa5c024dca71fcdc3ad54bc) · [Backlog](BACKLOG.md) · [Utiliser la copie sur Drive](DIAGNOSTIC.md#choisir-le-dossier-ou-reprendre-une-vidéo)

## Ce que montrent les trois essais

Les deux sorties en [0.9.4](SCENE_LITE.md) précèdent la carte de session. La prise intérieure en [0.9.5](CARTE_LITE.md) utilise le mode Fixe pendant toute la vidéo. Les journaux complets comportent respectivement 84 089, 59 621 et 78 652 événements, avec fin de session et sans perte ni rupture de séquence signalée. La lecture associe des échantillons des vidéos aux séries de mesures. Aucun média utilisateur ni identifiant de partage n’est publié.

| Fenêtre enregistrée | Mode | Solutions visuelles retenues | Repères faibles | Analyses tardives | Âge médian et 95e centile |
| --- | --- | --- | --- | --- | --- |
| Extérieur A · 147,8 s | Libre majoritaire | 158 / 919 (17,2 %) | 631 | 33 | 209 et 336 ms |
| Extérieur B · 120,9 s | Libre | 142 / 709 (20,0 %) | 427 | 49 | 229 et 370 ms |
| Intérieur · 115,1 s | Fixe | 468 / 736 (63,6 %) | 162 | 14 | 188 et 312 ms |

Ces chiffres portent sur les événements `lite.analysis` dont `elapsedMs` est compris entre `startMs` et `stopMs` de la capture. Le 95e centile est la valeur de rang supérieur de 0,95 × effectif. La latence inclut l’âge de l’image, la file et le calcul. Le taux de solutions ne mesure ni la justesse physique ni la cadence du rendu. Les différences de lieu, de mouvement, de mode et de version empêchent d’attribuer l’écart à une modification unique.

### Marcher en Libre

Sur les images de rendu Libre avec une position et une matrice de caméra du même rendu, la sphère nominale sort entièrement du champ sur **6 520 / 6 948** rendus en A et **4 664 / 5 298** en B. Pour vérifier ce calcul, transformer le point du compagnon à 24 cm au-dessus de l’appui par la matrice de vue de `lite.pose`. Comparer la distance signée à chacun des plans de la pyramide de vue au rayon de 24 cm. Exclure les rendus sans matrice correspondante. C’est une approximation au repos, indépendante des bonds et des bords du pelage. Le booléen `visible` autorise le dessin même si la boule est hors du cadre.

La caméra vise souvent le sol devant la marche. Le rattrapage radial peut laisser le compagnon derrière alors que sa distance au sol reste proche de 1,27 m en médiane. Aucun blocage de trajet signalé dans ces vidéos. Une seule arête en profondeur dans la première séquence, cinq dans la seconde, sans montant exploitable au rejeu. Les rues peu contrastées, le défilement et le flou sont des hypothèses à départager. Entre 28,7 et 42,7 s en B, aucune solution sur 87 analyses, dont trois tardives. Le délai explique donc une partie seulement des échecs.

### Se déplacer en Fixe

Sur les 5 968 rendus filmés, le centre animé est hors champ 2 489 fois, dont 708 derrière la caméra. Entre environ 8 et 49 s, la caméra s’écarte de la boule, y compris pendant des périodes de suivi du sol. Le point virtuel reste stable entre les neuf placements tactiles. Le réglage de hauteur change vers 55,9 s. Les rapprochements estimés à 0,11 m vers 96 s et à 0,18 m vers 105 s, avec une part de déplacement sans nouvelle solution, justifient un contrôle de l’échelle. Une ancre virtuelle inchangée peut encore glisser dans l’image si la caméra estimée dérive.

Les lignes fournissent 1 128 observations 3D pendant la capture. Neuf aides sont proposées, une corroborée vers 60,6 s sur quatre lignes. Deux emplacements sont confirmés vers 71,5 et 93,0 s puis oubliés après une interruption du suivi fiable. Impossible de valider le contournement à partir d’une vidéo en Fixe. Le bref passage en Libre avant la capture n’offre pas de trajet autonome significatif.

## Changements et limites du candidat

- **Cadrage.** Un chevron ambré indique le centre du compagnon hors champ. Le double chevron indique qu’il se trouve derrière l’objectif. La projection utilise la hauteur du centre animé. Le repère évite les commandes et le cadran. Il ne change ni l’appui ni la trajectoire. Les champs `lite.frame.offscreen` et `behind` sont distincts de la perte de vision. Sur les 5 968 projections intérieures rejouées, les 2 489 sorties de cadre sont retrouvées, dont les 708 centres derrière l’objectif.
- **Placement en Libre.** Avant le premier placement et après la commande Replacer, le rayon central reste prioritaire. Si l’appui se trouve hors de la plage préférée, une seule autre position peut être proposée sur l’anneau du centre de marche. Il faut une image fraîche et synchronisée, un appui dans la moitié centrale, de la place pour la sphère entière et un sol accepté. Les cinq épisodes extérieurs sans position comportent au moins une projection candidate sur les images enregistrées. Cela ne prédit pas la trajectoire qui aurait suivi. `lite.spawn` indique l’appui initial, le candidat, le décalage et le résultat.
- **Reprise après retard.** Une solution périmée est rejetée. Jusqu’à 450 ms d’âge, l’image seule et la pose estimée à l’exposition peuvent servir à une nouvelle paire du même flux. L’écart entre les images doit rester entre 40 et 350 ms. Les filtres vérifient également orientation, pas, translation, hauteur et qualité de l’ajustement. Une mesure de reprise doit rester à moins de 20 cm horizontalement et 10 cm en hauteur de la nouvelle estimation, sans promouvoir l’origine incertaine en mémoire. Le champ `lite.analysis.latePairNs` donne l’origine de la tentative, ou −1. Croiser avec `accepted` et `relative`. À latence inchangée, 17 puis 25 occasions de reprise auraient respecté les bornes temporelles. Le nombre de succès et le coût restent inconnus.
- **Diagnostic.** La version et le code installés figurent au menu, dans les deux noms et dans le journal. Le lecteur identifie aussi les blocs gzip récupérables et compte les sorties de champ, tentatives après retard et placements décalés. La copie du seul MP4 suit l’arrêt effectif de la capture. La synchronisation distante dépend du fournisseur choisi. Voir le [guide](DIAGNOSTIC.md).

## Piste différée pour l’apprentissage

Le propriétaire propose de poursuivre la collecte sur le téléphone au premier plan pendant qu’un serveur apprend sur des sessions déjà disponibles. Le premier essai pertinent serait de prédire la fiabilité d’une paire de vues à partir du mouvement, de la qualité d’image et des correspondances. Définir les bonnes réponses sur des trajets mesurés ou annotés. Un accord entre deux calculs issus des mêmes images ne suffit pas comme référence physique.

Séparer entraînement et évaluation par session et par lieu. Comparer les erreurs de projection, les faux recalages, les pertes consécutives, le temps de calcul, la chauffe et le volume transféré. Évaluer un modèle compact sur le téléphone avant toute activation et garder le suivi actuel disponible en repli. La préparation éventuelle de données d’entraînement doit rester distincte du partage de vidéos de diagnostic. Étudier l’isolation des ressources et le retour arrière avant d’envisager une infrastructure partagée. Aucun service distant, entraînement, transfert d’apprentissage ou modification de serveur dans cette version.

## Essai à refaire

1. Au début d’une marche, viser le sol près des pieds puis plus loin. Conserver la hauteur initiale de l’objectif. Vérifier le premier placement, le passage derrière et le retour du centre dans le champ en suivant le chevron.
2. En intérieur, rester en **Libre** avec **Tracés → Carte**. Passer lentement devant un pied de chaise sous deux angles puis sortir l’obstacle du cadre. Observer l’itinéraire, une attente éventuelle et l’oubli après déplacement de la chaise.
3. En **Fixe**, garder un détail du sol près de la boule. Avancer, se baisser, se relever, reculer et revenir à la position initiale sans toucher l’appui ni modifier la hauteur. Distinguer une sortie de champ d’un glissement sur la marque.
4. Arrêter la capture, vérifier la bonne destination et l’arrivée du MP4. Contrôler ensuite le nom et le code du journal correspondant. Tester une seconde capture après relance.

## Vérifications du 12 décembre 2026

Pour [le code du candidat](https://github.com/goldaj/arpet/commit/a032f466e3687e175aa5c024dca71fcdc3ad54bc), `bash tools/check-core.sh --audit`, les six tests du lecteur Python et `:app:assembleDebug :core:check :app:lintDebug` passent. Lint indique 0 erreur et 31 avertissements, notamment sur l’orientation, l’accessibilité et les chaînes de texte. Les vérifications JVM couvrent placement, reprise après retard, direction à l’écran, taille exacte des copies et erreurs de flux. APK local de test de 1 276 758 octets, même certificat que la 0.9.5, sans permission Internet ni microphone. Empreinte SHA-256 `d22880a507daa9fdf81276ac4ba62e5c97794930bddc8e8c5a2d9e293665cbfd`. La CI peut signer son propre exemplaire différemment.

Android 13 en émulation, empreinte du paquet installé vérifiée. Une séquence sur mire en Fixe traverse le bas du champ et passe derrière la caméra. Le chevron simple puis double reste visible au-dessus des commandes, avec le cadran Carte à gauche. Le MP4 H.264 sans son comporte 651 images en 544 × 960 sur 28,67 s. 16 226 événements, aucune perte ni rupture de séquence signalée, version contrôlée dans les 82 blocs gzip. La session comprend 378 rendus avec centre hors champ dont 53 derrière.

Après sélection d’un dossier de test local puis redémarrage de l’application, deux MP4 ont été copiés avec des empreintes identiques aux originaux. Les essais préparatoires ont aussi couvert le dossier déplacé, la désactivation automatique sur échec, l’oubli du dossier, la reprise manuelle, la copie ponctuelle et l’ouverture du dialogue Google Drive sans compte connecté. La disponibilité d’un dossier Drive inscriptible et le transfert distant restent à vérifier sur le téléphone. La mire et les données enregistrées ne valident ni la tenue de l’appui dans la pièce ni les trajets en extérieur.

Lors d’une nouvelle livraison privée, contrôler la CI, la signature locale et l’empreinte sur Drive. Une fois le nouveau fichier vérifié, mettre à la corbeille les anciens APK de test AR Pet du même emplacement. Conserver les autres données et fournir le lien du nouvel APK au propriétaire dans la conversation.
