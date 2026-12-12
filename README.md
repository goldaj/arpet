# AR Pet

**Point d’entrée actuel · 12 décembre 2026** — [Backlog prioritaire de reprise, 28 tickets](docs/BACKLOG.md#backlog-prioritaire-de-reprise-du-poc) · [Audit et résultats reproductibles](docs/audit/README.md) · [Journal](docs/CONVERSATIONS.md).

La branche de travail est `develop`. [L’application unifiée](docs/UNIFIED.md) livre **un APK** `arpet-unified.apk` avec Lite, Simulation et ARCore optionnel. Construire avec `gradle :core:check :app:lintDebug :app:assembleDebug` et exécuter `bash tools/check-core.sh`. Le fichier local `app/build/outputs/apk/debug/app-debug.apk` est renommé par la CI. Les branches, commandes par variante et APK séparés décrits plus bas documentent les étapes antérieures.

Compagnons numériques en 3D, visibles et animés en réalité augmentée dans le monde réel.

## Vision

Une application mobile affiche, via la caméra, un animal de compagnie virtuel associé à la position géographique de son propriétaire. L'animal se déplace naturellement autour de lui, le suit, se promène, s'assoit ou se gratte. Un mode partagé permet d'envisager la présence visible des compagnons d'autres utilisateurs à proximité, y compris lorsque leur application fonctionne en arrière-plan dans la mesure permise par le système. Un mode adapté aux équipements AR dédiés (notamment les lunettes) fait également partie de la vision.

L'ambition est de faire cohabiter des animaux virtuels dans un même monde réel, plutôt que de limiter l'expérience à un animal affiché dans une application isolée.

## Orientations actuelles (9 décembre 2026)

- Un compagnon virtuel et une expérience sociale : personnalité évolutive, apprentissage de comportements, affection, interactions vocales, ordres, jeux et caresses.
- Vie naturelle autour du propriétaire, sans entretien obligatoire ; déplacement dans un rayon limité et présence en arrière-plan souhaitée.
- Réactions au monde réel ; visibilité par les utilisateurs à proximité quand le partage est activé ; rencontres, jeux, amitiés persistantes et activités communes entre animaux.
- Priorité initiale : **Android uniquement**. Ambition de la première version : **un compagnon 3D autonome et crédible**.

Ces orientations sont une photographie révisable des réponses du propriétaire, pas des exigences figées ni un périmètre de livraison exhaustif. Espèces, direction artistique, nombre d'animaux, fonctionnalités complémentaires et modèle économique restent ouverts.

## Premier POC (9 décembre 2026)

Périmètre révisable : une boule de poils noire 3D de grande qualité, en réaliste doux, sans appendices, d'environ 48 cm de diamètre, autonome par rebonds dans un rayon cible de 2 m, visible en AR locale avec GPS, en intérieur et extérieur. Zone de promenade privilégiée 0,9 à 1,65 m, rattrapage dès 1,75 m et fin vers 1,25 m. Quatre états : attente, promenade, rattrapage, repos ; six intentions d'animation. Détection du sol uniquement, observation sans interaction, sans sauvegarde ni multijoueur. Fonctionnement uniquement lorsque l'application est utilisée au premier plan ; arrière-plan reporté à la vision finale. Cible prévue : Google Pixel 8a, recette sur téléphone différée. Une connexion Internet peut être obligatoire, via Wi-Fi, réseau mobile ou autre connexion appropriée, sans dépendance exclusive au Wi-Fi local. Quatre comportements validés : attente, promenade, rattrapage, repos ; zone privilégiée 0,9 à 1,65 m, rattrapage dès 1,75 m, retour vers 1,25 m. La réussite vise notamment la crédibilité de la présence et un accompagnement de dix minutes.

Voir le [cadrage du POC](docs/POC.md) pour les limites, critères de réussite, questions ouvertes et risques. Le propriétaire autorise à avancer les développements avant réception du téléphone, sans préjuger de la validation réelle.

## Historique du projet avant unification

- Idée formulée le 8 décembre 2026 ; projet autonome lancé le 9 décembre 2026.
- Phase actuelle : première implémentation sur `feat/poc-foundation`, PR vers `develop`. Architecture Android native Java + ARCore + OpenGL ES, logique dans `core` indépendante. Aucun essai Pixel 8a ni modèle final de qualité validé ; le compagnon procédural est un candidat de travail.
- Ce dépôt est la source de vérité du projet, qui ne doit plus figurer parmi les idées actives de Notepad.

## Développement historique par variante

Branche de travail : `feat/poc-foundation` ; intégration : `develop` ; référence stable : `main`.

- JDK 17, Android SDK 35 / build-tools 35.0.0, Gradle 8.11.1, AGP 8.9.2, ARCore 1.48.0. Versions initiales figées dans le projet ; pas de wrapper binaire versionné à ce stade. Android Studio peut importer les fichiers Gradle.
- Tests JVM sans Android SDK : `bash tools/check-core.sh`.
- Build : `gradle --no-daemon :core:check :app:lintArDebug :app:lintSimulationDebug :app:assembleArDebug :app:assembleSimulationDebug`.
- Version AR : `app/build/outputs/apk/ar/debug/app-ar-debug.apk`, package `fr.arpet.app`, ARCore obligatoire.
- Version Test : `app/build/outputs/apk/simulation/debug/app-simulation-debug.apk`, package `fr.arpet.app.simulation`, **aucun ARCore ni permission caméra**. Le rendu et le comportement partagent les mêmes classes que la version AR. Contrôles de simulation, inspection visuelle et GPS facultatif ; aucun suivi spatial réel.
- GitHub Actions vérifie les signatures debug, les manifestes et l'absence de bibliothèque native ARCore dans la simulation, puis publie deux artefacts séparés : `arpet-debug` et `arpet-simulation` (ZIP contenant chacun un APK). Les builds debug ne sont pas des releases ; une clé debug différente peut nécessiter la désinstallation d'une ancienne version.
- [Mode d'emploi du livrable Test](docs/SIMULATION.md).

La localisation GPS n'est utilisée que comme contexte local et diagnostic de disponibilité ; la position relative de l'animal vient d'ARCore. Pas de compte, serveur, stockage des positions, service d'arrière-plan, achat ou clé API applicative. Le sol est estimé via des surfaces horizontales détectées : il faudra éprouver la distinction sol/table, les transitions et la continuité réelle.

## Documentation

- [Conception fonctionnelle, origine et questions ouvertes](docs/CONCEPTION.md)
- [Cadrage du premier POC](docs/POC.md)
- [Direction artistique approuvée : boule de poils noire, minimaliste en réaliste doux](docs/DIRECTION_ARTISTIQUE_POC.md)
- [Backlog priorisée du POC — 33 tickets historisés, 31 actifs](docs/BACKLOG.md)
- [Décision d'architecture initiale](docs/architecture/ADR-001.md)
- [État de développement et limites](docs/DEVELOPPEMENT.md)
- [Plan de recette terrain](docs/RECETTE_POC.md)
- [Consignes pour les agents](AGENTS.md)

Les orientations retenues à date ne constituent pas des fonctionnalités implémentées ni une garantie de faisabilité. Les pistes ouvertes ne sont pas des décisions. Le développement est autorisé dans le périmètre révisé du POC ; les choix encore ouverts restent à arbitrer.

## AR Lite (expérimental)

Troisième variante indépendante `lite` sans ARCore. V1 validée ; V2 essayée avec retours sur le déplacement ; V3 (`feat/ar-lite-v3` empilée sur V2) ajoute correction visuelle locale et ajustements partagés de locomotion. [Plan et recette](docs/AR_LITE.md). Trois APK, dont `arpet-lite-v3` pour le Redmi. Diamètre 48 cm, rayon de promenade 2 m ; dépassement temporaire visible en rattrapage. La recette physique V3 reste ouverte.

**Règle révisée :** rayon de promenade autonome de 2 m ; si le propriétaire s'éloigne, le compagnon accélère pour revenir et ne disparaît pas du seul fait du dépassement. Les règles d'espace personnel, les seuils secondaires et les périodes de rebond sont des réglages de réalisation à éprouver. Voir [AR Lite](docs/AR_LITE.md).

**Lite V4 (10 décembre 2026)** : estimation expérimentale des obstacles à partir de la parallaxe de points suivis, navigation locale avec marge et attente en passage étroit, bouton temporaire Fixe/Libre. Branche `feat/ar-lite-v4`, artefact `arpet-lite-v4`. La navigation est partagée ; le backend ARCore ne produit pas encore ces zones d'obstacles. [Mode d'emploi et limites](docs/AR_LITE.md).

**Lite V4.1** : correctif de fausse translation au repos après retour utilisateur V4 en mode fixe, filtres de pas/vision, poses horodatées et diagnostics d'ancre fixe/translation. Branche `fix/ar-lite-v4-stationary`, artefact `arpet-lite-v4.1`. Recette physique ouverte ; [diagnostic et procédure](docs/AR_LITE.md).

**Lite V4.2** : recalage local sur une image de référence du sol supposé, estimation des déplacements de la main sans pas et des variations de hauteur ; V4.1 conservée en historique. Branche `fix/ar-lite-v4-local-anchor`, artefact `arpet-lite-v4.2`. [Recette et limites](docs/AR_LITE.md).

**Lite V5** : repère monde conservé, caméra et pose synchronisées, estimation des variations verticales, placement central par défaut puis tactile en Fixe. Libre reprend depuis l'emplacement conservé. Branche `feat/ar-lite-v5-world-anchor`, artefact `arpet-lite-v5`. [Recette et limites](docs/AR_LITE.md).

## Version unifiée — référence courante (10 décembre 2026)

**Décision propriétaire : une branche de développement `develop`, un APK `arpet-unified.apk` et un menu de démarrage.** Les trois modes ARCore, Simulation et Lite sont des activités internes, partageant le moteur et le modèle. ARCore est optionnel pour l'installation : le tableau de bord vérifie la compatibilité sans démarrer la caméra ; Lite et Simulation restent accessibles sans ARCore. Le menu est accessible par Retour ou par le bouton Menu de chaque mode. Le démarrage de la caméra et les permissions sont propres au mode choisi.

La V5 Lite a introduit une régression matérielle (disparition rapide après placement, écran noir après plusieurs touches, perte de repères au moindre mouvement). **Vision est une aide facultative**, jamais une condition d'affichage : la V5.1 unifiée affiche directement la caméra, poursuit avec les capteurs si les repères sont insuffisants, conserve l'ancre virtuelle et applique progressivement les nouvelles corrections. Les touches en Fixe déplacent seulement le compagnon ; elles ne réinitialisent pas la caméra. Un watchdog borné tente de relancer une caméra réellement bloquée. La précision et le fonctionnement réel restent à vérifier sur Redmi. Voir [UNIFIED.md](docs/UNIFIED.md) et [AR_LITE.md](docs/AR_LITE.md).

Les branches et APK historiques ci-dessus sont conservés comme références, sans développement parallèle. Les instructions de compilation et de packaging par variante antérieures sont remplacées par `gradle :app:assembleDebug` et la CI de develop.
