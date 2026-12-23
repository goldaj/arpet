# Android 1.0.0-rc.4 · Les meubles et le point de contact

**12 décembre 2026 · [Code de la RC4](https://github.com/goldaj/arpet/tree/16fda305507de84979ea09f344fbfccf68eb11fb) · [Contrôles GitHub](https://github.com/goldaj/arpet/actions/runs/49028755862) · [Protocole](DIAGNOSTIC.md#campagne-100-rc4-du-12-décembre-2026) · [Tickets](BACKLOG.md#première-version-android)**

## Ce que montre cette campagne

L’objectif est de pouvoir s’approcher, descendre l’objectif, se relever et faire le tour d’un compagnon resté au même endroit. En Fixe, un déplacement nul de son corps dans le programme vérifie le verrou. La dérive perçue dépend encore de la pose estimée de la caméra. Le [rapport V1](ESSAIS_V1.md) décrit le dernier essai du propriétaire en 0.9.7 et le recul autonome en Libre. La [RC3](ESSAIS_RC3.md) a travaillé sur la projection au moment de la capture. Les résultats chiffrés ci-dessous proviennent de scènes calculées et d’un émulateur.

**Le suivi courant reste utilisable à main levée sans accessoire.** En présence de mobilier, une zone plus proche de l’objectif peut se déplacer plus vite dans l’image que le sol. La confondre avec le sol déforme à la fois la translation et la hauteur. Sur sol uniforme, une feuille blanche A4 fournit en plus un appui physique facultatif et une mesure d’échelle en Fixe.

## Suivi habituel en présence de mobilier

[Changement de suivi](https://github.com/goldaj/arpet/commit/cc32e8925ec8440972cb67dce5af9be8a896158e) · [Scène](../tools/tests/fr/arpet/app/lite/RoomOcclusion.java) · [Calcul local](../app/src/lite/java/fr/arpet/app/lite/ForegroundMotion.java).

- Les déplacements mesurés entre deux images sont confrontés aux accélérations du téléphone sur l’intervalle correspondant. Le logiciel peut pondérer les estimations concurrentes, reconnaître une surface surélevée probable ou passer brièvement à l’inertie.
- Une face proche peut confirmer le sens du mouvement sans donner une distance utilisable. Un désaccord sans nouvel appui interrompt le relais après 475 ms, ou 740 ms après une surface surélevée confirmée. Des limites indépendantes s’appliquent à l’échelle. Le contrôle de cohérence d’une ancienne vue garde accès au mouvement optique d’origine.
- Les essais de l’appareil précédent ont servi à choisir des ordres de grandeur pour les capteurs. Sur les 12 156 événements d’accéléromètre de la prise 0.9.7, l’intervalle médian avoisine 19,2 ms. Les scènes emploient des mouvements connus, des perturbations et des retards ajoutés. Elles ne reproduisent pas les images privées.

La comparaison emploie la même scène et les mêmes entrées. L’estimateur de la [RC3](https://github.com/goldaj/arpet/tree/35388373e63ac4c1630757bb24f7fd25f7a07c58) a été rejoué avec le banc récent, en retirant uniquement les appels aux nouvelles fonctions absentes et en utilisant le mouvement direct d’origine. Le serveur ne participe pas à ces mesures. Le test projette le point au sol sur une image de référence de 1 080 × 2 176 pixels. Le p95 est le seuil sous lequel se situent environ 95 % des observations d’un parcours. Le tableau donne ensuite la médiane des parcours. La taille est évaluée sur une section de diamètre constant, indépendamment de la respiration.

| Série | Mesure | RC3 | RC4 |
| --- | --- | ---: | ---: |
| 37 parcours Fixe | p95 du point de contact | 376 px | 39 px |
| Même série, point visible | p95 du point de contact | 322,3 px | 35,5 px |
| Même série | Racine de l’erreur quadratique moyenne de position 3D | 30,8 cm | 4,9 cm |
| Même série | Pic d’erreur de hauteur | 19,2 cm | 6,9 cm |
| Même série | Pic d’erreur de taille | 21,2 % | 6,5 % |
| 6 parcours sans appui Fixe | p95 de projection de la caméra de Libre | 602 px | 37,5 px |
| 14 autres combinaisons de sol, capteurs et mobilier | p95 du point de contact | 563 px | 92,5 px |
| 6 flexions lentes | p95 du point de contact | 9 px | 8,5 px |

Les 37 parcours incluent quatre témoins sans meuble. Le p95 arrondi baisse dans 32 cas et reste identique dans cinq. Le scénario 101 passe de 434 à 28 px et son pic d’erreur de taille de 72,2 à 6,9 %. Les résultats de Libre isolent la caméra. Ils ne mesurent pas la capacité du compagnon à trouver un chemin dans une pièce réelle.

**Limites observées.** La série Fixe va jusqu’à 248 px au p95 et 16,9 % d’erreur de taille dans le scénario 526. La position 3D y atteint 57,8 cm d’erreur avant de retrouver la zone initiale. L’écart final augmente sur six trajets, malgré le meilleur suivi sur l’ensemble de la séquence. Le pic d’erreur de hauteur du parcours 400 monte de 1,5 à 1,6 cm. Lors des flexions lentes, le pic d’erreur de taille augmente de 3,6 à 4,9 % sur 804 et de 1,4 à 1,5 % sur 826. Les deux trajectoires exploratoires 303 et 323 traversaient le volume du meuble et ont été écartées. Un objet virtuel peut encore apparaître devant un élément réel qui devrait en cacher une partie.

### Reproduire les séries de la RC4

Les chiffres de chaque code donnent le trajet, le décor et l’obstacle. Les options restent actives après leur apparition. Le mode `--raw` sur la RC4 seule désactive un étage de calcul. Il ne reconstitue pas la RC3 complète.

~~~sh
bash tools/check-core.sh --furniture 0 1 4 6 24 26 100 101 103 104 106 107 120 400 402 405 406 426 503 526 601 606 706 321 322 324 326 427 502 506 523 602 607 621 721 724 727 --free 0 101 402 406 503 26
bash tools/check-core.sh --furniture 801 804 824 826 --alt 800 806 110 111 116 127 183 412 415 416 483 486 514 536 611 726
~~~

## Appui A4 en Fixe

[Détection des côtés](../app/src/lite/java/fr/arpet/app/lite/PaperSurface.java) · [Accords et pose](../app/src/lite/java/fr/arpet/app/lite/PaperAnchor.java) · [Mouvement court](../app/src/lite/java/fr/arpet/app/lite/PaperTrajectory.java) · [Relecture](../tools/tests/fr/arpet/app/lite/PaperReplay.java).

La recherche est locale et activée uniquement à la demande. Elle exploite la luminance déjà disponible. Un calcul indépendant conserve au plus une image en cours et une en attente. L’intervalle demandé dépend du coût récent. Les résultats d’un flux précédent sont invalidés. La caméra, le suivi naturel et le rendu continuent pendant l’analyse.

1. Rechercher une région claire isolée. Rectifier selon la gravité et les paramètres de la caméra. Affiner les quatre bords, vérifier le contraste, les proportions et la perspective. La référence choisie mesure 210 × 297 mm.
2. Centrer la feuille entière au départ. Le compagnon s’écarte de l’affichage pendant cette visée. Trois détections compatibles autorisent le placement unique. Annuler ou Retour rétablit les commandes. Une fois la feuille reconnue, sa perte ne suffit jamais à masquer le compagnon ou déplacer son point virtuel.
3. Associer chaque observation à la pose de sa propre image. Les mesures de plus de 225 ms sont écartées. La correction ajuste la caméra affichée. La marche, le rayon de promenade, la carte, le serveur et le réglage de hauteur initial restent indépendants.
4. Entre deux observations, estimer la vitesse sur une série courte en tenant compte des accélérations, du biais et des moments de ces accélérations. La projection depuis la dernière observation est limitée à 1,015 s et 1,12 m avec une couverture continue des trois axes. Si le suivi naturel et les observations concordaient, le suivi naturel reprend progressivement le relais. Une reprise proche de la trajectoire prévue peut amortir l’erreur pendant les trois confirmations. Un téléphone reconnu comme immobile refuse un déplacement incompatible de la feuille.

### Résultats avec feuille

Sur six séries de 105 vues calculées chacune, le détecteur trouve les 630 feuilles et l’écart de centre reste sous 1,1 px au p95 de chaque série. Douze séries de 105 vues sans forme valable, avec contours interrompus, forme incorrecte ou plusieurs candidats ne produisent aucune détection. La série à faible contraste n’en produit que 11 sur 105. Une feuille de format A3 ou A5 possède les mêmes proportions. La géométrie seule ne garantit ni l’identité ni les dimensions d’un rectangle réel.

Chaque parcours ci-dessous contient 530 images. L’ancre est attribuée une seule fois. La feuille disparaît pendant 24 images, soit 792 ms. Sa disparition conserve le décor de départ. La colonne « pendant la perte » comprend aussi le retard de calcul et les premières confirmations du retour. Les mesures d’appui sont en pixels pour une hauteur de 2 176 px. Les mesures de taille indiquent le pic d’erreur relative.

| Code | Conditions | p95 global | p95 pendant la perte | Pire écart | Taille |
| --- | --- | ---: | ---: | ---: | ---: |
| 10001 | Tour et flexion sur parquet | 2,4 | 9,8 | 10,4 | 1,0 % |
| 10011 | Même geste avec 1,18 m indiqués pour 1,56 m au départ | 2,4 | 12,7 | 15,9 | 1,0 % |
| 11301 | Tour et flexion sur fond presque uni | 2,5 | 42,1 | 45,7 | 0,7 % |
| 11314 | Fond presque uni, 1,18 m indiqués, quatre images de retard | 5,6 | 86,8 | 110,0 | 1,0 % |
| 30521 | Tour inverse, sol bruité, 1,75 m indiqués | 2,5 | 27,7 | 30,1 | 1,2 % |
| 80212 | Flexion lente avec flou, deux images de retard | 4,2 | 18,9 | 20,5 | 1,2 % |

En déplaçant la perte au début de la flexion, avec un autre bruit de capteurs et une recherche toutes les quatre images, les six p95 vont de 4,3 à 9,2 px. Le pire écart vaut 55,5 px. L’erreur maximale de taille atteint 5,5 % et celle de hauteur 6 cm. La scène est construite pour évaluer la correction autour d’un repère connu. Une comparaison directe avec les scènes de mobilier serait trompeuse.

~~~sh
bash tools/check-core.sh --paper 10001 10011 11301 11311 30222 30521 80301 11314 10202 80112 80212 10000 20002
JAVA_TOOL_OPTIONS="-Darpet.paper.alt=true -Darpet.paper.stride=4 -Darpet.paper.begin=54 -Darpet.paper.frames=18" \
  bash tools/check-core.sh --paper 11302 31323 10001 80212 10521 30001
~~~

Lire le premier chiffre comme le trajet, les deux suivants comme le décor. L’avant-dernier règle la hauteur initiale (0 pour 1,56 m, 1 pour 1,18 m, 2 pour 1,75 m). Le dernier fixe le retard du calcul en images de 33 ms. Les résultats utilisent les prises et mouvements calculés. Le coût et la stabilité sur téléphone restent à contrôler.

## Contrôles Android et livraison

**APK privé signé** · `1.0.0-rc.4`, code 22, 1 273 032 octets. SHA-256 `5065f9e17fcdc024145d83e61bcc93f40e79bbd3e91e1735871cb26b1edf0e6c`. Même signataire que la RC3. Configuration du service privé présente, paquet non débogable, un lanceur et trois activités de scène. Fichier remplacé sur place, empreinte et taille relues sur Drive. Un seul APK AR Pet dans la destination privée. Les sources publiques ne contiennent ni destination privée ni clé.

| Vérification du 12 décembre 2026 | Résultat |
| --- | --- |
| Java 17 et audit | `bash tools/check-core.sh --audit` terminé. Le test A4 couvre les horodatages, la pose intermédiaire, le repos, le rejet d’une feuille déplacée, la reprise et l’arrêt du calcul. |
| Compilation et analyse Android | `:app:assembleRelease :app:lintRelease :core:check` réussis. Aucune erreur. Neuf avertissements locaux, dont huit relatifs à l’orientation portrait et un dossier local hors Git. Les deux tâches GitHub sont vertes. |
| Outils | 30 tests du lecteur et des outils après la [séparation des effets VPS et A4](https://github.com/goldaj/arpet/commit/168650acf1cbacf8c8e4b6ea432eb8f435233aac), 8 tests du serveur. |
| Android 13 émulé | Installation par-dessus la version d’essai, date d’installation conservée et empreinte du paquet installé vérifiée. Navigation Simulation et Lite, vue dégagée, enregistrement et retour. Viseur A4 dégagé, annulation par bouton et Retour. Aucune feuille sur la mire animée, 78 recherches sans résultat. |
| VPS privé | Mode avion de l’émulateur avec réseau coupé, indisponibilité affichée. Après rétablissement, test synthétique réussi en 23,8 ms à chaud. Pendant l’enregistrement, 85 réponses, aller-retour médian 29,5 ms, âge médian à la décision 170,7 ms. 61 résultats neutres, 23 accords, une correction appliquée. |
| Vidéo et journal | Archive ZIP relue, deux entrées valides. Une piste vidéo H.264 de 544 × 960, 57,66 s, sans son. Le journal exporté contient 19 178 événements jusqu’à la finalisation et correspond octet pour octet au début du journal de la session. Après le sélecteur, le même journal atteint 22 974 événements sans rupture ni perte signalée. |
| Fixe | Sur 1 058 mesures du monde, position et cap virtuels conservés, y compris au retour du sélecteur. Les variations de caméra devant la mire ne donnent aucune mesure de précision physique. |

Le sélecteur de copie bénéficie d’un maintien temporaire de la session pendant deux minutes. Le retour après une interruption plus longue ou une destruction du processus reste à distinguer d’un simple changement d’écran. Le choix du fournisseur, la confirmation et la synchronisation Drive restent à l’utilisateur et à Android.

## Vérification encore nécessaire sur téléphone

Comparer le même geste en Fixe sur un détail naturel et, séparément, sur la feuille. Ne pas modifier le réglage de hauteur pendant le mouvement. Examiner le point d’appui, la taille au point le plus bas et la position après la remontée. Vérifier la cadence, l’échauffement avec vidéo, les erreurs devant des meubles et les effets de la liaison réelle. Les essais ARCore sur un appareil compatible et l’avis artistique restent distincts.
