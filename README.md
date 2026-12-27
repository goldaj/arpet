# AR Pet

**15 décembre 2026 · Android 1.0.0-rc.13 (31) · `develop`**

**[RC13, densité et délais](docs/ESSAIS_RC13.md)** · [Tests sur téléphone](docs/DIAGNOSTIC.md#campagne-100-rc13-du-15-décembre-2026) · [Rapport initial](docs/RELAIS_SPATIAL.md) · [Vingt tickets spatiaux](docs/BACKLOG.md#suite-spatiale-de-la-rc8)

**Une pièce choisie, un seul plan 3D.** En Lite, toutes les visites du lieu contribuent au même dessin. Le téléphone relit les anciennes mesures, raccorde les vues compatibles et montre le sol, le mobilier observé et les parois. Les mesures encore impossibles à situer sont conservées. Les visites, les ajustements et les poids appris restent sur le téléphone.

Moka est une boule de poils noire de 48 cm que l’on peut placer au sol, observer de près et caresser. En Libre, il explore les environs, observe la pièce et choisit ses pauses. En Fixe, il garde sa position et son cap dans la scène. Les réactions, le regard et le pelage restent animés. Le jardin conserve ses activités entre deux rencontres.

[Première version](docs/VERSION_1.md) · [Flexion et virages](docs/ESSAIS_RC5.md) · [Mobilier et appui A4](docs/ESSAIS_RC4.md) · [Essais de la RC3](docs/ESSAIS_RC3.md) · [Scènes et VPS](docs/ESSAIS_V1.md) · [Tickets V1](docs/BACKLOG.md#première-version-android) · [Journal](docs/CONVERSATIONS.md)

**[Visites et occultations en RC8](docs/ESSAIS_RC8.md)** · [Les vingt améliorations](docs/ESSAIS_RC6.md#les-vingt-changements-et-leurs-contrôles) · [Protocole de la RC8](docs/DIAGNOSTIC.md#campagne-100-rc8-du-13-décembre-2026) · [Quatre prises sur téléphone](docs/DIAGNOSTIC.md#quatre-prises-courtes-pour-le-redmi) · [Vingt priorités](docs/BACKLOG.md#vingt-priorités-du-13-décembre) · [Liste d’origine et référence RC5](docs/BACKLOG.md#suite-de-la-rc5).

## Essayer sur le téléphone actuel

1. **Installer.** Sur la ligne de test privée, conserver l’application et ouvrir la mise à jour signée fournie au propriétaire. L’[artefact public de la CI](https://github.com/goldaj/arpet/actions/workflows/ci.yml?query=branch%3Adevelop) sert à une installation de développement séparée. Il a sa propre signature et utilise le suivi local. Les deux portent le même identifiant Android. Une désinstallation efface le profil.
2. **Régler la hauteur.** Sur l’accueil, toucher **Régler**. Indiquer la distance verticale entre le sol et l’objectif au début de la scène. Ce réglage reste mémorisé. Le laisser inchangé pendant la flexion et la remontée.
3. **Vérifier l’aide distante si elle est proposée.** Activer le réseau privé du téléphone et toucher **Tester**. Le retour indique un temps d’aller-retour sur une trajectoire synthétique. Le suivi local reste disponible hors ligne. [Fonctionnement et données transmises](docs/RECALAGE_DISTANT.md).
4. **Ouvrir AR Lite.** Autoriser la caméra. En Fixe, viser une surface texturée, toucher un repère au sol, s’approcher, fléchir puis tourner autour. Le point d’appui est estimé. Le message **Sol reconnu** indique que deux comparaisons du sol se confirment. Un sol uniforme, une occultation, le flou ou un changement de pièce peuvent faire dériver la pose.
5. **Sur un sol peu détaillé.** En Fixe, poser une feuille blanche A4 bien à plat sur un fond contrasté. Activer **Réglages → Poser sur une feuille A4** et viser la feuille entière au centre. Laisser la feuille en place. Ce repère est facultatif. **Annuler** quitte la visée. Une fois le placement confirmé, toucher un autre endroit du sol pour reprendre le suivi habituel.
6. **Interagir.** Toucher le pelage ou **Câlin**, lancer **Jouer** puis attraper trois étoiles. Un câlin et une partie réussie donnent les dix points nécessaires à la danse. Le crayon permet de renommer le compagnon. **Libre** ajoute la promenade et le rappel. **Menu** quitte la scène. Le profil reste sur l’appareil.

## Explorer une pièce en RC13

- **Visites existantes.** Rouvrir la carte après mise à jour pour relire les mesures fines et les anciens repères. Aucun nouveau tournage n’est nécessaire pour cette étape. Les archives restent intactes.
- **Nouvelle visite.** Le nom du lieu affiche le débit des trois dernières secondes en **mes./s**. Plusieurs mesures peuvent viser le même endroit. Une seconde passe locale travaille sur d’autres pixels dès que des vues décalées sont disponibles. Consulter **Détails** pour les mesures conservées, retrouvées par recoupement ou vérifiées après le passage de la caméra.

- **Hauteur de l’objectif** en Lite attend une validation explicite. Fermer les réglages annule la modification en attente. L’action **Recaler** fonctionne aussi à hauteur inchangée.
- Depuis l’accueil, ouvrir **Mes cartes 3D** et choisir le lieu. En Lite, toucher le **nom du lieu** pour consulter son dernier état. **Changer** sert à sélectionner une autre pièce. Les messages **Cadre le sol** et **Décale-toi** indiquent une absence de mesure récente. Laisser un peu de sol texturé à l’image et se déplacer latéralement.
- **Relief** présente les surfaces et les arêtes. Tourner et incliner avec un doigt. Pincer pour changer d’échelle, déplacer à deux doigts ou toucher deux fois un point pour l’agrandir. Toucher une arête blanche pour sa longueur ou un point pour sa hauteur. **Points**, **Dessus** et **Recentrer** permettent de vérifier ce qui a réellement été observé. Les étiquettes donnent la hauteur estimée de surfaces observées. Un nom suivi de « ? » est une suggestion.
- **À revoir** distingue les endroits peu vus, les changements et certaines cases sans mesure. **À scanner** puis **Suivant** les agrandit successivement. Un trou peut être un passage.
- **Détails** indique ce qui a été situé et ce qui reste à compléter. Si **Situer** apparaît, un aperçu permet de placer les mesures orange sur le plan vert. Déplacer avec un doigt et tourner à deux doigts ou par pas de 5°. En cas de doute, annuler et continuer la visite. Après validation, **Détails → Annuler le dernier placement** permet de revenir en arrière. Un placement manuel ne modifie que le dessin. Une correspondance mesurée prend ensuite la priorité.
- **Réglages → Voir l’apprentissage de Moka** montre le suivi de la caméra, la fiabilité du relief, l’appui au sol et les trajets. Les quatre modèles fonctionnent sur le téléphone, dans toutes les pièces. **Apprendre entre les sessions** permet de les suspendre. Leur remise à zéro est indépendante de l’oubli d’un lieu.
- **Lieu** choisit la fiche. Une reconnaissance de l’apparence peut la suggérer. Seul un recalage géométrique crédible permet de réutiliser les anciennes positions. Les passages et meubles probables influencent la préférence en Libre. L’image courante reste nécessaire pour masquer Moka.

- **En marche**, Moka peut dépasser par un côté libre puis se poser sur un point du sol. Le choix tient compte de la direction des pas, des obstacles et de quelques vues récentes. Tourner la caméra à l’arrêt ne suffit pas à lui faire suivre un trajet.
- **En Fixe comme en Libre**, le suivi vertical confronte les variations de vitesse calculées sur les images et les accélérations du téléphone. Un mouvement brusque, une pièce peu texturée ou un changement de sol restent difficiles.

- **Libre → Rayon** règle la promenade de 1,50 à 6 m par pas de 25 cm. Le réglage initial est 2 m. Si le rayon diminue, Moka rentre dès qu’il trouve un passage. La carte montre cette limite en pointillés. Il peut aussi rester près d’une assise ou aller sous une table quand la hauteur et le sol sont confirmés.
- **Réglages → Objets, relief et occultations** active le calcul sur l’appareil. Le modèle détecte des catégories courantes. Les déplacements de la caméra aident à estimer les distances. Les contours et les masques restent imparfaits en mouvement rapide. Désactiver cette option permet de comparer la fluidité sur le même trajet.
- **Lieu** en haut de Lite permet de confirmer la pièce proposée, d’en choisir une autre ou d’en créer une. Chaque nouvelle vue nette et distincte enrichit le même lieu tout au long de la scène, avec ou sans vidéo. Si le lieu reste indéfini, attribuer les repères à l’arrêt de la vidéo ou les écarter. **Réglages → Gérer mes lieux** permet de consulter ou d’oublier une pièce. Aucun repère de pièce n’est partagé avec le VPS. Chaque scène conserve son propre repère de sol.
- **Sur l’accueil**, toucher l’activité sous Moka pour ouvrir le carnet et ajouter le widget du jardin si le lanceur le permet. Le temps écoulé fait avancer le jardin, sans caméra ni suivi en arrière-plan.

| Mode dans le même APK | Usage |
| --- | --- |
| [AR Lite](docs/AR_LITE.md) | Priorité sur le téléphone actuel. Caméra, orientation, accélération, pas facultatifs, mémoire de la scène et assistance facultative du serveur privé. |
| [Simulation](docs/SIMULATION.md) | Observer le modèle, comparer trois niveaux de pelage et vérifier les transitions sans caméra. |
| [ARCore](docs/RECETTE_POC.md) | Suivi natif sur appareil compatible. Essai sur Pixel 8a différé. |

**Dégager la vue.** Le bouton aux quatre coins en haut à gauche masque les panneaux. Le toucher à nouveau ou utiliser Retour pour les rétablir. **Tracés → Tout** laisse les constructions, le chronomètre et la carte à l’écran. Toucher la carte la déplace de l’autre côté. Dans **Tout** et **Calculs**, les traits vert pâle montrent les mouvements locaux après retrait de la rotation. Les tirets orange signalent des zones qui défilent moins vite. Leur couleur s’intensifie quand ces zones contribuent au suivi.

**Filmer un essai.** Toucher le rond rouge, autoriser Android, choisir AR Pet si proposé et arrêter avec le carré. MP4 sans son dans `Movies/ARPet`. Sur Android 10 et suivants, un journal compressé par lancement se trouve dans `Download/ARPet`, y compris sans vidéo. Les noms intègrent la version. **Vidéos, journaux et Drive** permet de copier les deux fichiers vers un dossier autorisé ou de reprendre la dernière prise. Pour un transfert manuel, choisir **Ouvrir Drive avec les 2 fichiers**. Les originaux restent sur le téléphone. Voir le [guide des mesures et des tracés](docs/DIAGNOSTIC.md).

## Construire et vérifier

JDK 17, Gradle 8.11.1, SDK Android 35, build-tools 35.0.0, Python 3.10+ et Bash. La première compilation Android télécharge aussi le [modèle de segmentation](docs/ESSAIS_RC6.md#objets-et-occultations) et en vérifie l’empreinte. Une fois les dépendances en cache, la construction fonctionne avec `--offline`. Depuis la racine du dépôt, avec `ANDROID_HOME` configuré, exécuter les contrôles suivants.

~~~sh
bash tools/check-core.sh --audit
python -B -m unittest discover -s server/tests
python -B -m unittest discover -s tools/tests
gradle --no-daemon :core:check :app:lintDebug :app:assembleDebug
python -B tools/check-package.py app/build/outputs/apk/debug/app-debug.apk
~~~

La [CI](.github/workflows/ci.yml) vérifie la signature, le manifeste et les tests, puis publie `arpet-unified`. Le script JVM fonctionne sans SDK Android. Il dialogue avec le calculateur Python par des tubes locaux lors de l’essai de retard. Avec Node.js et le JDK, `node tools/planche.mjs` produit une page WebGL de quinze vues. Les procédures de mise à jour et de contrôle sur Android figurent dans [Développement](docs/DEVELOPPEMENT.md).

## Cadrage et historique

- [Essai en Libre et tracés 0.9.7](docs/ESSAIS_097.md), [trois prises 0.9.6](docs/ESSAIS_096.md), [carte en Libre](docs/CARTE_LITE.md), [contours](docs/SCENE_LITE.md), [orbite](docs/ORBITE_LITE.md), [flexion](docs/HAUTEUR_LITE.md), [mémoire de session](docs/MEMOIRE_LITE.md).
- [Reprise initiale](docs/REPRISE.md), [28 tickets et critères](docs/BACKLOG.md#backlog-prioritaire-de-reprise-du-poc) et [audit initial](docs/audit/README.md).
- [POC](docs/POC.md), [vision du projet](docs/CONCEPTION.md) et [direction artistique](docs/DIRECTION_ARTISTIQUE_POC.md). Le rendu procédural et les seuils de mouvement restent à évaluer sur téléphone.
- [Architecture](docs/architecture/ADR-001.md), [application unifiée](docs/UNIFIED.md), [développement](docs/DEVELOPPEMENT.md) et [recette](docs/RECETTE_POC.md).
- [Ancienne procédure, branches et APK par variante](https://github.com/goldaj/arpet/blob/b7f1d81ac852cbbd0ebbb81a02d385a15b6a4414/README.md#historique-du-projet-avant-unification).

## Licence

Le code et la documentation d’origine de goldaj sont sous [licence MIT](LICENSE). Les composants tiers conservent leurs propres conditions. Les [notices des composants de vision](app/src/main/assets/NOTICE.txt) précisent que LiteRT et le modèle DeepLab V3 sont fournis sous [licence Apache 2.0](app/src/main/assets/Apache-2.0.txt). Les conditions d’ARCore restent applicables à son utilisation.
