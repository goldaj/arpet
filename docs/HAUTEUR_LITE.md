# AR Lite 0.9.2 · Se baisser, s’approcher et se relever

**12 décembre 2026** · [Code f6893c6](https://github.com/goldaj/arpet/commit/f6893c6e513e1083eaa5c724a06db9d1c0cf0600) · [AP-LITE-012](BACKLOG.md#retour-de-terrain-et-diagnostic-du-12-décembre-2026) · [Mémoire de session](MEMOIRE_LITE.md) · [Filmer et lire un essai](DIAGNOSTIC.md)

## Diagnostic du parcours 0.9.1

Le propriétaire observe une amélioration, puis un glissement important et un grossissement insuffisant lors des flexions. La vidéo privée de 120,4 s est exploitable. Le journal de 145,8 s contient 71 004 événements, aucune perte signalée et aucun trou de séquence. Ces observations concernent le [code 2e44d8a](https://github.com/goldaj/arpet/commit/2e44d8aee498aa571af7b168b22767d01b5472e3). Les fichiers et les identifiants de session sont exclus du dépôt.

Sur les 955 analyses, 749 solutions ont été acceptées. On compte 375 réutilisations de références locales, 48 comparaisons de mémoire et une reconnaissance confirmée avec un écart horizontal de 16,3 cm entre les deux estimations. Le suivi local fonctionne donc sur ce téléphone. Il peut dériver entre deux retours. Les mesures de la position et du cap du compagnon restent constantes en Fixe entre les placements volontaires. Elles ne suffisent pas à établir la stabilité de l’appui dans la pièce.

Trois problèmes se cumulent.

1. Un filtre de la 0.9.1 limitait les variations de hauteur qui éloignaient le téléphone de son réglage initial. À hauteur basse, il réduisait aussi un signal optique net. Le déplacement horizontal était recalculé autour du centre des observations et pouvait en souffrir. Exemple vers 114,5 s, le rapport entre deux hauteurs passe d’environ 0,86 à 0,95 après filtrage.
2. En approche rapide, les détails périphériques sortaient de la fenêtre de recherche et le calcul s’appuyait trop sur la partie centrale de l’image. Une correction de translation seule peut mal décrire la dilatation des motifs. En plongée proche de la verticale, une exclusion fixe sous l’objectif réduisait encore la zone observée.
3. À la remontée, la caméra virtuelle gardait presque la même hauteur pendant une accélération forte. Les pertes atteignent environ 1,3 s entre deux solutions. Le contrôle inertiel de la 0.9.1 exigeait deux observations optiques consécutives.

## Contrôle indépendant de la variation de hauteur

[check-lift.py](../tools/check-lift.py) intègre l’accélération verticale à ses horodatages capteur. Il suppose une vitesse verticale nulle aux deux bornes et un biais constant sur la fenêtre. Il retire la moyenne temporelle puis compare la variation obtenue à celle de la hauteur rendue. Les temps sont relatifs à la prise sauvegardée. La sensibilité déplace les deux bornes de ±150 ms selon 121 combinaisons. Les centiles ne mesurent pas la précision physique.

| Temps vidéo | Hauteur rendue | Estimation inertielle sous hypothèses | Sensibilité p5 à p95 | Plus grand intervalle entre solutions |
| --- | ---: | ---: | ---: | ---: |
| 29,35 à 30,65 s, repos apparent | −0,004 m | ≈ 0 m | −0,004 à +0,004 m | 0,133 s |
| 96,60 à 99,85 s | +0,370 m | +1,331 m | +1,252 à +1,338 m | 1,200 s |
| 104,25 à 107,26 s | −0,346 m | −0,991 m | −1,023 à −0,960 m | 1,299 s |
| 112,85 à 116,75 s | −0,339 m | −1,169 m | −1,181 à −1,101 m | 0,666 s |
| 116,75 à 119,90 s | +0,357 m | +1,267 m | +1,265 à +1,312 m | 1,133 s |

Les deux calculs divergent nettement pendant les quatre gestes. Une erreur de vitesse aux bornes, de gravité ou d’orientation peut aussi fausser l’intégration. Les images du flux optique initial ne sont pas dans le journal. Le MP4 inclut l’interface et le compagnon. Impossible de valider la trajectoire exacte ou de rejouer toute la chaîne de vision du nouveau candidat à partir de ces seules données.

## Choix pour la 0.9.2

- **Échelle libre pendant la flexion.** La hauteur indiquée par le propriétaire initialise la géométrie. Le filtre atténue les petites variations mal résolues en fonction de la dispersion des points et du résidu. Une variation nette conserve toute son amplitude. Le compagnon garde un diamètre nominal de 48 cm.
- **Recherche conjointe de hauteur et de déplacement.** Si la première recherche échoue ou reste bruitée en plongée, tester jusqu’à quinze échelles autour du rayon de visée. Le meilleur candidat doit encore passer le recalage fin et les vérifications réciproques. La grille grossière est bornée à 25 272 comparaisons contre 25 515 auparavant. Ce plafond ne donne pas le temps total de calcul. La marge au voisinage de la verticale tient compte du champ horizontal.
- **Relais vertical court.** Estimer la vitesse verticale initiale depuis les dernières variations optiques et l’accélération. Pendant un trou, recalculer la variation depuis la dernière observation, au maximum une seconde, sans additionner les prédictions entre elles. Une vitesse cohérente au départ ou une impulsion soutenue est nécessaire. Le relais refuse notamment les trous de plus de 55 ms entre mesures, les accélérations excessives et les prédictions dépassant 94 cm. Une mesure validée reprend la priorité. Une prédiction seule ne crée aucune référence, vitesse de marche ou preuve d’obstacle et ne rafraîchit pas l’indicateur de vision.
- **Mesures interprétables.** La distance principale va de l’objectif au centre nominal du compagnon, 24 cm au-dessus de l’appui. « Sol » mesure l’écart horizontal et « h » la hauteur de caméra estimée. En plongée verticale, la première distance peut rester grande même lorsque l’écart au sol est nul. Le réglage « Hauteur de départ » sert à l’étalonnage. Sa modification vide les vues de référence.

## Comparaison sur trajectoires connues

[CrouchTest](../tools/tests/fr/arpet/app/lite/CrouchTest.java) produit des vues synthétiques d’un même sol. La caméra descend de 1,50 à 0,80 m et avance de 62 cm en 2,4 s, tient 600 ms, puis revient. Les analyses sont espacées de 130 ms. L’image arrive à 85 ms et sa solution à 165 ms. Le diamètre est celui d’un segment horizontal de 48 cm à mi-hauteur, projeté sur 1 080 × 2 400 pixels. Le pelage et la respiration sont exclus de ce calcul. Le glissement maximal mesure l’écart entre l’appui projeté et l’appui attendu pendant l’ensemble du trajet.

| Scène | Diamètre attendu en bas | Diamètre 0.9.1 | Diamètre 0.9.2 | Glissement maximal 0.9.1 → 0.9.2 |
| --- | ---: | ---: | ---: | ---: |
| Référence initiale utilisable, inclinaison supplémentaire de 15° | 765 px | 765 px | 765 px | 8 → 8 px |
| Référence initiale inaccessible, même inclinaison | 765 px | 627 px | 762 px | 33 → 7 px |
| Référence initiale inaccessible, faible contraste et bruit | 730 px | 600 px | 727 px | 20 → 11 px |

- [HeightSweepTest](../tools/tests/fr/arpet/app/lite/HeightSweepTest.java) isole la recherche optique sur onze allers-retours avec descente, décentrement, déplacement latéral et plongée presque verticale. Sur les mêmes 94 paires, 75 solutions avant et 94 après. Sur le candidat, les écarts cumulés maximums atteignent 3,1 cm en hauteur et 2,8 cm au sol. Six images sans rapport avec la référence sont rejetées.
- [HeightBridgeTest](../tools/tests/fr/arpet/app/lite/HeightBridgeTest.java) interrompt la vision pendant neuf images d’analyse sur un mouvement vertical de 65 cm. L’écart de hauteur en fin de coupure atteint 2,7 cm en descente et 0,9 cm en remontée. Après reprise, les écarts sont respectivement de 4,3 cm et 2,5 cm. Le test vérifie aussi le repos avec biais, une secousse, un trou capteur et l’expiration.
- Sur la sonde d’orbite à faible contraste (0,12), un premier essai élargissant la zone utile partout donnait 1,8 cm d’écart horizontal maximal. En adaptant la marge au champ disponible, le résultat final retrouve 1,0 cm et 91 poses sur 91. La sonde reconstruit le sol avec les mêmes limites de rayons que le suivi. Les deux tests de projection ci-dessus utilisent leur propre imageur pour contrôler séparément la géométrie.

## Vérifier et interpréter

~~~sh
bash tools/check-core.sh --audit
gradle :app:assembleDebug :core:check :app:lintDebug
python tools/read-session.py JOURNAL.jsonl.gz
python tools/check-lift.py JOURNAL.jsonl.gz --video 1 --window 96.6 99.85 --window 104.25 107.26
~~~

Adapter les fenêtres au geste filmé. La mesure hors ligne utilise la fin du geste. L’algorithme embarqué ne connaît que les observations déjà reçues. Le journal conserve dans `lite.analysis` les prédictions, la référence de gravité, la vitesse, le déplacement vertical, le soutien inertiel et le recours effectif au relais. `lite.world` ajoute `nominalDepthM`, `nominalDiameterPx` et `lensToCentreM`. La profondeur est mesurée sur l’axe optique. Le diamètre théorique peut déborder de l’écran.

Le 12 décembre 2026, audit JVM et compilation Android réussis sur le code [f6893c6](https://github.com/goldaj/arpet/commit/f6893c6e513e1083eaa5c724a06db9d1c0cf0600). Le contrôle Android remonte 0 erreur et 31 avertissements. La signature de l’APK de test 0.9.2-dev (13) correspond à celle de la 0.9.1. Son SHA-256 local est `f4374b4ec16e5f1b967328c0d07c7cd3f83c1977bb90717ada1e577909f7baa6`. La CI peut produire une autre signature.

Sur émulateur Android 13, installation en mise à jour, contrôle du logo dans le lanceur et sur le tableau de bord, lancement Lite, passage en Fixe, affichage de Mesures et Tracés. Le journal de 5 515 événements se ferme sans trou ni perte signalée et contient 207 séries de mesures de distance et de diamètre. Sous charge, 15 images périmées et cinq échecs de capture ont été consignés. Un second lancement depuis le tiroir d’applications confirme le placement tactile et un fichier distinct de 8 717 événements sans perte signalée. La mire animée ne permet pas de mesurer le glissement sur un sol physique.

## Essai physique et suites possibles

Placer une fois en Fixe sur un détail unique. Garder la hauteur de départ inchangée. Faire une descente verticale avec deux secondes d’arrêt en haut et en bas, puis la même descente en avançant. Revenir au point initial et terminer par un arc. Vérifier la croix d’appui pendant le trajet et comparer l’écartement apparent de deux détails du sol avec la taille du compagnon. Filmer avec Tracés et garder le journal. Refaire le geste sans vidéo pour isoler son coût.

Le contrôle physique sur Redmi reste ouvert. Un changement rapide associant translation latérale, rotation et perte prolongée ne peut pas être reconstitué entièrement par la seule accélération verticale. Une piste à comparer ensuite serait de suivre une petite zone de sol directement autour de l’appui avec des repères répartis de part et d’autre. Une seconde piste serait de croiser les points avec les intersections de lignes longues lorsque le sol est peu texturé. Il faudrait démontrer la résistance aux motifs répétitifs et mesurer le surcoût avant d’en faire une correction active.
