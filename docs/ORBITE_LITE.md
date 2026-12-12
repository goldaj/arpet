# Tourner autour du compagnon en mode Fixe

**12 décembre 2026 · AP-LITE-013 · [candidat 0.9.3-dev, code 14](https://github.com/goldaj/arpet/commit/831ac60cedff8c42717e8544f82478df89bca1ce) · [backlog](BACKLOG.md)**

## Constat sur le téléphone avec la 0.9.2

Le propriétaire observe une amélioration et signale encore des glissements dans les virages. Le compagnon peut sortir du cadre avant la fin du tour. La [version reçue](https://github.com/goldaj/arpet/commit/f6893c6e513e1083eaa5c724a06db9d1c0cf0600) conserve l’ancre virtuelle et le cap du corps entre deux placements explicites. Leur écart vaut zéro sur les 8 857 rendus Fixe. La projection dépend aussi de la position de la caméra dans le même repère. Si la caméra virtuelle reste en arrière, le compagnon paraît avancer sur le sol réel.

La vidéo dure 158 s. Le journal couvre 196,4 s, dont 100 353 événements sans trou de séquence ni perte signalée. Il contient 1 315 analyses, 892 solutions, 421 rejets et deux origines. Latence médiane de l’analyse depuis l’exposition 172 ms, 95e centile 273 ms. Les 10 003 poses sont alignées sur le temps de l’image. Une mise à jour du cap sans translation suffisamment récente reste visible même avec cette synchronisation.

- **Perte de translation**. Autour de 2 min 01, les hésitations entre deux vues laissent trois déplacements de l’ordre de 11 cm chacun en dehors de la chaîne de mesures. La première vue d’une paire locale repartait de la caméra affichée lors du rejet. Ces différences entre deux bases de calcul ne constituent pas une mesure physique du déplacement.
- **Image répétée**. Sur les trois passages choisis, 177 des 865 répétitions mesurables montrent un déplacement de caméra supérieur à 1 cm en 3D pendant que le fond reste identique. Le maximum atteint 6,04 cm.
- **Retour ignoré**. Entre 127,7 et 128,6 s, quatre comparaisons fragiles de la même référence ancienne alternent avec des succès locaux. Chaque succès local efface la proposition précédente. Vers 152,5 s, le repli sur les pas se déclenche deux fois autour d’une mesure tardive.
- **Choix technique**. Sur 132 paires en rotation, ajuster seulement la translation horizontale sur les points retenus réduit le résidu moyen de 4,26 à 1,46 pixel d’analyse. Ajuster aussi la hauteur le ramène à 0,93. Ce calcul réutilise les mêmes correspondances et indique quelle variable examiner. Il ne prouve aucune précision dans la pièce. Aucun changement de focale, de capteur d’orientation ou de taille du compagnon.

## Changements en 0.9.3

1. **Une position de caméra par image**. Le rendu Lite conserve la translation et la hauteur tant que la texture se répète. Les nouveaux calculs de pose restent disponibles pour l’image suivante. Le corps et les animations de repos conservent leurs règles.
2. **Anticipation du déplacement latéral**. Deux mesures visuelles fournissent une vitesse moyenne dans les axes du sol. Les composantes horizontales de l’accélération transportent cette vitesse jusqu’à la fin de l’intervalle puis jusqu’à la prise de vue affichée. La prédiction est limitée à 225 ms et 25 cm. Un trou inertiel de plus de 55 ms invalide le calcul correspondant. En cas de flexion importante, les avances verticale et horizontale gardent un horizon commun. Sans accélération utilisable, l’anticipation optique ralentit.
3. **Reprise après rejet**. Une mesure fragile peut prolonger un déplacement cohérent ou attendre la paire suivante. Dans ce dernier cas, les deux déplacements doivent concorder en durée, amplitude et direction. Une clé qui recouvre déjà ce trou ne reçoit aucun ajout. Après une image sans solution, une comparaison supplémentaire de la dernière image mesurée est possible sur un intervalle de 370 ms au plus. Une pose prédite seule ne crée aucune référence.
4. **Retour et pas**. Les corrections compatibles d’une même référence protégée peuvent s’accumuler malgré des succès locaux intercalés. La nouvelle confirmation demande au moins trois observations, 28 points cumulés et une correction stable sur 180 à 950 ms. Les autres voies de recalage restent disponibles. Un retour accepté par ce mécanisme corrige progressivement la caméra sans produire une vitesse de marche. Un pas déjà utilisé reste consommé si une observation antérieure arrive ensuite.

Le suivi Lite reste au premier plan, sans nouvelle permission. Aucun verrouillage sur le centre de l’écran, aucune orbite imposée. L’utilisateur peut avancer, reculer et perdre la cible de vue. La localisation physique absolue reste hors de portée de ces estimations.

## Relecture des trois passages

```bash
python tools/check-orbit.py JOURNAL.jsonl.gz --video 1 --window 50 64 --window 118 127 --window 145 157 --replay
```

Sans `--replay`, Python 3 suffit. Avec cette option, utiliser un JDK 17. Les mesures de la session restent locales. Les paires déjà fusionnées sont prises à moins de 350 ms d’intervalle, avec plus de 3° de rotation. On compare, sur la première présentation de chaque texture, la position des points communs du sol à leur reprojection. Moyenne par paire, en pixels de l’image d’analyse de 128 × 192.

| Temps vidéo | Paires | Rendu enregistré | Relecture témoin 0.9.2 | Relecture 0.9.3 |
| --- | ---: | ---: | ---: | ---: |
| 50 à 64 s | 51 | 3,929 | 3,921 | 2,927 |
| 118 à 127 s | 37 | 3,830 | 3,824 | 3,007 |
| 145 à 157 s | 44 | 5,004 | 5,037 | 3,794 |

La moyenne pondérée passe de 4,260 à 3,238 pixels, soit environ 24 % de baisse sur cet indicateur. Le témoin utilise la fusion de `68841b1` avec le même adaptateur, après retrait des appels aux fonctions apparues en 0.9.3. L’écart maximal entre le témoin et la moyenne enregistrée par passage vaut 0,033 pixel.

La relecture réutilise les correspondances et hauteurs de 0.9.2, les cibles protégées enregistrées et les propositions en attente. Elle recompose les translations locales avec la fusion du dépôt. Sur les anciens journaux, les accélérations sont projetées à partir de la dernière orientation disponible. Elle ne refait ni la recherche dans les images brutes, ni les comparaisons supplémentaires, ni le relais vertical. La trajectoire et les heures de traitement restent celles de l’ancien essai. La baisse calculée ne prédit pas un pourcentage de glissement visible en moins.

Voir aussi `tools/read-session.py` pour les horizons de prédiction, les corrections inertielles, les paires recomposées et les retours protégés. Les champs `lite.pose.horizontalLeadM`, `imuAdjustmentM`, `lite.analysis.recoveredDelta`, `continued` et `protectedReturn` facilitent le prochain diagnostic.

## Scènes de contrôle et vérification Android

Vérifications locales du 12 décembre 2026 sur `831ac60`. Comparaison à `68841b1` avec le même test, en omettant les appels absents de l’ancienne interface. Lancer `bash tools/check-core.sh --audit` avec Java 17. Le test `OrbitSlipTest` rend une texture de sol synthétique, fait varier l’orientation, le rayon et la hauteur, puis compare le contact à une projection calculée indépendamment. Il n’injecte aucun pas. Les images sont espacées de 32 ms, les analyses de 160 ms, la texture est affichée après 96 ms et la solution arrive après 160 ms. Ces chiffres décrivent le test.

| Parcours puis retour | 95e centile avant → après | Maximum avant → après |
| --- | ---: | ---: |
| 90°, référence initiale | 57 → 45 | 76 → 67 |
| 90°, suivi local | 54 → 48 | 74 → 67 |
| 180°, suivi local | 56 → 43 | 125 → 79 |
| 90°, une analyse sans texture | 171 → 52 | 277 → 107 |
| 90°, contraste réduit et inversion | 142 → 119 | 200 → 190 |
| Même inversion avec accélération horizontale | 142 → 98 | 200 → 152 |
| 90°, accélération horizontale | 54 → 28 | 74 → 67 |
| 180°, accélération horizontale | 56 → 29 | 125 → 62 |
| 360°, accélération horizontale | 54 → 28 | 134 → 46 |

Unité de ce tableau uniquement, pixels sur un écran virtuel de 1080 × 2400. Après une analyse blanche, l’écart à la pause passe de 111 à 5 pixels. Le tour complet laisse 8 pixels d’écart final contre 7 auparavant. Sur le cas bruité avec inversion, la pause reste à 44 pixels, même avec l’accélération. Des mesures tardives et une perte prolongée peuvent encore faire sortir le compagnon du cadre. La recherche facultative de vues anciennes dépend de la charge de la machine.

Le premier réglage intermédiaire atteignait 91 pixels au lieu de 74 sur le quart de tour local. La version retenue réduit l’anticipation quand il manque des mesures inertielles. Les trois flexions de `CrouchTest` restent à 8, 7 et 11 pixels de glisse maximale. `OrbitFusionTest` contrôle les confirmations, les accélérations, les images répétées, les pas déjà utilisés et les retours incohérents.

- Suite JVM et audit réussis. Gradle `:core:check :app:lintDebug :app:assembleDebug` réussi, lint sans erreur avec 31 avertissements.
- APK unifié signé avec la même clé que la 0.9.2. Installation en mise à jour dans l’émulateur Android 13. Empreinte SHA-256 de l’APK local et installé `14bdaee9f8c7b83d07c5bbe1d620bb10a27e74e8c13123e8c915b35e785376f1`.
- Menu, Lite, Fixe, mesures, tracés et capture d’écran vidéo de 5,1 s vérifiés. Journal complet de 7 086 événements. Aucune variation de la translation sur 90 répétitions mesurables. La mire de l’émulateur ne permet pas de mesurer une orbite réelle. Cet essai chargé comporte 31 images périmées, donc la latence reste à contrôler sur téléphone.

## Recette sur appareil encore ouverte

1. Régler la hauteur de départ puis conserver ce réglage. En Fixe, viser une jonction identifiable au sol et toucher une seule fois.
2. Avancer de côté sur un quart de tour, s’arrêter deux secondes et revenir. Refaire dans l’autre sens, puis tenter un tour complet. Garder la jonction dans le champ même si le compagnon en sort. Observer aussi le glissement dès le départ et au freinage.
3. Refaire une partie du trajet en masquant brièvement la zone. Vérifier la reprise et la taille en se baissant. Si possible, filmer avec les tracés, puis répéter sans enregistrement pour comparer le coût. Utiliser les fenêtres des nouveaux mouvements pour le prochain bilan.

La prochaine piste, si une dérive durable reste visible, est de comparer séparément les points situés de part et d’autre de l’appui avec le reste du plan. Refuser une correction si ces zones divergent. Cette piste demande encore des essais sur parquet répétitif et sur des objets au-dessus du sol.
