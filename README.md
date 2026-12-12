# AR Pet

**12 décembre 2026 · Branche `develop` · APK Android unique 0.9.7-dev (18)**

Une boule de poils noire de 48 cm, animée en 3D. Le prototype fonctionne au premier plan. La promenade autonome vise un rayon de 2 m. Le compagnon peut rester visible au-delà pendant son rattrapage. Les quatre comportements sont l’attente, la promenade, le rattrapage et le repos.

[Tester la carte en Libre](docs/CARTE_LITE.md) · [Repérer les contours de la pièce](docs/SCENE_LITE.md) · [Tourner autour du compagnon](docs/ORBITE_LITE.md) · [Descendre et se relever](docs/HAUTEUR_LITE.md) · [Mémoire de session Lite](docs/MEMOIRE_LITE.md) · [Essai, vidéo, journaux et mesures](docs/DIAGNOSTIC.md) · [Reprise initiale](docs/REPRISE.md) · [28 tickets et critères](docs/BACKLOG.md#backlog-prioritaire-de-reprise-du-poc) · [Audit initial](docs/audit/README.md) · [Journal](docs/CONVERSATIONS.md)

## Essayer sur le téléphone actuel

Télécharger **arpet-unified** dans une [exécution réussie de la CI de develop](https://github.com/goldaj/arpet/actions/workflows/ci.yml?query=branch%3Adevelop). Extraire `arpet-unified.apk`. La signature de test peut différer selon la machine de compilation. Android peut refuser la mise à jour si une version signée autrement est déjà installée. Vérifier la version avant de remplacer un ancien test.

| Depuis le menu | Utilisation |
| --- | --- |
| [AR Lite](docs/AR_LITE.md) | **Priorité sur Redmi.** Autoriser la caméra. Le détecteur de pas reste facultatif. Ouvrir Réglages, indiquer la hauteur initiale de l’objectif, laisser ce réglage inchangé pendant les mouvements, conserver Vision, passer de Libre à Fixe et toucher une zone de sol texturée. S’approcher, reculer et faire le tour. Mesures affiche le diagnostic. Tracés superpose les repères. |
| [Simulation](docs/SIMULATION.md) | Observer le modèle, comparer les trois niveaux de pelage et rejouer les transitions sur un sol virtuel. Aucune caméra nécessaire. |
| [ARCore](docs/RECETTE_POC.md) | Suivi natif sur appareil compatible. Essai sur Pixel 8a différé. La localisation facultative sert au diagnostic. |

**En 0.9.7**, **Tracés → Tout** est en tête et réunit les observations 2D, arêtes 3D, calculs et carte. Le choix **Ouvrir Drive avec les 2 fichiers** joint directement le MP4 et son journal. [Résultats de l’essai en Libre](docs/ESSAIS_097.md) · [Étude d’une correction différée](docs/RECALAGE_DISTANT.md).

**Depuis la 0.9.6**, un chevron ambré indique le compagnon hors champ, deux chevrons le situent derrière la caméra. Le placement initial en Libre peut utiliser un appui proche du centre si le point visé est trop proche ou trop loin. [Trois essais, corrections et limites](docs/ESSAIS_096.md).

**Depuis la 0.9.5**, **Tracés → Carte** affiche le téléphone au centre, le compagnon en jaune et les obstacles estimés en rose. Un cercle correspond à un mètre. Les montants confirmés sous plusieurs angles restent brièvement en mémoire. Le mode Libre en tient compte pour ses trajets, même hors champ. En Fixe, ils ne changent ni le point choisi ni le cap. [Détails et protocole](docs/CARTE_LITE.md).

**Depuis la 0.9.4**, active **Tracés → Contours** pour suivre les bords des objets. Le turquoise signale un contour à l’écran et les points blancs indiquent les coins et jonctions. Déplace le téléphone sur le côté en gardant un bord visible. Une arête confirmée en profondeur devient verte pour une verticale, orange pour une horizontale ou violette pour une oblique. **Tout** réunit les couches. **Calculs** garde les anciens repères. **Masquer** conserve l’analyse tant que Vision reste active.

**En Fixe**, le point choisi et le cap du corps sont conservés dans le monde virtuel. Replacer vise le centre de l’image. Une pause courte dans le même mode conserve le placement. Sortir par Menu termine la scène. Si les repères visuels manquent, la pose estimée peut dériver. Revenir vers le sol connu aide le recalage. Depuis la 0.9.1, **Mesures** indique les vues gardées en mémoire et les retours confirmés. La caméra se recale progressivement lorsque deux observations confirment la même zone. La 0.9.2 recherche simultanément la hauteur et le déplacement de la caméra en cas de difficulté. Un bref relais vertical utilise l’accéléromètre pendant les pertes. La 0.9.3 tient compte de l’accélération horizontale pendant les virages, conserve la même position de caméra sur une image répétée et cherche à récupérer le déplacement perdu après une mesure fragile. Seul un essai sur appareil permet de mesurer la dérive physique.

Le retour sur la 0.8 indique un échec du calage dans le monde réel. La 0.9 améliore le suivi des sols peu contrastés et la reprise après une perte. Elle reste à essayer sur téléphone.

**Filmer un essai**. Appuyer sur le rond rouge, autoriser Android, choisir AR Pet si proposé puis arrêter avec le carré. MP4 sans son dans `Movies/ARPet`. Sur Android 10 et suivants, le journal compressé de chaque lancement se trouve dans `Download/ARPet`, y compris sans vidéo. La version et le code de l’APK figurent dans les deux noms. Le menu **Vidéos, journaux et Drive** permet de copier automatiquement les deux fichiers vers un dossier autorisé ou de reprendre la dernière prise. Les originaux restent sur le téléphone. Lire le [protocole et la légende](docs/DIAGNOSTIC.md) avant de partager un essai.

## Construire et vérifier

JDK 17, Gradle 8.11.1, SDK Android 35 et build-tools 35.0.0. Depuis la racine du dépôt, sous Bash pour le premier contrôle.

~~~sh
bash tools/check-core.sh --audit
gradle --no-daemon :core:check :app:lintDebug :app:assembleDebug
~~~

L’APK debug est dans `app/build/outputs/apk/debug/app-debug.apk`. La [CI](.github/workflows/ci.yml) vérifie sa signature et son manifeste, puis le renomme. Le script JVM fonctionne aussi sans SDK. L’option `--audit` ajoute les sondes chiffrées. Avec Node.js et le JDK, `node tools/planche.mjs` produit une page WebGL temporaire de quinze vues. Les essais Android facultatifs sont décrits dans [la reprise](docs/REPRISE.md).

## Cadrage et historique

- [POC](docs/POC.md), [vision du projet](docs/CONCEPTION.md) et [direction artistique](docs/DIRECTION_ARTISTIQUE_POC.md). Le modèle procédural et les seuils de mouvement restent à évaluer sur téléphone.
- [Architecture](docs/architecture/ADR-001.md), [application unifiée](docs/UNIFIED.md), [développement](docs/DEVELOPPEMENT.md) et [recette](docs/RECETTE_POC.md).
- [Ancienne procédure, branches et APK par variante](https://github.com/goldaj/arpet/blob/b7f1d81ac852cbbd0ebbb81a02d385a15b6a4414/README.md#historique-du-projet-avant-unification). Les anciennes instructions restent disponibles pour reproduire les étapes historiques.
