# Carte locale et déplacements en mode Libre

**12 décembre 2026 · AP-LITE-015, AP-LITE-014, AP-LITE-013 et AP-APP-003 · [code 0.9.5-dev, version 16](https://github.com/goldaj/arpet/commit/cd77f1d3aed959bbe3f01eb440a34561154805a6) · [Backlog](BACKLOG.md)**

**Retour sur téléphone** · [Prise intérieure en 0.9.5 et deux marches antérieures](ESSAIS_096.md). La mémoire a confirmé deux emplacements pendant la vidéo en Fixe. Le contournement en Libre reste à éprouver.

Le propriétaire propose de retenir progressivement la topographie de la scène en Libre pour contourner les obstacles et limiter le glissement. La 0.9.5 expérimente deux usages distincts de la géométrie. La carte au sol sert au choix des trajets. Les arêtes récemment triangulées peuvent corroborer une mesure de caméra. La présence physique reste à vérifier.

## Lire la carte

Ouvrir **AR Lite → Tracés → Carte**. Chaque cercle du cadran vaut un mètre. Le triangle turquoise représente la caméra, le point jaune le compagnon et les marques roses les obstacles estimés. L’avant de la caméra se trouve en haut. Une flèche jaune au bord indique que le compagnon dépasse les trois mètres du cadran. Le cadran est indépendant du rayon de promenade. Les obstacles hors champ restent visibles dans les limites de la carte. Le gris du pourtour signale un suivi visuel incertain. Les zones vides sont inconnues.

Le compagnon conserve sa position et son cap en Fixe. Un toucher sur le cadran ne place aucun objet. Le passage à Libre réutilise la mémoire de la scène. Les trois autres filtres restent disponibles. Les détails de **Mesures** défilent pour laisser une plus grande partie de la caméra visible.

## Construction et oubli

- Des montants doivent être vus en 3D sur au moins quatre observations géométriques avant de devenir candidats. Ils doivent traverser la zone de hauteur du compagnon. Les lignes du parquet, un bord horizontal isolé, un rebord en hauteur et une seule détection ne suffisent pas.
- La carte fusionne des empreintes proches. Deux confirmations distantes d’au moins 90 ms et de 6,5 cm de mouvement de caméra rendent l’empreinte active. La carte contient jusqu’à 32 hypothèses. Les seuils restent expérimentaux.
- En Libre, la marche utilise ensemble les obstacles ponctuels existants et la carte. Les contrôles portent sur les positions et le chemin complet. Le rayon d’exclusion autour d’un montant est de 43,2 cm, marge comprise. Le moteur peut choisir un détour ou attendre. Un nouveau relevé qui recouvre le compagnon ne doit provoquer aucune téléportation.
- Un candidat disparaît après 1,6 s. Une empreinte confirmée reste utilisable 14 s ou 30 s après trois observations indépendantes. Deux nouvelles perspectives sur une ligne au niveau du sol qui traverse l’empreinte peuvent l’invalider. Une absence de détection seule ne prouve aucun dégagement.
- Les observations s’effacent à la fin de la scène, au réétalonnage, lors d’une rupture du flux ou d’un changement de repère. Deux secondes sans pose visuelle exploitée suffisent à invalider la carte des montants. Un seul retard d’analyse rompt la séquence de triangulation et préserve la carte récente.
- Aucune identification de mobilier, surface pleine ou occultation réelle n’est déduite des montants. Une longue surface peut rester franchissable entre deux montants lointains. La carte sert à la session en cours. Les relevés du journal restent privés.

## Correctifs de suivi

Sur la [0.9.4](SCENE_LITE.md), 1 608 des 1 632 analyses de contours de la session atteignaient le plafond de 36 segments. Les lignes répétées du sol dominaient. La 0.9.5 conserve les 24 plus fortes et réserve une sélection par direction et zone aux places suivantes. Une piste garde au plus douze observations sur deux secondes. Les six plus récentes restent prioritaires. Le solveur élargit la base seulement quand aucune paire suffisamment séparée ne figure dans ces six vues. Les contrôles de reprojection sont conservés.

Des arêtes reconstruites avant l’image testée peuvent confirmer un déplacement provisoire du sol si la direction, l’amplitude, la hauteur, la fraîcheur et les erreurs le permettent. La position reste celle mesurée sur le sol. Sur les trois propositions sans solution finale du journal précédent, les conditions géométriques de confirmation en retiennent une lors d’une vérification isolée. L’ordonnancement de la nouvelle application reste à tester.

L’ancien repli sur les pas pouvait déplacer rapidement la caméra puis repartir dans le sens opposé au retour d’une mesure retardée. Après expiration d’une pose visuelle, le déplacement de repli est borné à 0,50 m/s et 25 cm cumulés sur la première demi-seconde, avec retour progressif à la vitesse habituelle sur la suivante. Le mode capteurs sans mesure visuelle antérieure reste disponible.

## Preuves du 12 décembre 2026

Prise de 225,097 s de la 0.9.4, journal complet de 133 470 événements, aucune perte déclarée. L’écart d’ancre et de cap sur 12 768 rendus mesurables en Fixe reste nul. La session comprend des placements et deux changements manuels de la hauteur initiale. La latence médiane d’analyse était de 172 ms et le 95e centile de 286 ms. Les temps de détection et d’aide étaient de 12,13 et 25,42 ms. Ces mesures concernent la version précédente.

`python tools/check-scene.py journal.jsonl.gz --video 1` rejoue les pistes sur les lignes et poses enregistrées. `--source chemin` sélectionne un autre arbre de sources. Le témoin [be0090d](https://github.com/goldaj/arpet/commit/be0090dcc56dab657cb1d0f928aba5df72803b21) reproduit les classes et les nombres de correspondances du journal. Les nouvelles lignes écartées à l’époque, les futures corrections de pose et les déplacements de l’animal ne sont pas simulés.

| Sur 1 490 analyses pendant la vidéo | Journal 0.9.4 | Rejeu des pistes 0.9.5 |
| --- | ---: | ---: |
| Observations d’arêtes 3D, répétitions comprises | 1 813 | 2 534 |
| Poses avec au moins une arête | 451 | 596 |
| Poses avec au moins quatre arêtes | 243 | 349 |
| Aides proposées | 17 | 28 |
| Aides proposées sans solution du sol | 3 | 3 |

Le journal ne signale aucune aide appliquée sur la prise précédente. Le rejeu de la nouvelle carte donne dix confirmations cumulées et jusqu’à trois obstacles estimés simultanément. Un même objet peut provoquer plusieurs confirmations. La séquence enregistrée est en Fixe et ne prouve aucun détour réel.

Sur 364 paires rapides, une relecture partielle du repli réduit l’erreur moyenne du témoin de 4,393 à 4,050 px et le 95e centile de 13,000 à 10,468 px dans l’image d’analyse. La médiane passe de 3,015 à 3,033 px. Neuf paires se dégradent de plus de 0,1 px. Entre 197,3 et 198,24 s, la moyenne sur trois paires passe de 27,379 à 13,025 px. Les positions et les références déjà acquises limitent ce comparatif. Le journal réel donne 4,180 px de moyenne sur la prise.

- `bash tools/check-core.sh --audit` réussi. Tests de mémoire, confirmation, contradiction, expiration et détour à 15, 30, 60 et 90 Hz simulés. 36 scènes synthétiques saturées retrouvent 144 verticales et 36 obliques secondaires contre aucune auparavant.
- `:app:assembleDebug :core:check :app:lintDebug` réussis. Lint indique 0 erreur et 31 avertissements. Signature locale identique à la 0.9.4. SHA-256 de l’APK de test local vérifié sur l’installation émulée et après transfert, `1b909a20719982863a38d22cd025c8399f42047ced60cd90b41c2f16a31e958d`.
- Émulateur Android 13 sur mire, Libre et Fixe, 16 486 événements complets, 369 échantillons de carte, aucun faux montant confirmé. Vidéo H.264 sans son, 25,41 s décodées, cadran visible. Une capture caméra échouée et 49 images périmées, performances physiques ouvertes.

## Diagnostic et recette sur téléphone

Les champs `lite.edges.alternatives`, `promoted`, `lite.analysis.edgeConfirmed`, `lite.pose.fallbackLimited` et `fallbackTravelM` distinguent sélection, confirmation et freinage. `lite.frame` suit les hypothèses, les confirmations et les contrôles de trajet bloquants. Un trajet peut entraîner plusieurs contrôles. `lite.construction.mapXZHeightHitsAge` regroupe par cinq les positions locales, la hauteur observée, les confirmations et l’âge. `lite.map` décrit le cadran affiché.

1. Calibrer au départ, garder **Vision**, ouvrir **Carte** et se décaler devant un pied de meuble en gardant aussi le sol visible. Ne pas modifier le réglage de hauteur pendant le trajet.
2. En **Libre**, observer la marque rose hors champ, le détour ou l’attente. Revenir et comparer la position estimée au pied du meuble. Vérifier la disparition d’une hypothèse en revenant sur une zone dégagée.
3. En **Fixe**, comparer l’appui à une marque au sol pendant un tour et une reprise après perte brève. Vérifier les à-coups, la taille et la dérive au retour. Comparer le coût avec et sans enregistrement.
