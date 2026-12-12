# Lite 0.9.1 · Retrouver un appui déjà observé

**12 décembre 2026** · [Code 2e44d8a](https://github.com/goldaj/arpet/commit/2e44d8aee498aa571af7b168b22767d01b5472e3) · [Backlog AP-LITE-011](BACKLOG.md#retour-de-terrain-et-diagnostic-du-12-décembre-2026) · [Filmer et lire un essai](DIAGNOSTIC.md)

## Ce que montre la session 0.9.0

Sur le téléphone du propriétaire, le rendu a progressé mais l’appui glisse encore. Le journal et la vidéo privés correspondent au [candidat 93c415c](https://github.com/goldaj/arpet/commit/93c415cf98f9ca6aec14ce249f333faa363c122a). Seuls des résultats agrégés sont repris ici. Le journal ne contient aucune image permettant de relancer la recherche des détails visuels dans la pièce. Le MP4 inclut l’interface et le compagnon, avec une autre résolution que le flux d’analyse.

| Observation | Interprétation et limite |
| --- | --- |
| 543,9 s, 81 559 événements, aucune perte signalée ni trou de séquence. Première tentative d’enregistrement interrompue, seconde exploitable pendant 73,7 s. | L’outil de lecture choisit désormais cette seconde prise par défaut. L’heure de départ de l’encodeur et la première image visible peuvent différer. |
| 1 204 analyses, une origine puis 872 solutions, 184 vues faibles, 144 poses rejetées et 3 analyses tardives. Les 872 solutions étaient relatives, aucune réutilisation de la référence protégée. | Après l’acquisition de l’origine, la reprise du flux laisse un intervalle de 10,27 s. La plupart des cadrages suivants sont trop éloignés de cette vue initiale. La chaîne de petites corrections peut alors accumuler les erreurs. |
| Dans la vidéo, 439 solutions sur 618 analyses. Vers 20 à 25 s, déplacement de l’appui vers le bas de l’écran, changement de taille et perte de suivi d’environ 2 s. La hauteur calculée monte de 1,65 à près de 2,40 m. Vers 52 à 56 s, elle descend d’environ 1,78 à 0,80 m. | En Fixe, la position et le cap virtuels restent stables entre les placements volontaires. Les mouvements réels du téléphone et les erreurs de l’estimateur se superposent. Impossible de les séparer en centimètres avec cet enregistrement seul. |
| 87 notifications de pas, 25 écartées sur la cadence, 62 trop tardives. Retard médian de ces 62 notifications de 707 ms pour un seuil de 240 ms. | Le repli par les pas n’a pas fonctionné sur ce parcours. En relecture des mesures, 28 impulsions récentes sont compatibles avec une confirmation différée, dont 24 sous suivi visuel récent et 4 pendant une perte. Ce décompte ne donne ni la distance parcourue ni le vrai nombre de pas. |

## Ce qui change

- **Mesurer depuis une même vue.** Une séquence de bonnes observations crée une référence locale. Une correspondance forte supplémentaire permet de la garder en mémoire. Jusqu’à quatre vues locales coexistent avec les références protégées. La première vue locale est préservée. Une perte interrompt la paire et les confirmations en cours. Les vues restent en mémoire vive pendant la scène. Un nouvel étalonnage de hauteur ou une nouvelle scène les efface.
- **Vérifier le retour.** Tester au plus une vue compatible à la fois, normalement toutes les 500 ms, avec priorité à la confirmation suivante. Vérifier au moins 14 points, 84 % de cohérence parmi les correspondances, 58 % des points encore projetables et une répartition sur les deux axes. Contrôler aussi le motif entre ces points. Deux acquisitions successives doivent retrouver la même vue et s’accorder sur le mouvement. Une zone peu texturée, très floue, répétitive ou vue sous un angle trop différent peut rester sans solution.
- **Corriger la caméra.** La correction confirmée est amortie sans ajouter de vitesse de marche. Refus au-delà de 70 cm horizontalement ou de 35 cm en hauteur. Le compagnon garde son ancre en Fixe. Un retour sur une vue déjà décalée peut conserver une erreur antérieure. Les obstacles temporaires sont vidés au recalage. Sur une suite continue et fiable, la parallaxe peut exploiter jusqu’à 550 ms de déplacement, sans nouvelle recherche de points.
- **Distinguer zoom apparent et hauteur.** Les mesures relatives d’échelle bruitées sont atténuées autour du centre des points observés. La composante verticale de l’accélération, après retrait de la gravité, vérifie le changement de vitesse sur deux intervalles consécutifs. Elle peut freiner une variation incohérente sans créer de mouvement. Si les données manquent, la vision reste utilisable. Le réglage initial de hauteur reste important.
- **Utiliser les pas au bon moment.** Un signal retardé de moins de 1,5 s peut confirmer une impulsion récente de l’accéléromètre pendant une marche cohérente. Un seul signal attend à la fois. Les lots tardifs ne sont jamais rejoués comme des déplacements passés. La vision récente reste prioritaire. À l’aveugle, reculer et se déplacer latéralement restent difficiles à distinguer d’une marche en avant.
- **Réduire le décalage temporel.** Avec une horloge commune, utiliser le milieu de l’exposition de la ligne centrale. Si la métadonnée exacte arrive trop tard, une mesure antérieure de 140 ms au plus peut servir. Conserver les rejets d’images anciennes. Selon les capacités annoncées, demander une mise au point stable proche de 1,5 m et une cadence limitant les poses longues. Revenir aux réglages de prévisualisation habituels sur échec. Contrôler la netteté et le bruit en basse lumière.
- **Rester local.** La précision du GPS de téléphone se compte habituellement en mètres et se dégrade en intérieur. Lite n’active ni localisation, ni réseau, ni ARCore. L’estimation repose sur le plan de sol supposé, sans carte 3D générale des meubles. Les seuils restent des choix expérimentaux.

Références techniques consultées le 12 décembre 2026 · [Camera2, début d’exposition](https://developer.android.com/reference/android/hardware/camera2/CaptureResult#SENSOR_TIMESTAMP) · [Décalage entre lignes](https://developer.android.com/reference/android/hardware/camera2/CaptureResult#SENSOR_ROLLING_SHUTTER_SKEW) · [Étalonnage de la mise au point](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics#LENS_INFO_FOCUS_DISTANCE_CALIBRATION) · [Précision GPS](https://archive.gps.gov/systems/gps/performance/accuracy/)

## Vérifications du candidat 2e44d8a

Depuis la racine du dépôt, sur la machine de développement avec Java 17 et Gradle 8.11.1, puis avec Python 3 sans bibliothèque externe pour un journal local.

~~~sh
bash tools/check-core.sh --audit
gradle :app:assembleDebug :core:check :app:lintDebug
python tools/read-session.py JOURNAL.jsonl.gz
python tools/check-exposure.py JOURNAL.jsonl.gz
~~~

| Vérification | Résultat et portée |
| --- | --- |
| [Comparaison hors ligne](../tools/check-exposure.py) sur la session privée 0.9.0 | 1 017 paires comparables, y compris les ajustements géométriques rejetés ensuite par la fusion. Sur les mêmes points, orientation au début puis au milieu de l’exposition centrale. Après projection sur le sol et ajustement de deux translations et d’une échelle, le résidu médian passe de 9,87 à 8,61 mm et le 90e centile de 17,90 à 15,73 mm. Cette comparaison utilise les métadonnées exactes a posteriori et les points retenus par la 0.9.0. Elle mesure la cohérence interne. |
| [Retour après une perte](../tools/tests/fr/arpet/app/lite/SessionMemoryTest.java) | Aller-retour synthétique avec quatre images sans repères et environ 21 cm de déplacement caché. À l’arrivée, l’erreur passe de 16,3 cm à moins de 1 mm sur ce trajet après confirmation. Aucune correction sur le leurre partiellement semblable, le damier ou une observation isolée. Test de parallaxe sur deux vitesses. |
| [Vue partielle](../tools/tests/fr/arpet/app/lite/PartialRevisitTest.java) | Plan texturé synthétique, inclinaison de 55° puis 60°, bande de 26 pixels sur 128 masquée, léger flou gaussien. Retour reconnu. Avec 92 pixels masqués et six passes de flou, aucune correction. Ces deux cas ne définissent pas une limite universelle. |
| [Inertie](../tools/tests/fr/arpet/app/lite/VerticalMotionTest.java), [pas](../tools/tests/fr/arpet/app/lite/HardwareLatencyTest.java) et [exposition](../tools/tests/fr/arpet/app/lite/ExposureAndScaleTest.java) | Tests JVM réussis avec accélération manquante, montée cohérente, arrêt, pivot, rafales tardives, exposition chevauchante et correction amortie. La sonde de parallaxe garde notamment 44 poses sur 45 sur l’arc satiné. |
| APK unifié de test 0.9.1-dev (12) | Compilation et tests réussis, lint Android à 0 erreur et 31 avertissements. Signature locale identique à la 0.9.0. SHA-256 de la copie installée en émulation et du fichier local `83addb05df4a1879a0943add31b7d9a3e56d06c1d0b52c0987ada5af8ee3ea7f`. La CI peut signer son propre APK avec une autre clé. |
| Émulateur Android 13, caméra de test animée, rendu logiciel | Mise à jour, Mode Fixe, toucher, Tracés, Mesures, autorisation et capture H.264 sans audio. Journal clos de 29 162 événements, aucun trou ni perte signalée, 66 réutilisations locales et 7 comparaisons de mémoire. Aucun retour confirmé sur cette mire. Les erreurs de capture ont déclenché le repli caméra. Après le dialogue système, le cap estimé a varié d’environ 20° sur cet émulateur immobile. Le MP4 est lisible mais ne comporte que 2,04 s pour 5,62 s de commande sous cette charge. Sur la prise réelle 0.9.0 de 73,7 s, les durées concordaient. |

## Recette à poursuivre sur téléphone

1. Activer la vidéo avant de placer le compagnon. Afficher **Mesures** et **Tracés**, sélectionner **Fixe** et régler la hauteur entre le sol et l’objectif. Viser un détail unique et immobile. Toucher une seule fois.
2. Marquer une courte pause, avancer, reculer et décrire un arc. Masquer brièvement une partie de la zone. Revenir au cadrage initial, attendre deux secondes, puis répéter en modifiant légèrement l’inclinaison. Comparer l’appui jaune au détail physique tout au long du parcours.
3. Noter les changements de taille, les pertes et les éventuels faux retours. Le compteur concerne les vues locales supplémentaires. Une référence protégée peut retrouver la pose sans incrémenter ce compteur. Refaire une prise avec déclenchement après placement pour isoler l’effet du dialogue système.
4. Comparer le compteur filmé à la chronologie du journal et vérifier la durée réelle du MP4. Contrôler aussi les périodes sans vidéo, le temps de recherche, l’échauffement et la latence. Conserver les fichiers hors du dépôt.

Le diagnostic ajoute `lite.revisitProbe` (vue comparée, points, prédictions, rejets, qualité et confirmation), `lite.analysis` (clé locale, mémoire, variation de hauteur, correction et vitesse verticale), `lite.accel` (composante verticale), `lite.step` (horodatages, déclencheur et refus), `lite.image` (décalage appliqué), `lite.cameraPolicy`, `lite.cameraFallback` et `video.visibility`. Le calage physique du nouveau candidat, les grands changements de direction et l’effet du redémarrage du capteur après le dialogue restent à vérifier.
