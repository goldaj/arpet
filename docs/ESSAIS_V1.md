# Android 1.0.0-rc.2 · Appui, flexion, tours et serveur

**12 décembre 2026 · [code livré 9752cb6](https://github.com/goldaj/arpet/tree/9752cb661bf5d7d6a34db41fc8efa54c519f951f) · [CI de la version](https://github.com/goldaj/arpet/actions/runs/49015448435) · [périmètre](VERSION_1.md) · [backlog](BACKLOG.md#première-version-android)**

La [RC3](ESSAIS_RC3.md) poursuit le travail sur le premier appui, le flou, la lecture de la caméra et les changements de direction. Les chiffres ci-dessous décrivent la RC2 et les essais qui y ont conduit.

## Ce qui glissait sur le téléphone

Le dernier essai fourni a été enregistré avec la [0.9.7-dev, code 18](https://github.com/goldaj/arpet/tree/6e67ccd45a385ee33cb1034667c3ecb14cf516f0), en **Libre**. La vidéo dure 228,769 s. Les événements de début et d’arrêt vont de 12,457 à 241,194 s dans le journal. Son export atteint 241,932 s, avec 124 122 événements sans trou de séquence ni perte déclarée. Les repères temporels qui suivent partent du début de la vidéo. Le MP4 sans son et son journal portent la même référence de prise. La carte et les traits coexistent bien dans Tout. Avec Mesures et Réglages ouverts, il reste peu de place pour examiner le sol. Les prises personnelles restent hors dépôt.

| Constat | Interprétation et suite |
| --- | --- |
| Entre 88,066 et 90,893 s, le compagnon parcourt 84,0 cm, avec un déplacement net de 82,5 cm. La scène est en Libre. | Il s’écartait d’un objectif qui s’approchait. Une relecture des positions estimées avec huit graines reproduit le trajet initial. Après [séparation de l’approche et du passage du marcheur](https://github.com/goldaj/arpet/commit/ec5fe7347469ebf0b2a73d934a7915b66f5f7dce), le trajet autonome se réduit à 0 cm dans cette séquence, jusqu’à 95,28 s. Cette relecture isole le comportement en conservant la caméra estimée à l’époque. |
| De 89,2 à 92,4 s, la hauteur estimée descend de 73,1 cm. Deux solutions visuelles acceptées sont séparées de 966 ms. | L’intégration inertielle sous hypothèses de départ et de fin au repos indique environ 46,7 cm, de 29,4 à 66,0 cm selon des décalages de 150 ms des bornes. Ces hypothèses sont fragiles. Une période sans solution complète peut coïncider avec une caméra qui filme normalement. |
| À 146,894 s, la pose atteint le plafond de 2,40 m, pour une hauteur initiale réglée à 1,65 m. | En relisant les segments, un espacement appris d’environ 14,1 cm donne 1,62 m à cet instant. Sur 1 475 séries, 1 173 donnent un motif candidat et 766 passent les contrôles de continuité de la [première expérience](https://github.com/goldaj/arpet/commit/357cb23d79c91abddbf77aa8138461207b201468). Cette estimation dépend elle aussi de l’étalonnage et du sol supposé plan. |
| En 0.9.7, sur l’export entier, 11 791 rendus Lite, 6 652 expositions distinctes, 1 476 analyses et 953 solutions. L’image a déjà 92 ms d’âge médian et la lecture OpenGL prend 16,6 ms en médiane. | [Lecture de luminance séparée](https://github.com/goldaj/arpet/commit/3d2b9879f15b761074dfac4db5229d956674427a), [suivi à intervalles courts](https://github.com/goldaj/arpet/commit/38ea7347b5fc062d803f0dd4890c5ce5f641f642) et [calcul entre les rendus](https://github.com/goldaj/arpet/commit/2a82455f23c8af103592530b3aa54e3eb510bf26). La lecture OpenGL reste disponible en repli. |

### Comparer aux détails affichés

Le [contrôle de cohérence](../tools/check-ground.py) utilise les poses affichées aux deux extrémités d’une paire et les correspondances conservées dans le journal. Pour chaque point de la première image, il estime sa position au sol et la reprojette dans la seconde. Au moins huit points mesurables sont nécessaires. Le calcul retient le déplacement médian de chaque axe puis la norme du vecteur. L’unité est le pixel pour 2 176 pixels de hauteur. Ce contrôle peut être trompé par une erreur d’association, un meuble, un sol oblique ou un détail en mouvement. Il n’établit aucune erreur physique en centimètres.

| Extrait de la 0.9.7 | Paires | Médiane | 95ᵉ centile |
| --- | ---: | ---: | ---: |
| Prise entière | 952 | 19,7 px | 85,6 px |
| 88 à 95 s | 34 | 28,6 px | 66,1 px |
| 143 à 150 s | 11 | 47,6 px | 94,1 px |

La valeur extrême de 711,8 px à 99,703 s s’accompagne d’une dispersion d’environ 179 px. Les détails utilisés se contredisent fortement. Le diagnostic peut signaler cet instant sans en déduire une translation réelle. Le journal de 0.9.7 ne contient pas la luminance de la caméra avant incrustation. Il serait incorrect de présenter les chiffres des scènes qui suivent comme une nouvelle exécution de la V1 sur cette vidéo.

~~~sh
python -B tools/read-session.py JOURNAL.jsonl.gz --video 1
python -B tools/check-ground.py JOURNAL.jsonl.gz --video 1 --window 0 228.769 --window 88 95 --window 143 150
~~~

## Calcul sur des scènes de dimensions connues

La [scène de parquet](../tools/tests/fr/arpet/app/lite/RoomReplay.java) produit un plan de luminance de 128 × 192 échantillons tous les 33 ms. L’objectif démarre à 1,56 m de hauteur et à 1,47 m de l’appui, avance de 65 cm et descend de 73 cm avant de remonter. Les tours complets durent 15 s. Le fond bouge, l’orientation comporte une dérive, la lumière varie. Les positions exactes servent à générer les vues et à noter les résultats. Le traitement utilise les classes Java de suivi. Une solution complète est demandée toutes les cinq vues. Son résultat arrive deux vues plus tard, en plus de 87 ms d’acquisition simulés.

Les trois colonnes sont des réglages du **même code 9752cb6**. A utilise la recherche complète seule. B lui ajoute la chaîne rapide et le travail sur les lignes et les jonctions. C ajoute la comparaison du sol sous l’ancre en Fixe. Aucun échantillon d’accélération n’est fourni dans cette première série. Le budget des travailleurs est simulé pour éviter de dépendre de la charge du PC. Deux exécutions consécutives de C ont donné les mêmes lignes de résultats. L’erreur d’appui est la distance 2D entre la projection attendue et celle de la caméra estimée, ramenée à 2 176 px de hauteur. L’erreur de taille compare les diamètres projetés au centre d’une boule de 48 cm.

| Cas | Scène | Appui au 95ᵉ centile A → B → C | Taille, erreur maximale A → B → C | Caméra 3D, erreur quadratique moyenne C |
| --- | --- | ---: | ---: | ---: |
| 0 | Approche et flexion | 30 → 13 → 12 px | 18,8 → 1,0 → 1,0 % | 1,4 cm |
| 1 | Joints en biais | 26 → 8 → 8 px | 20,2 → 1,2 → 1,3 % | 1,4 cm |
| 2 | Contraste faible | 93 → 14 → 13 px | 19,0 → 2,0 → 1,5 % | 1,6 cm |
| 3 | Masquage partiel et trois images blanches | 51 → 8 → 8 px | 27,5 → 7,4 → 7,4 % | 1,4 cm |
| 10 | Tour complet | 69 → 17 → 11 px | 26,0 → 2,8 → 1,4 % | 1,8 cm |
| 12 | Tour à faible contraste | 356 → 8 → 8 px | 37,6 → 1,3 → 1,0 % | 1,5 cm |
| 32 | Sens inverse à faible contraste | 338 → 45 → 10 px | 24,9 → 4,3 → 2,5 % | 2,0 cm |
| 18 | Tour sur sol sans joint | 44 → 7 → 6 px | 15,5 → 1,7 → 1,6 % | 2,4 cm |
| 13 | Tour avec masquage et trois images blanches | 89 → 23 → 10 px | 27,3 → 7,9 → 7,9 % | 1,6 cm |

Le cas 1 montre une petite dégradation de l’erreur maximale de taille. Le cas 32 conserve une pointe d’appui de 43 px. Sur les surfaces répétitives, une majorité de correspondances peut viser la mauvaise lame. Le [contrôle de concordance](https://github.com/goldaj/arpet/commit/12b8b9b102fba88541506e2f942856348ca52328) distingue un rapprochement local et un retour à une ancienne vue. Dans le [test de la zone d’appui](../tools/tests/fr/arpet/app/lite/GroundContactTest.java), la caméra comporte aussi une erreur imposée de position et d’échelle. Le détecteur accepte 101 vues sur 106 à faible contraste, avec 14,2 mm d’écart au 95ᵉ centile sur la mesure du décalage. Il écarte les trois séries de 106 vues de rayures identiques, de bruit et de surface unie. Ces critères ont été réglés sur des scènes générées.

### Cas où les images manquent

Le [test de chaîne rapide](../tools/tests/fr/arpet/app/lite/RapidTrackTest.java) retire 40 images de la recherche complète pendant 1,32 s, tout en conservant les petites images pour la chaîne rapide. La pointe de l’erreur d’appui passe de 260,3 à 1,5 px sur une hauteur de 2 400 px. L’erreur maximale de taille passe de 38,47 à 0,26 %. Ce cas favorable fournit des recalages complets exacts avant et après le trou.

Le [test de relais inertiel](../tools/tests/fr/arpet/app/lite/RapidGapTest.java) supprime aussi l’information visuelle des trois petites images au milieu du mouvement. Il utilise des accélérations bruitées échantillonnées toutes les 11 ms. Les deux calculs reçoivent les mêmes images et mesures. Seul le relais court change. Les contrôles incluent un freinage jusqu’à l’arrêt, un choc, une absence de capteur, une rupture d’horloge et un nouveau recalage.

| Cas | Hauteur, erreur maximale sans → avec relais | Taille, erreur maximale sans → avec relais | Appui, maximum sans → avec relais |
| --- | ---: | ---: | ---: |
| 3 | 8,2 → 2,2 cm | 7,4 → 1,5 % | 20 → 10 px |
| 13 | 10,1 → 3,8 cm | 7,9 → 1,6 % | 35 → 17 px |
| 23, déplacement frontal | 8,2 → 2,6 cm | 7,4 → 1,7 % | 20 → 12 px |
| 33, tour inverse | 8,3 → 2,5 cm | 7,4 → 1,7 % | 21 → 12 px |

### Reproduire sur PC

~~~sh
bash tools/check-core.sh --audit
bash tools/check-core.sh --room 32
bash tools/check-core.sh --room 32 contact
bash tools/check-core.sh --room 13 contact imu
bash tools/check-core.sh --room 13 assist
bash tools/check-core.sh --room 32 contact slow
bash tools/check-core.sh --room 32 contact load
~~~

Sans option, lire la première et la troisième ligne pour A et B. `contact` donne C. `imu` compare le relais à la tenue de la dernière pose. `assist` envoie les mesures au solveur Python par un canal local. `slow` simule une caméra à environ 30 Hz et un rendu tous les trois échantillons. `load` augmente le temps simulé par consultation de l’horloge de budget pour espacer les comparaisons de texture. Aucun de ces réglages ne constitue une mesure de performance sur téléphone.

## Calcul sur le serveur et retard

Le [service au commit 4ba2a41](https://github.com/goldaj/arpet/tree/4ba2a41943f4ea070defb991a860dd207c8f6234/server) est actif sur le réseau privé. La révision installée et les fichiers exécutés ont été comparés à Git. Le contrôle a constaté zéro redémarrage, environ 12 Mio de mémoire résidente comptabilisée pour le service et des plafonds de 80 Mio et 12 % d’un cœur. L’installation concerne uniquement ce service. Le [protocole, les mesures transmises et l’arrêt de l’aide](RECALAGE_DISTANT.md) sont documentés séparément. Il n’y a aucun entraînement à partir des sessions.

Dans un premier test de transport de 60 fenêtres synthétiques, l’aller-retour médian depuis le PC était de 21,7 ms. Après déploiement du second protocole, une erreur imposée de +10 cm a reçu une proposition de −9,16 cm. Le premier échange a pris environ 475 ms, les sept suivants de 21,7 à 25,1 ms. Il s’agit du résultat du solveur avant filtrage.

Durant une prise Android émulée de la première candidate avec le service actif, 75 réponses ont donné 70 conseils neutres, trois propositions actives et deux refus. Le délai réseau médian était de 28,2 ms, le calcul médian de 0,9 ms et l’âge médian de l’image à la décision de 131,3 ms. Sur sept paires concernées, l’affichage s’écartait davantage des correspondances locales de 4,06 px en médiane malgré une correction de caméra visible de 1,29 cm au plus. Cet effectif réduit a motivé une [montée progressive du gain selon le bruit et le délai](https://github.com/goldaj/arpet/commit/d541c40fa8a758a3c6c1344e64a1a52d7d5ecb5f).

Le [test de retard](../tools/tests/fr/arpet/app/lite/DelayedAssistTest.java) compare des positions connues à la sortie du client Android et du solveur Python réels. La latence de transport est imposée. L’erreur quadratique moyenne de position est exprimée en centimètres.

| Perturbation simulée | Local | 32 ms | 120 ms | 240 ms | 600 ms |
| --- | ---: | ---: | ---: | ---: | ---: |
| Bruit faible | 0,25 | 0,25 | 0,25 | 0,25 | 0,25 |
| Décalage de 10 cm persistant environ 0,92 s | 6,60 | 3,28 | 4,24 | 5,95 | 6,60 |
| Décalage bref | 3,18 | 3,06 | 3,18 | 3,18 | 3,18 |
| Perte avec reprise locale | 3,56 | 3,27 | 3,51 | 3,56 | 3,56 |
| Positions issues du traitement des images du cas 13, sans mémoire de l’appui | 2,431 | 2,414 | 2,428 | 2,431 | 2,431 |

Les quatre premières lignes imposent des erreurs. La dernière repose sur la chaîne optique, le relais et des mesures inertielles générées. Lorsque l’estimation locale est déjà bonne, le gain du serveur est très faible. À 600 ms, les réponses n’ont aucun effet. Les limites sur l’âge s’appliquent en plus du temps déjà écoulé pendant l’acquisition et le calcul local.

## Application et livraison privée

La [RC1, code 19](https://github.com/goldaj/arpet/tree/d5a1d112e5b922dfe35f66ff798c5059514143be), avait passé [sa CI](https://github.com/goldaj/arpet/actions/runs/49010178927). La RC2 porte le code **20**. Son APK privé signé de 1 223 248 octets a pour SHA-256 `5a58950d1f1d20861f6b11577d1bd139d8028522ce6c716d922af9da78a7a1bd`. Il conserve le signataire historique de test et désactive le débogage. Le fichier privé a été remplacé et vérifié au même emplacement. Seul le nouvel APK AR Pet reste visible à cet emplacement. La compilation publique de CI est locale et signée séparément. Le paquet privé ne figure pas dans Git.

| Vérification du 12 décembre 2026 | Constat |
| --- | --- |
| Moteur, Android et service | Audit JVM complet, 25 contrats du moteur dont dix minutes virtuelles de mouvements, 19 tests Python de diagnostic, 8 tests Python de serveur, compilation, lint et CI publique réussis. Lint du paquet privé sur le poste, zéro erreur et neuf avertissements, dont huit sur le verrouillage portrait et un sur un dossier de ressources local. |
| Mise à jour Android 13 émulé, écran 540 × 960 | 0.9.7 → RC1 → RC2, première date d’installation conservée. Empreinte de l’APK installé vérifiée. Ouverture de Simulation, retour, ouverture de Lite, retour. ARCore indisponible sur cet émulateur. Test de l’accueil hors ligne, rétablissement du réseau puis succès en 35,4 ms. |
| [Interactions](https://github.com/goldaj/arpet/commit/f631a6a29ede77f6e007908f24da1cc3d9fe1f81) et [lisibilité](https://github.com/goldaj/arpet/commit/0cb53047226e8520f06e9fffe5701d6de2f09564) pendant la préparation de la RC1 | Profil vierge, préférences après relance, changement Fixe/Libre, désactivation du VPS, câlin, trois étoiles, partie terminée et danse accessible à dix points. Essai à 140 % avec Tout et Mesures. La cible tient compte de la carte. La limite d’âge stricte du toucher direct a été rétablie ensuite. |
| [Rendu](https://github.com/goldaj/arpet/commit/19d171d51b4b89ce339bbcb9174a6c4a91b1e589) | Observation du modèle en émulation et contrôles de géométrie, du regard, du repos, des transitions et des trois niveaux de pelage. Les essais de 74 fins de bond donnent une chute maximale de 7,42 mm sur le banc. L’apparence reste procédurale. |
| Capture RC2 avec Tout, Mesures et changements synthétiques d’accélération | L’archive exportée contient le MP4 H.264 sans son de 30,55 s et le journal fermé à la fin de la prise, 8 915 événements sans trou ni perte déclarée. Les 1 486 024 octets du journal exporté constituent un préfixe exact du fichier local qui a continué. Le sélecteur Android garde sa propre durée. L’option Drive avec les deux fichiers est présente. Aucun transfert vers un compte personnel pendant le test émulé. |
| Mesures de cette capture | 352 calculs rapides dont 222 anticipés. Aucune panne de travailleur rapide. 21 retours du VPS, 19 sous le seuil de bruit, un périmé et un désaccord. Aller-retour médian 32,0 ms et âge médian à la décision 347,8 ms. Aucun décalage distant affiché. Déplacement du compagnon et variation du cap en Fixe nuls dans le repère virtuel. Une caméra émulée ne valide pas l’appui dans une pièce réelle. |

Les [commandes de construction](DEVELOPPEMENT.md) et le [parcours reproductible](DIAGNOSTIC.md) permettent d’identifier la prochaine prise. La preuve attendue sur Redmi concerne le point de contact par rapport à un détail **physique**, la taille au point bas, le tour complet, le retour au point de départ, la stabilité en Libre, les obstacles, la cadence et la chauffe en capture. Les tests ARCore, le jugement artistique et une diffusion en boutique restent distincts.
