# Journal des échanges du projet AR Pet

## Index et couverture

Le dépôt est public. Les entrées sont des reformulations par rôle, expurgées des données privées. Les dates seules viennent des documents du projet. Les heures UTC proviennent des messages disponibles. Le journal conserve les décisions successives. Les règles en vigueur figurent dans [AGENTS.md](../AGENTS.md), le [cadrage](POC.md), la [version unifiée](UNIFIED.md) et le [backlog](BACKLOG.md).

| Période | Sources accessibles et limites |
| --- | --- |
| 8–9 décembre 2026 | [Conception, §5](CONCEPTION.md), [POC, §7](POC.md), [brief](DIRECTION_ARTISTIQUE_POC.md), [backlog, §9](BACKLOG.md). Synthèses de décisions et de travaux, sans les échanges complets ni la planche originale. |
| 9–10 décembre 2026 | [Retours Lite V1 à V5.1](AR_LITE.md), [développement](DEVELOPPEMENT.md), [unification](UNIFIED.md), historique Git jusqu'à `6442529`. Les documents rapportent les essais du propriétaire et les réponses techniques, sans constituer des transcriptions. |
| 12 décembre 2026 | [Audit du POC](#audit-du-poc) demandé dans la conversation accessible. Aucun autre fil local antérieur identifié dans les archives consultées pour ce projet. Couverture partielle. |

Pas de verbatim privé, d'identifiants personnels, de coordonnées, de captures caméra, de secrets, de consignes internes ni de sorties d'outils. Les échanges manquants ne sont pas reconstitués. Une correction documentée ne vaut pas validation sur téléphone.

## Historique des décisions rapportées

- **8–9 décembre · Propriétaire.** Séparer le projet de l'incubateur. Pour le POC, retenir Android, un compagnon noir à fourrure, six animations et quatre états. Restreindre le fonctionnement au premier plan. La taille envisagée passe de 12 à 24 puis 48 cm. Le rayon de 3 m passe ensuite à 2 m. Le dépassement temporaire ne doit pas faire disparaître le compagnon.
- **9–10 décembre · Propriétaire.** Demander des essais sans ARCore, affiner le pelage, calmer les rebonds et éviter le propriétaire. Ajouter dans Lite l'estimation des obstacles et le test Fixe/Libre. Les essais signalent successivement de la dérive au repos, des glissements lors des translations et variations de hauteur, puis des disparitions et un écran noir. Conserver la caméra quand les repères manquent. Remplacer les livrables séparés par un seul APK sur `develop`.
- **9–10 décembre · Travaux documentés dans Git.** Simulation, suivi Lite par étapes, placement tactile en Fixe, puis V5.1 avec repli capteurs et menu commun. Attribution détaillée des anciens messages assistant indisponible. Les preuves synthétiques et la recette physique restent distinctes.

## Audit du POC

- **2026-12-12 09:44:27 UTC · Utilisateur.** Auditer le dépôt à périmètre inchangé. Examiner la tenue des repères en s'approchant, en reculant et en tournant autour du compagnon fixe, les sauts perçus près du décor, le modèle, les animations, le réalisme et les autres défauts. Déposer dans Git des tickets classés avec pistes d'amélioration et en rendre compte par tableau.
- **2026-12-12 09:44:31 UTC · Assistant.** Identifier la version courante, examiner la chaîne de placement et le rendu, vérifier les tests et classer les constats avant publication.
- **2026-12-12 09:46:26 UTC · Assistant.** Retenir le code sur `develop`. Distinguer une marche du compagnon d'une erreur de positionnement de la caméra en Fixe.
- **2026-12-12 09:47:33 UTC · Utilisateur.** Tenir compte des limites possibles du téléphone actuel et rechercher des améliorations malgré cette contrainte.
- **2026-12-12 09:47:38 UTC · Assistant.** Intégrer le retard d'image, le manque de texture et le repli sur capteurs aux essais. Relever aussi la rotation du corps vers l'observateur.
- **2026-12-12 09:49:26 UTC · Assistant.** Signaler la confusion entre direction du téléphone et sens de marche, et la sensibilité du suivi à l'écart entre deux vues simulées.
- **2026-12-12 09:51:13 UTC · Assistant.** Signaler les écarts d'appui du pelage et les limites des yeux de profil et en repos profond. Préparer une planche comparative.
- **2026-12-12 09:54:01 UTC · Assistant.** Comparer la même trajectoire à deux intervalles d'analyse. Classer le traitement des vues espacées parmi les urgences.
- **2026-12-12 09:56:50 UTC · Assistant.** Distinguer dépassement de l'ancre par la caméra estimée, retrait masqué et rebond tronqué. L'incident matériel reste à attribuer.
- **2026-12-12 10:00:12 UTC · Assistant.** Confirmer les contrats JVM existants et ajouter des cas reproductibles dans les annexes de l'audit sans changer le logiciel livré.
- **2026-12-12 10:02:09 UTC · Assistant.** Relier les [28 tickets de reprise](BACKLOG.md#backlog-prioritaire-de-reprise-du-poc) aux travaux antérieurs et vérifier les références de [l'audit](audit/README.md) et les six vues avant publication.

Couverture arrêtée à la préparation du commit. Les résultats ultérieurs de publication et de CI sont vérifiables dans l'historique Git et GitHub Actions.
