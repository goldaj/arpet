# Lite 0.9.7 · Ce que montre la prise en Libre

**12 décembre 2026 · [code 6e67ccd](https://github.com/goldaj/arpet/commit/6e67ccd45a385ee33cb1034667c3ecb14cf516f0) · [base 0.9.6](https://github.com/goldaj/arpet/commit/a032f466e3687e175aa5c024dca71fcdc3ad54bc) · [backlog](BACKLOG.md)**

Deux défauts reproduits concernent les outils de diagnostic. La carte et certains traits manquaient dans Tout. La proposition d’envoi de la 0.9.6 incluait uniquement le MP4. L’essai signale aussi des difficultés de suivi et des sorties de champ prolongées. Le tournage est en Libre. Il ne permet pas d’attribuer tous les mouvements à la caméra, ni de valider la stabilité en Fixe.

## Séparer la vidéo du reste de la session

Les quatre journaux indiquent 0.9.6-dev, code 17. Le fichier associé au MP4 contient 308 507 événements sur 567,917 s. Les trois autres couvrent 6,433 s, 5,907 s et 1,691 s sans enregistrement. Aucune rupture de séquence ni perte déclarée. Le MP4 dure 207,511 s. Les événements de début et d’arrêt vont de 358,124 à 565,603 s. Les temps ci-dessous partent du début de la vidéo sauf indication contraire. Les vues échantillonnées de la prise permettent de vérifier l’interface et le mode. Aucune donnée brute ni image privée dans le dépôt.

| Mesure en 0.9.6 | Lecture |
| --- | --- |
| 9 729 rendus Lite en Libre avec tracés, dont 9 354 avec position du compagnon | Centre hors écran sur 4 845 rendus, dont 1 355 derrière. Sphère nominale entièrement hors champ sur 4 352 rendus, notamment entre 11,89 et 67,25 s. Ces comptes dépendent de la cadence. |
| 14 échantillons de carte pendant la vidéo | Le cadran apparaissait dans Carte, parcourue brièvement vers 160 s. Tout était sélectionné pendant la majeure partie de l’essai. |
| 726 analyses retenues sur 1 296 (56,0 %) | Délai médian 205 ms, 95e centile 356 ms. 67 analyses tardives. Deux reprises réussies sur 34 tentatives par paire. Avant la vidéo, 1 801 sur 2 556 (70,5 %), médiane 133 ms et 95e centile 205 ms. Les mouvements et le décor diffèrent. On ne peut pas isoler le coût de la capture. |
| 1 090 segments 3D comptés au fil des observations | 121 verticaux, 817 horizontaux et 152 obliques. 303 poses comportent au moins une arête, 145 au moins quatre. Une seule aide sur 17 propositions est corroborée par la caméra. Plusieurs segments peuvent représenter le même bord. |
| Un obstacle mémorisé entre 34,18 et 46,83 s | Aucun refus de trajet par la carte sur la vidéo. Les 148 rendus signalés bloqués suivent une cible de promenade devenue inadmissible vers 20,51 s. Onze placements initiaux dont cinq ajustés. |

La relecture de 100 à 170 s livre 69 paires utilisables, sans géométrie invalide, avec un écart de reprojection au 95e centile de 11,58 pixels sur la grille 128 × 192. Sur 1 501 répétitions d’image, aucune translation supérieure à 1 cm. Cela ne vérifie pas l’appui physique. Des changements manuels de hauteur vers 103, 105, 189 et 190 s réinitialisent la carte. Un retour visuel vers 143,14 s après une demi-seconde de perte mérite d’être revu, avec une cible de hauteur qui passe de 2,38 à 1,63 m.

## Changements et limites de la 0.9.7

### P0 · Hauteur lors du relèvement

Vers 186,6–188,5 s, le rendu reste près de 40 cm tandis qu’une intégration inertielle sous hypothèses de repos suggère une montée de 30 cm. Un pic d’accélération dépasse le filtre. Vers 203,5–206 s, le rendu monte de 13 cm et l’intégration suggère 91 cm, avec deux pas. Cette seconde estimation dépend fortement de la vitesse de départ. Le capteur seul ne suffit pas pour décider du déplacement réel.

Une montée déjà confirmée sur deux intervalles visuels cohérents peut désormais survivre à une analyse isolée en retard de 350 à 450 ms. La solution périmée est écartée. La prédiction garde son origine temporelle et expire en une seconde au maximum. Un pas, une inversion, un trou de mesures ou un changement de flux l’interrompt. Le journal expose `lateRiseNs`. Dans le scénario synthétique de montée de 48 cm, l’écart vaut 6 mm à 700 ms et 3,8 cm au repos. Les deux épisodes filmés restent ouverts, le second n’offrant qu’un intervalle visuel fiable. Une référence de hauteur mesurée et un repère au sol sont nécessaires pour conclure.

### P0 · Déplacement en Libre

Avant le tournage, 1 844 des 1 845 refus de la carte partaient d’une zone déjà occupée. La nouvelle logique vérifie chaque obstacle tout le long de la sortie. Uniquement dans la marge de 31,2 à 43,2 cm, le compagnon peut s’écarter progressivement, à 45 cm/s au plus. À 36,1 cm, les 829 positions échantillonnées entre 292,701 et 306,535 s de session offrent une direction de sortie. Les 1 015 autres, à environ 26,7 ou 28 cm, imposent l’attente. La disparition d’un obstacle efface son blocage. La reconnaissance seule ne déplace jamais le compagnon.

Un rattrapage déjà nécessaire peut passer par un côté dégagé si le compagnon est derrière et que trois pas montrent deux déplacements cohérents. Une rotation seule ne le déclenche pas. Une première variante trop permissive a été écartée après relecture. Sur 48 marches synthétiques en ligne droite de 12 s avec départ derrière, la sphère entière entre dans le cadre sur 15 600 rendus sur 28 080, contre zéro pour le retour radial. Aucun franchissement de la zone personnelle ni dépassement de 2 m sur ces parcours. La marche intérieure entrecoupée n’active pas cette préférence lors des huit relectures partielles. Aucun gain de visibilité démontré sur ce trajet. Suivre `mapExits`, `mapExitSteps`, `mapExitWaits`, `flankStarts` et `flankProposals`. Le Fixe conserve le point et le cap.

### P1 · Diagnostic et vérification Android

- **Tout** en tête conserve chaque contour 2D sous son arête 3D en pointillés, les coins, les calculs, les indicateurs et le cadran avec ses hypothèses. Les codes de filtre restent compatibles avec les anciens journaux. Défilement des mesures et carte vérifiés avec les réglages ouverts sur Android 13 émulé à 540 × 960.
- **[Vidéo et journal](DIAGNOSTIC.md)**. Le journal exporté contient toute la session jusqu’au résultat de la prise. Les mesures ultérieures restent locales. Un essai de développement a vérifié l’identité des deux fichiers par dossier et ZIP. Sur l’APK final, une application Android de contrôle distincte a reçu les deux flux préparés pour Drive, lu le MP4 de 2 724 864 octets et les 8 081 événements du journal de 1 282 996 octets. Copie automatique vers un dossier local vérifiée octet par octet. Deux prises consécutives donnent 13 puis 23 événements, avec sélection de la deuxième prise dans le second export. Reste à confirmer la synchronisation effective des deux fichiers par Drive sur Redmi.
- **Contrôles locaux**. Les 25 contrats du moteur et la suite `bash tools/check-core.sh --audit` passent, ainsi que les huit tests Python du lecteur et les tâches Gradle de vérification, lint et assemblage. Lint signale 0 erreur et 31 avertissements, notamment textes, orientation et accessibilité. APK unifié 0.9.7-dev (18), même certificat que 0.9.6. Empreinte SHA-256 du paquet local et installé en émulation `3c9b7188f19d5ddbdf947127cc33c21c3ce52ab7d3d041e99f71787205ccfe58`.

## Prochaine comparaison

En Fixe, conserver le même réglage, descendre puis remonter devant une marque visible, répéter en marchant et en pivotant. En Libre, marcher droit puis tourner, repasser devant un montant et déplacer une chaise. Contrôler la lisibilité de Tout, la durée hors champ et les sorties de marge. Comparer un passage filmé et un autre sans capture sur le même trajet. Vérifier la paire de fichiers sur le téléphone. Voir aussi l’[étude de recalage distant](RECALAGE_DISTANT.md). Les simulations de délai utilisent la même prise et laissent le serveur intact.
