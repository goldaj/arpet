# Application unifiée AR Pet — 12 décembre 2026

Décision du propriétaire : une seule branche de développement, `develop`, et un mini tableau de bord pour sélectionner l'expérience avant de l'ouvrir. Le code et l'historique des trois variantes précédentes sont intégrés dans develop sans réécriture de l'historique. `main` reste la référence stable ; les anciens refs/PR restent consultables, ne sont plus des branches actives de développement.

## Architecture

- Package Android unique `fr.arpet.app`, versionCode 14, versionName 0.9.3-dev. `DashboardActivity` est le seul launcher exporté. Les activités ARCore (`MainActivity`), Simulation et Lite sont internes ; le menu ne possède aucune session caméra, localisation ou capteur. Le SDK ARCore est embarqué comme dépendance optionnelle de fonctionnement, sans déclarer la fonctionnalité matérielle AR obligatoire.
- Vérification dynamique de disponibilité ARCore, bouton désactivé tant que non compatible/inconnu, possibilité de revérifier ; la session et la demande d'installation/mise à jour des Services Google Play pour la RA ne sont lancées qu'en entrant dans le mode compatible. Référence officielle : https://developers.google.com/ar/develop/java/enable-arcore.
- Simulation : scène synthétique et commandes existantes, GPS uniquement sur demande explicite. Lite : caméra réelle sans service ARCore, orientation, pas, [mouvement en virage](ORBITE_LITE.md), [suivi de la hauteur](HAUTEUR_LITE.md) et [mémoire visuelle facultative de la scène](MEMOIRE_LITE.md). Chaque mode possède son activité et son cycle de vie, partage core, rendu et modèle. Bouton Menu / Retour termine le mode et réaffiche le tableau de bord ; pas de sauvegarde d'état entre les modes.
- Java des modes reste dans app/src/ar/java, app/src/simulation/java, app/src/lite/java (organisation de code uniquement), agrégé dans main ; les manifests/resources de flavors sont supprimés. Une seule compilation `:app:assembleDebug`, un seul artefact CI `arpet-unified` contenant `arpet-unified.apk`.
- Les permissions caméra, localisation et activité physique figurent dans le manifeste global mais ne sont demandées/activées que par les modes concernés. Aucune permission Internet ou microphone. Le [diagnostic local](DIAGNOSTIC.md) crée un journal par lancement. Seule la vidéo volontaire utilise le service Android de premier plan de type mediaProjection. Android 8 et 9 demandent en plus l’écriture dans le dossier public des films pour cette capture. Aucune poursuite du suivi du compagnon en arrière-plan.
- Le POC ARCore garde son périmètre et son code de suivi natif ; ne pas considérer son fonctionnement validé par les tests Lite/Simulation. L'APK unique contient les bibliothèques ARCore, sa taille peut donc augmenter. L'ancien package Lite (.lite) et Simulation (.simulation) peuvent coexister ; si un ancien AR de même package a une clé debug différente, Android peut exiger sa désinstallation.

## Identité visuelle du 12 décembre 2026

À la demande du propriétaire, le tableau de bord et le lanceur utilisent la boule de poils anthracite sur un fond menthe. Le [logo adaptatif](../app/src/main/res/mipmap-anydpi/ic_launcher.xml) reprend le dessin original sous forme vectorielle et propose une couche monochrome pour les thèmes compatibles. Le [guide Android](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive) a servi au choix du cadrage. La forme du masque appartient au lanceur. Cette icône ne change pas le modèle 3D.

## Livraison et recette

CI : tests JVM, lintDebug, assembleDebug, signature APK, vérification launcher unique, activités internes présentes, ARCore non obligatoire et métadonnée optional. Le menu doit s'ouvrir sur Redmi sans demander de caméra/GPS ; ouvrir Simulation, revenir, ouvrir Lite, revenir, réouvrir Lite, vérifier la libération caméra et le repli capteurs. Sur Pixel compatible, sélectionner ARCore et vérifier demande de service/permissions, suivi et retour au menu. Recette physique non effectuée par le développeur.

La [reprise de Lite](AR_LITE.md) conserve les règles de V5.1 sur le repli sans vision. Les correctifs communs concernent également Simulation et ARCore. Voir les [preuves de cette version](DIAGNOSTIC.md). Les essais physiques des trois modes restent distincts.
