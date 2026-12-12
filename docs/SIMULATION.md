# Livrable de test sans ARCore

**Version courante · 12 décembre 2026.** Ouvrir Simulation dans le menu de [l’APK unifié](UNIFIED.md) sur `develop`. Les indications de package et d’installation séparée ci-dessous sont historiques. Voir aussi la [comparaison du pelage et des poses](audit/README.md#modele-et-animations).

9 décembre 2026. Décision : une variante de diagnostic Android pour les tests avant réception du Pixel 8a. Ce n'est pas une nouvelle fonctionnalité du produit AR.

## Installation

Dans l'onglet Actions, ouvrir une exécution réussie et télécharger l'artefact `arpet-simulation`. Extraire `arpet-simulation.apk` et l'installer sur le téléphone. Autoriser ponctuellement l'installation d'applications provenant de la source utilisée si Android le demande. Le package `fr.arpet.app.simulation` est distinct de `fr.arpet.app` et ne requiert ni ARCore ni caméra. Android 8 ou supérieur et OpenGL ES 2 sont nécessaires. La compatibilité et le lancement sur le Redmi restent à vérifier réellement. Si la signature debug change entre deux builds, désinstaller uniquement l'ancien livrable de test avant réinstallation.

## Commandes

- **Autonome** : les quatre états et distances sont ceux du module core.
- **Marcher / Arrêter** : déplacement du propriétaire synthétique à 1,2 m/s ; **+3,5 m** : déplacement instantané synthétique pour provoquer le rattrapage.
- **Vue large / Gros plan** : observer le périmètre autour du propriétaire (cercles 0,90 / 1,25 / 1,65 / 1,75 / 2 m) ou inspecter le compagnon de près. Glisser horizontalement pour tourner la vue ; curseur de distance.
- **Perdre sol / Rétablir sol** : masquer et suspendre le compagnon lorsque le sol n'est pas exploitable.
- **Sélecteur d'animations** : six aperçus paramétriques sur place, avec le même PetPose et PetRenderer que la version AR. L'aperçu ne modifie pas l'état autonome ; revenir à Autonome pour tester les transitions réelles.
- **GPS réel** : autorisation facultative, précision et fraîcheur affichées, sans coordonnées, réseau applicatif, ni sauvegarde.
- **Réinitialiser** : remettre le monde synthétique à zéro.
- Indicateurs : état, distance, cadence approximative des callbacks GL. Cette cadence n'est pas une mesure de temps GPU ni une performance ARCore.

## Pelage V2

Un sélecteur **Pelage** permet de comparer les trois niveaux sans changer le personnage ni son état autonome. Détaillé est le niveau par défaut dans les deux APK. Faire un gros plan (zoom, rotation), comparer la silhouette, la densité, les extrémités et la zone autour des yeux. Observer la cadence affichée quelques secondes après chaque changement, en vue identique ; comparer également les rebonds et les poses de repos. Les valeurs sont des mesures approximatives de cadence, pas une mesure GPU.

| Niveau | Poils courts | Poils longs | Triangles du corps, hors yeux/ombre |
| --- | ---: | ---: | ---: |
| Léger | 1 100 | 420 | 9 888 |
| Détaillé | 2 800 | 1 100 | 24 808 |
| Très détaillé | 5 600 | 2 200 | 49 040 |

Les poils sont des rubans croisés effilés et incurvés, répartis en deux couches, avec variation de longueur, inclinaison, teinte et densité apparente. La géométrie est déterministe et mise en cache par niveau, pas recalculée par image. Pas de physique de fourrure ; budgets expérimentaux non validés sur téléphone.

## Checklist Redmi

1. Installer et lancer sans demande ARCore, vérifier l'apparition et les yeux/poils.
2. Observer les six aperçus, tourner et changer la distance de la caméra.
3. En mode Autonome, marcher, s'arrêter, provoquer le rattrapage et observer les distances en vue large.
4. Perdre/rétablir le sol et vérifier suspension/reprise. Mettre l'application en arrière-plan puis revenir ; aucun temps de simulation ne doit progresser pendant la pause.
5. Activer ou refuser le GPS ; l'expérience doit continuer. Relever uniquement précision et statut.
6. Relever anomalies visuelles, fluidité et chauffe. Ne pas considérer les chiffres comme validation sur Pixel.

Les boutons et le sol virtuel sont uniquement dans la variante de test. L'avatar actuel est le candidat procédural, pas la réalisation finale du brief. Aucun résultat de test sur téléphone n'est présumé.

## Révision unifiée du 10 décembre 2026

La référence de développement est désormais `develop` et le livrable unique `arpet-unified.apk`, avec menu ARCore / Simulation / Lite. Les procédures par APK/branche précédentes sont historiques. ARCore optionnel au niveau de l'installation ; sélection et permissions propres à chaque mode. La correction Lite V5.1 rend Vision facultative et conserve caméra/ancre lors d'une perte de repères. Voir [UNIFIED.md](UNIFIED.md) et [AR_LITE.md](AR_LITE.md). Recettes matérielles ouvertes.
