# Android 1.0.0-rc.5 · Appui en diagonale et virages

**12 décembre 2026 UTC · [Suivi](https://github.com/goldaj/arpet/tree/83392941cdd3d2510c6658ad156ba2669af28397) · [Contrôles GitHub](https://github.com/goldaj/arpet/actions/runs/49035567882) · [Protocole](DIAGNOSTIC.md#campagne-100-rc5-du-12-décembre-2026) · [Tickets](BACKLOG.md#première-version-android)**

## La difficulté

Le [dernier film sur téléphone](ESSAIS_V1.md#ce-qui-glissait-sur-le-téléphone) provient de la 0.9.7 en Libre. Il permet de dater un recul autonome et des pertes d’estimation de hauteur. Les images du capteur avant incrustation sont absentes du journal. Les mesures de la RC5 ci-dessous proviennent de scènes calculées et d’Android émulé. Elles ne permettent pas de connaître en centimètres la dérive sur le téléphone du propriétaire.

En Lite, le verrou Fixe porte sur la position et le cap du compagnon dans le repère de la session. Si la caméra avance et descend, une correction de hauteur seule modifie l’angle apparent entre l’objectif et l’appui. Un meuble qui occupe beaucoup de pixels peut faire surestimer le mouvement, particulièrement en s’approchant ou pendant un tour. Une face verticale peut brouiller la mesure de hauteur. Des motifs réguliers peuvent suggérer un déplacement d’une lame entière de parquet.

## Ce qui change

1. **Deux vitesses dans la même image.** [DirectFloor](../app/src/lite/java/fr/arpet/app/lite/DirectFloor.java) estime d’abord le mouvement dominant. Si plusieurs régions révèlent un mouvement plus lent, [ParallaxProfile](../app/src/lite/java/fr/arpet/app/lite/ParallaxProfile.java) essaie douze rapports de vitesse sur une grille de 8 × 8. Il faut deux groupes distincts et suffisamment de texture pour retenir le second. Une mesure complémentaire affine la translation sur les cellules lentes. Le résultat initial reste disponible pour comparaison.
2. **Direction sans présumer la distance.** Après retrait de la rotation, [PairDirection](../app/src/lite/java/fr/arpet/app/lite/PairDirection.java) compare jusqu’à 96 petites zones. Pour un point immobile, les deux directions de visée et le déplacement de la caméra se trouvent dans le même plan. L’intersection estimée de ces plans indique le sens de la translation, y compris devant des façades de meubles. La direction requiert au moins 18 zones cohérentes et suffisamment réparties. Elle ne donne aucune distance à elle seule.
3. **Vitesse en virage.** [BearingWindow](../app/src/lite/java/fr/arpet/app/lite/BearingWindow.java) rapporte les contraintes de direction à un même instant grâce aux intégrales de l’accélération. Il faut au moins huit directions sur 350 ms ou plus, avec un changement d’angle suffisant. La mémoire se limite à 38 intervalles et 1,16 s. Un mouvement rectiligne ne suffit pas à ce calcul.
4. **Flexion.** [RapidTrack](../app/src/lite/java/fr/arpet/app/lite/RapidTrack.java) peut raccourcir la translation qui vient d’être mesurée sur les trois axes si les joints du sol fournissent une hauteur cohérente au même instant. Il faut au moins deux confirmations d’un plan proche, trois intervalles, un déplacement vertical notable et une chaîne de 450 ms au plus. Une pose extrapolée, une image seule, un mouvement presque horizontal, un agrandissement du trajet ou un changement de sens sont refusés. Le décalage horizontal reste limité à 7,5 cm. Cette opération n’ajoute ni pas ni position mémorisée.
5. **Perte de vue.** [ForegroundMotion](../app/src/lite/java/fr/arpet/app/lite/ForegroundMotion.java) confronte le déplacement aux capteurs. Une surface très proche qui donnerait une vitesse aberrante peut confirmer un sens déjà mesuré. Sa vitesse est écartée. Les limites du relais sans image exploitable restent de 475 ou 740 ms selon les indices disponibles. La chaîne de mesures courtes peut durer 1,65 s, puis 3,48 s devant un plan proche et au plus 5,24 s en présence de deux mouvements encore confirmés. Ces durées concernent une suite de mesures. Les capteurs seuls ne bénéficient pas de ce prolongement.
6. **Charge du téléphone.** [DirectWorker](../app/src/lite/java/fr/arpet/app/lite/DirectWorker.java) réduit les deux calculs optionnels à une image sur deux quand le traitement dépasse 15 ms ou quand une image est remplacée avec un coût supérieur à 8 ms. Une surcharge plus importante suspend ces calculs durant 220 ms avant une nouvelle tentative. Le travail de base continue sur la vue la plus récente. Les durées sont des réglages techniques révisables.

Le serveur privé continue à recevoir des fenêtres de déplacements relatifs et des intégrales d’accélération. Les cellules, les pixels et les lignes du nouveau contrôle restent sur l’appareil. Les [tracés et mesures](DIAGNOSTIC.md) permettent d’examiner l’appui naturel, la contribution du [serveur](RECALAGE_DISTANT.md) et celle de la [feuille A4 facultative](ESSAIS_RC4.md#résultats-avec-feuille) séparément.

## Méthode de comparaison

La [pièce calculée](../tools/tests/fr/arpet/app/lite/RoomReplay.java) est celle de la [RC4](ESSAIS_RC4.md#suivi-habituel-en-présence-de-mobilier). [RoomOcclusion](../tools/tests/fr/arpet/app/lite/RoomOcclusion.java) ajoute les meubles. Les deux versions reçoivent les mêmes vues de 128 × 192 pixels et les mêmes mesures synthétiques de capteurs. L’intervalle des images est de 33 ms. L’accélération est échantillonnée toutes les 19 ms, avec un délai de 8 ou 14 ms, des biais et du bruit. La vérité du trajet ne sert qu’à produire les images, les mesures et la note. Les calculs de caméra sont locaux, sans feuille ni serveur. Le cas Libre mesure la caméra avec la comparaison locale du point d’appui désactivée. Le comportement autonome du compagnon est évalué [séparément](ESSAIS_V1.md#ce-qui-glissait-sur-le-téléphone).

- **Appui** donne l’écart en pixels entre le point attendu et le point projeté pour une hauteur de 2 176 px. Le p95 est le 95ᵉ percentile des images de chaque trajet. La médiane des p95 donne le même poids aux trajets longs et courts. Le pire p95 diffère du plus grand écart sur une image.
- **Visible** reprend le p95 en conservant uniquement les images où le rayon vers le point n’est pas coupé par le mobilier simulé. Le logiciel ne reçoit aucune indication de cette visibilité.
- **Taille** est le maximum de l’erreur relative du diamètre projeté au centre de la boule de 48 cm. **Caméra** est l’erreur quadratique moyenne de position en trois dimensions. **Hauteur** donne le maximum de l’erreur verticale.
- Les essais **à main levée** ajoutent du mouvement latéral, de la rotation, des variations de hauteur et du flou par moyenne de trois prises à −10, 0 et +10 ms. L’orientation est décalée de −6 ou +4 ms. Les séries « autre bruit » utilisent d’autres biais et une autre graine. Les six flexions lentes comportent quatre essais ordinaires et deux avec l’autre bruit.
- Les scènes difficiles ont servi pendant le développement. Ces résultats aident à suivre les régressions et n’estiment pas la fréquence des problèmes dans un logement réel.

## Résultats sur 88 trajets

Les flèches vont de la [RC4](https://github.com/goldaj/arpet/tree/16fda305507de84979ea09f344fbfccf68eb11fb) à la [RC5](https://github.com/goldaj/arpet/tree/83392941cdd3d2510c6658ad156ba2669af28397). Les colonnes donnent les médianes de chaque série, sauf la colonne du pire p95. La dernière indique le nombre de trajets améliorés, inchangés et dégradés sur le p95 arrondi au pixel.

| Série | Appui p95 (px) | Pire p95 (px) | Visible (px) | Caméra (cm) | Hauteur (cm) | Taille (%) | Mieux / égal / moins bien |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 37 trajets avec mobilier, Fixe | 39 → 29 | 248 → 61 | 35,5 → 27,3 | 4,9 → 3,8 | 6,9 → 5,8 | 6,5 → 4,3 | 25 / 7 / 5 |
| 6 avec mobilier, caméra de Libre | 37,5 → 31 | 139 → 62 | 38,65 → 29,65 | 5,45 → 4,75 | 6,1 → 5,7 | 6,35 → 4,45 | 4 / 1 / 1 |
| 6 flexions lentes, Fixe | 8,5 → 8,5 | 29 → 29 | 8,5 → 8,5 | 1,35 → 1,35 | 2,35 → 2,35 | 1,8 → 1,8 | 0 / 6 / 0 |
| 14 avec autre bruit, Fixe | 92,5 → 43,5 | 220 → 137 | 57,1 → 33,7 | 7,35 → 4,05 | 6,35 → 4,65 | 6,75 → 3,5 | 11 / 2 / 1 |
| 22 à main levée avec flou, Fixe | 30 → 25 | 671 → 57 | 28,95 → 19,2 | 3,4 → 2,8 | 5,7 → 5,1 | 3,5 → 2,8 | 13 / 8 / 1 |
| 3 à main levée avec flou, caméra de Libre | 294 → 51 | 686 → 60 | 295,7 → 51,7 | 34,5 → 7,7 | 14,2 → 7,5 | 19,3 → 7,0 | 2 / 1 / 0 |

**Le p95 d’appui baisse sur 55 trajets, reste identique sur 25 et augmente sur 8.** Les [mesures RC4](audit/mesures-rc4.csv) et [mesures RC5](audit/mesures-rc5.csv) donnent les chiffres de chaque trajet. Les valeurs sont arrondies à la précision du banc avant agrégation. Chaque série comporte des conditions différentes. Une moyenne globale masquerait le poids des cas extrêmes.

### Quelques cas à regarder

| Cas | Observation |
| --- | --- |
| 24, meuble bas, avancée et flexion | L’appui passe de 86 à 18 px. Sur l’image 80, corriger la hauteur de 5,8 cm seule décalait la projection. Le raccourcissement du trajet se répercute ici aussi sur les deux axes horizontaux. Le pic d’erreur de taille reste à 7,6 %. |
| 526, tour près d’une table | L’appui passe de 248 à 61 px et de 239,8 à 32,7 px sur les images où l’appui est visible. L’erreur de taille passe de 16,9 à 4,3 %. Les deux versions finissent à 3,8 px du point attendu. La position finale seule aurait masqué la dérive. |
| 101 à main levée, autre bruit, remontée et rotation | Le p95 passe de 671 à 30 px en Fixe et de 686 à 51 px pour la caméra de Libre. Le pic d’erreur de taille en Fixe passe de 131,7 à 3,1 %. Il s’agit d’un cas extrême de perte du suivi. |
| 602, tour et flexion partielle | La régression la plus forte en pixels sur le p95 va de 11 à 29 px. La caméra dérive pendant que la comparaison avec le point de contact reste ambiguë, puis revient à 2,6 px. Une tentative de réutiliser davantage de correspondances pendant cette perte a dégradé l’approche du cas 26. Elle a été écartée. |
| 183 avec autre bruit | L’appui passe de 125 à 137 px, avec un meuble qui coupe le rayon vers la cible pendant une partie du tour. Lorsque le point reste visible, le p95 passe de 10,4 à 11 px. |
| 526 à main levée, autre bruit | L’écart d’appui passe de 332 à 44 px, mais la plus forte erreur de hauteur passe de 11,0 à 13,3 cm. Il reste nécessaire d’observer simultanément l’appui et le diamètre. |

Les six autres hausses du p95 vont de 1 à 3 px. Les trajets concernés sont 4, 6, 26 et 502 en Fixe, 101 en Libre et 61 en Fixe à main levée.

### Calcul allégé

Sur six trajets avec flou, le p95 d’appui à pleine cadence puis avec une image sur deux pour les calculs complémentaires vaut 28 → 28, 26 → 23, 30 → 27, 44 → 46, 51 → 55 et 60 → 57 px. Le suivi principal reçoit toujours les mêmes images. Le [contrôle automatique](../tools/tests/fr/arpet/app/lite/HandheldReplay.java) exerce les cas 101 et 186 aux deux cadences. Un test distinct de la régulation vérifie la surcharge, la réactivation et la fin de session.

Sur Android 13 émulé, le [test de coût](../tools/tests/fr/arpet/app/lite/DirectCost.java) mesure uniquement le calcul entre deux images. Après la chauffe, chaque configuration porte sur 990 appels, à partir de 330 vues rejouées trois fois. Avec les deux recherches possibles, les médianes des six scènes vont de 0,96 à 1,30 ms et les p95 de 1,58 à 2,36 ms. Sur le trajet 526, la médiane passe de 1,12 à 1,30 ms. Ces mesures n’incluent ni la caméra, ni la synthèse des images, ni les autres calculs, ni le dessin, ni l’enregistrement. La cadence, la consommation et la température sur le Redmi restent à mesurer.

## Comparaison avec le VPS réel

Le [banc de comparaison](https://github.com/goldaj/arpet/tree/82236866bc21b2da7c5e70ac1b25c9db7ebf2d9b/tools) exécute deux projections sur les mêmes images calculées. La première conserve la pose locale. La seconde ajoute le résultat de la liaison asynchrone du client Java, avec les mêmes contrôles de délai, de confiance et d’ordre que sur Android. Le PC envoie les fenêtres synthétiques au service privé installé. Le service existant, ses limites et les autres processus du serveur sont inchangés.

| Parcours | Réponses lues | Corrections admises | Aller-retour p50 (ms) | Appui p95 local → assisté (px) | Écart maximal entre les deux poses (cm) |
| --- | ---: | ---: | ---: | ---: | ---: |
| 24 | 67 | 6 | 21,73 | 17,86 → 18,41 | 6,652 |
| 526 | 96 | 3 | 21,51 | 61,40 → 61,40 | 0,196 |
| 405 | 99 | 2 | 21,58 | 58,38 → 58,38 | 0,343 |
| 602 | 103 | 1 | 21,48 | 29,15 → 29,15 | 0,304 |
| 186 avec flou | 93 | 2 | 21,58 | 26,13 → 26,13 | 0,326 |
| 101 avec flou et autre bruit | 103 | 4 | 21,59 | 29,90 → 29,90 | 0,081 |
| 416 avec flou et autre bruit, caméra de Libre | 103 | 5 | 21,64 | 59,68 → 59,68 | 0,601 |

**Sur ces sept parcours, l’aide distante n’améliore pas le p95 d’appui.** Sur 664 réponses, 544 sont neutres, 97 écartées et 23 déclenchent une correction. Le p95 bouge de +0,55 px dans le cas 24, alors que le pic tombe de 29,14 à 26,75 px. Les six autres p95 sont inchangés au centième de pixel. L’effet est différent sur le [test avec rupture artificielle de 10 cm](ESSAIS_V1.md#calcul-sur-le-serveur-et-retard). Le VPS reste désactivable. Les progrès sur les 88 trajets sans assistance viennent du calcul local.

Le temps réseau est mesuré depuis le PC. L’âge médian à la décision est de 186 ms sur l’horloge de la scène, calcul de l’image et rendu simulés compris. La cadence visée est de 33 ms. La génération des images et le démarrage de Java ont occasionné des retards ponctuels sur le PC, jusqu’à 534 ms pour le premier parcours. Les résultats décrivent cette exécution précise. Les essais séparés du solveur avec délai imposé de 600 ms laissent la pose locale intacte sur 24, 526 et 405.

## Contrôles Android et livraison

**APK privé signé** · `1.0.0-rc.5`, code 23, 1 289 416 octets. SHA-256 `1eae34b6d6801ee7edd6a09d3c9b4640e2b46bd93956618a0661910c477972da`. La vérification du paquet confirme le même signataire que la RC4, le code croissant, l’alignement, la configuration de la liaison privée, un lanceur, trois modes et le débogage désactivé. L’APK privé remplace le précédent au même emplacement. L’empreinte et la taille ont été relues sur Drive. Un seul APK AR Pet reste dans la destination privée. Les sources publiques ne contiennent ni destination privée ni clé.

| Vérification du 12 décembre 2026 UTC | Résultat |
| --- | --- |
| Java et Android | `bash tools/check-core.sh --audit`, `:app:assembleRelease :app:lintRelease :core:check` réussis. Aucune erreur d’analyse Android. Neuf avertissements locaux, dont huit relatifs à l’orientation portrait et un dossier local hors Git. Les deux tâches GitHub du code de l’APK sont vertes. |
| Outils | 36 tests Python des outils et 8 tests du serveur réussis. Les deux CSV couvrent les mêmes 88 trajets. Une seconde exécution de la campagne RC5 reproduit le CSV à l’octet près. |
| Mise à jour Android 13 émulée | Version 23 installée sur la 22, date d’installation et réglage initial conservés. Comparaison SHA-256 du paquet installé. Navigation Simulation et Lite, mode Tout, vue dégagée, enregistrement et retour. Viseur A4, annulation par bouton et Retour. Aucune feuille reconnue sur la mire animée. |
| Liaison du paquet privé | Coupure du réseau de l’émulateur, indisponibilité affichée. Après rétablissement, test synthétique réussi en 44,0 ms à chaud. Pendant la capture, 13 réponses, dont 9 neutres, 3 désaccords et une réponse trop tardive. Aucun décalage distant affiché. Aller-retour médian 32,2 ms, âge médian à la décision 256 ms. |
| Enregistrement et export | Deux entrées valides dans le ZIP, une piste H.264 de 544 × 960 sur 57,32 s sans son et le journal compressé. Les 14 443 événements de l’export correspondent octet pour octet au début du journal de la session. Après le sélecteur, ce dernier contient 19 075 événements sans trou ni perte déclarée. |
| Fixe | 664 mesures du monde. Aucun écart du compagnon ni du cap depuis le verrouillage ou le dernier placement volontaire. Le test comporte un déplacement tactile explicite. La mire émulée ne permet pas de mesurer la dérive au sol. |

L’essai Android a également rencontré des retards avec capture, tracés et charge sur le PC. Sur les 546 calculs directs pendant la prise, aucun échec d’exécution signalé. L’âge médian du résultat rapide est de 100,1 ms. Sur la session entière, 125 analyses complémentaires sont différées. Une mesure de coût isolée ne donne pas une cadence de rendu.

## Reproduire les mesures

Avec Java 17, Python et Bash depuis la racine du dépôt. Le premier appel relit les CSV sans lancer les scènes. Le second compare le code courant aux 88 mesures de la RC5. L’option `--group mobilier`, `--group variante` ou `--group flou` restreint la campagne. Une nouvelle sortie peut être enregistrée avec `--save` et un chemin libre.

~~~sh
python -B tools/compare-room.py --base docs/audit/mesures-rc4.csv --read docs/audit/mesures-rc5.csv
python -B tools/compare-room.py
bash tools/check-core.sh --furniture 24 526 405 602
JAVA_TOOL_OPTIONS="-Darpet.handheld=true -Darpet.replay.half=true" \
  bash tools/check-core.sh --furniture 126 186 --alt 101 526 --free 101 416
bash tools/check-core.sh --cost 0 401 526 103 405 427
bash tools/check-core.sh --furniture --assist 24 526 405
~~~

`--cost` exécute les mesures sur la JVM hôte. Les durées Android citées plus haut proviennent du même test compilé avec D8 et exécuté sous Android. La campagne RC4 à main levée emploie le générateur de vues enrichi avec le code de suivi de la RC4. Les essais du solveur `--assist` passent par le processus Python local. Pour répéter **uniquement les essais privés** depuis un poste configuré, la variable `ARPET_TEST_POSE` doit désigner le fichier de configuration externe de la liaison de test. L’option `--live-assist` ouvre alors la connexion privée et transmet des mesures de synthèse. Aucune connexion au VPS dans les contrôles GitHub.

~~~sh
bash tools/check-core.sh --furniture --live-assist 24 526 405 602
JAVA_TOOL_OPTIONS="-Darpet.handheld=true" \
  bash tools/check-core.sh --furniture --live-assist 186 --alt 101 --free 416
~~~

## Limites de validation

La dernière vidéo du propriétaire reste celle de la 0.9.7. La précision, la taille perçue pendant la flexion, les faux retours, la chauffe et la fluidité sur le Redmi restent à vérifier. Les essais sur appareil compatible ARCore, le rendu artistique sur téléphone et la synchronisation finale du fournisseur de stockage sont distincts. Aucune promesse de localisation absolue ou d’occlusion exacte. La campagne s’arrête à la livraison de cette candidate.
