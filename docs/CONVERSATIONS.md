# Journal des échanges du projet AR Pet

## Index et couverture

Le dépôt est public. Les entrées sont des reformulations par rôle, expurgées des données privées. Les dates seules viennent des documents du projet. Les heures UTC proviennent des messages disponibles. Le journal conserve les décisions successives. Les règles en vigueur figurent dans [AGENTS.md](../AGENTS.md), le [cadrage](POC.md), la [version unifiée](UNIFIED.md) et le [backlog](BACKLOG.md).

| Période | Sources accessibles et limites |
| --- | --- |
| 8–9 décembre 2026 | [Conception, §5](CONCEPTION.md), [POC, §7](POC.md), [brief](DIRECTION_ARTISTIQUE_POC.md), [backlog, §9](BACKLOG.md). Synthèses de décisions et de travaux, sans les échanges complets ni la planche originale. |
| 9–10 décembre 2026 | [Retours Lite V1 à V5.1](AR_LITE.md), [développement](DEVELOPPEMENT.md), [unification](UNIFIED.md), historique Git jusqu'à `6442529`. Les documents rapportent les essais du propriétaire et les réponses techniques, sans constituer des transcriptions. |
| 12 décembre 2026 | [Audit du POC](#audit-du-poc), [reprise des corrections](#reprise-des-corrections) et [contours de la scène](#contours-de-la-scène) puis [carte en Libre](#carte-en-libre), [trois essais et livraison](#trois-essais-et-livraison), [tracés et envoi groupé](#tracés-et-envoi-groupé) et [passage en V1](#passage-en-v1), [recalage et suivi rapide](#recalage-et-suivi-rapide) et [vie du compagnon](#vie-du-compagnon), [appui et enregistrement](#appui-et-enregistrement), [vérification de la première candidate](#vérification-de-la-première-candidate), [vérification des retours et des corrections](#vérification-des-retours-et-des-corrections), [zone de contact et perte de vue](#zone-de-contact-et-perte-de-vue), [remise de la deuxième candidate](#remise-de-la-deuxième-candidate), [caméra et remise de la troisième candidate](#caméra-et-remise-de-la-troisième-candidate), [meubles et reprise du suivi](#meubles-et-reprise-du-suivi), [appui a4 et livraison de la rc4](#appui-a4-et-livraison-de-la-rc4), [parallaxe et livraison de la rc5](#parallaxe-et-livraison-de-la-rc5) dans la conversation accessible. Aucun autre fil local antérieur identifié dans les archives consultées pour ce projet. Couverture partielle. |
| 13 décembre 2026, heure de Paris | [Suite de la RC5](#suite-de-la-rc5). Retour qualitatif, priorités proposées et demande de passage de relais dans le fil accessible. |
| 13 décembre 2026, UTC | [Reprise des vingt priorités](#reprise-des-vingt-priorités). Demandes et réponses accessibles, essais privés résumés sans médias ni identifiants. |
| 13–14 décembre 2026 | [Retour de la RC7](#retour-de-la-rc7-et-reprise-des-lieux) et [analyse de la RC8](#retour-de-la-rc8-et-mémoire-évolutive). Échanges accessibles, diagnostic comparatif et dernières hypothèses sur les changements du décor. Horaires partiels. |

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

## Reprise des corrections

- **2026-12-12 10:03:15 UTC · Assistant.** Publication de l'audit sur `develop` et vérification des 28 tickets. Contrôles JVM réussis, compilation Android alors en cours.
- **2026-12-12 10:07:56 UTC · Assistant.** Livrer le bilan et le tableau P0 à P2. La [CI de l'audit](https://github.com/goldaj/arpet/actions/runs/48960968506) a réussi. Le logiciel est encore inchangé à ce stade. Distinguer les résultats de simulation de ceux sur appareil.
- **2026-12-12 10:15:18 UTC · Utilisateur.** Autoriser la mise en œuvre de toutes les corrections possibles de la file de reprise. Poursuivre tant que des travaux peuvent être traités.
- **2026-12-12 10:15:23 UTC · Assistant.** Traiter les 28 sous-tickets sur `develop`, vérifier les appareils disponibles et séparer preuves locales et validation physique.
- **2026-12-12 10:17:44 UTC · Assistant.** Constater l’absence de téléphone connecté et chercher les moyens de tester localement.
- **2026-12-12 10:20:15 UTC · Utilisateur.** Autoriser les outils locaux pour accélérer la correction en préservant l’usage simultané du poste.
- **2026-12-12 10:20:19 UTC · Assistant.** Privilégier les traitements à faible priorité et les essais sans fenêtre ni son.
- **2026-12-12 10:21:47 UTC · Utilisateur.** Demander confirmation de la priorité donnée à Lite tant que le nouveau téléphone est indisponible.
- **2026-12-12 10:21:52 UTC · Assistant.** Confirmer la priorité Lite et le rôle de comparaison de la simulation. Maintenir les corrections communes et la validation ARCore séparée.
- **2026-12-12 10:28:55 UTC · Assistant.** Constater 46 vues reconnues sur un tour synthétique. Poursuivre la vérification de la pose affichée.
- **2026-12-12 10:32:32 UTC · Assistant.** Signaler la perte possible du dernier pas et le décalage entre image et orientation au toucher. Vérifier le gel de la caméra.
- **2026-12-12 10:35:17 UTC · Assistant.** Rapporter la réduction des chutes lors des 74 arrêts et la première inspection à douze vues.
- **2026-12-12 10:39:21 UTC · Assistant.** Rapporter les premiers essais Android émulés et les 3,8 cm d’écart maximal sur deux orbites synthétiques avec pas contradictoires.
- **2026-12-12 10:43:04 UTC · Assistant.** Signaler les 119 premiers contrôles réussis, la correction du regard en plongée et la grille de simulation.
- **2026-12-12 10:45:54 UTC · Assistant.** Distinguer invariance du point et du cap et déplacement de caméra estimé de 10 cm après reprise sur fond animé. Ajouter une confirmation des corrections peu étayées.
- **2026-12-12 10:49:20 UTC · Assistant.** Confirmer le parcours automatisé entre les modes accessibles, le test en grande police et la série de vingt gestes sur émulateur.
- **2026-12-12 10:52:03 UTC · Assistant.** Rapporter 121 contrôles JVM réussis, la vérification de signature et le test de la localisation facultative en simulation. Fermer l’émulateur et préparer le contrôle GitHub.

Couverture de la reprise arrêtée à la préparation de la publication. Les [preuves et réserves](REPRISE.md) intègrent les contrôles complémentaires. Les résultats de publication et de CI ultérieurs sont à vérifier dans Git et GitHub Actions.

## 12 décembre 2026 · Retour Lite et instruments de diagnostic

Suite chronologique de la reprise. Synthèses publiables des échanges disponibles, en UTC. Les enregistrements locaux et leurs identifiants sont exclus.

- **10:53:27 · Assistant.** Annoncer la publication sur develop et la vérification des contrôles distants.
- **10:56:20 · Assistant.** Confirmer la priorité donnée à Lite sur le téléphone existant, livrer le bilan et conserver les limites physiques.
- **10:57:00 · Propriétaire.** Demander le lien pour installer la nouvelle version.
- **10:57:05 · Assistant.** Orienter vers l’artefact de compilation GitHub.
- **10:57:26 · Propriétaire.** Demander le fichier APK directement dans la conversation.
- **10:57:31 et 10:57:51 · Assistant.** Vérifier le binaire et distinguer l’archive du fichier installable.
- **10:58:09 · Assistant.** Fournir le lien privé vers l’APK 0.8.
- **11:02:11 · Propriétaire.** Signaler que le compagnon paraît flotter et rester solidaire de l’écran en approche, en recul et autour du point. Échec de l’immersion.
- **11:02:16 · Assistant.** Reconnaître l’échec du suivi physique et examiner la relation entre image et pose.
- **11:05:16 · Propriétaire.** Demander une commande vidéo et un fichier par lancement pour toutes les mesures en continu.
- **11:05:21 · Assistant.** Prévoir une chronologie commune et signaler un risque de perte lors d’un changement de cadrage.
- **11:07:13 · Assistant.** Reproduire sur sol simulé une approche de 60 cm pratiquement absente de la pose estimée.
- **11:07:47 · Propriétaire.** Interroger la possibilité de fixer la position au moyen de coordonnées GPS ou d’un autre repère.
- **11:08:06 · Assistant.** Distinguer la position locale du compagnon de la mesure de la caméra. Expliquer la précision insuffisante du GPS ordinaire.
- **11:10:50 · Assistant.** Signaler les premiers résultats synthétiques favorables. Le bilan définitif de la sonde figure dans la fiche de diagnostic, notamment 44/45 sur l’arc satiné après renforcement des rejets.
- **11:13:39 · Propriétaire.** Explorer le rôle des objets de la pièce et du Wi-Fi pour une localisation plus précise.
- **11:13:51 · Assistant.** Retenir les détails fixes comme repères utiles, expliquer les limites de portée et de précision du Wi-Fi. Aucune décision d’ajouter une permission réseau.
- **11:16:52 · Propriétaire.** Demander des traits de construction activables, visibles dans les vidéos et conservés dans le journal.
- **11:17:05 · Assistant.** Prévoir la journalisation également lorsque les tracés sont masqués, après un essai du MP4 seul.
- **11:20:52 · Assistant.** Décrire la grille et les correspondances. Corriger la lecture de l’heure de réception de l’image.
- **11:24:04 · Assistant.** Confirmer sur émulateur la relecture vidéo et la conservation des données géométriques avec visibilité commutable. Vérifier l’arrêt à la sortie.
- **11:27:00 · Assistant.** Rapporter la vérification de la signature et de 15 128 événements, le consentement, le fichier suivant et le caractère encore expérimental du résultat.

Couverture arrêtée avant la réponse de livraison et la publication finale. Aucune confirmation d’installation de la 0.9 sur appareil réel à ce stade. Voir [la campagne de diagnostic](DIAGNOSTIC.md).

## 12 décembre 2026 · Retour en zone connue

Synthèses publiables des échanges visibles, heures UTC de l’archive de conversation. Le journal d’application et la vidéo privés servent au diagnostic. Leur contenu brut, leurs identifiants, les liens privés, les sorties des outils et les échanges internes sont exclus.

- **11:29:44 et 11:32:05 · Assistant.** Communiquer le lien direct de l’APK 0.9.0-dev et ses limites.
- **11:47:21 · Propriétaire.** Constater une amélioration nette mais incomplète. Fournir un journal et l’accès à une vidéo pour poursuivre les corrections.
- **11:47:26 à 11:52:06 · Assistant.** Rapprocher les deux sources, repérer une variation de hauteur associée au glissement et analyser le décalage entre le début d’exposition et la pose.
- **11:52:59 · Propriétaire.** Proposer une mémoire des éléments de la scène en cours pour comparer un retour aux mesures antérieures et corriger le calcul.
- **11:53:07 · Assistant.** Relever l’absence de réutilisation de la référence protégée pendant l’essai. Prévoir des vues locales confirmées, une correction progressive de la caméra et un test de fausse ressemblance.
- **11:55:52 · Propriétaire.** Tenir compte des cadrages partiels, du flou et des angles différents. Envisager l’accéléromètre, la hauteur, le GPS et les autres mesures.
- **11:56:01 · Assistant.** Retenir le contrôle inertiel de la hauteur et le recoupement des indices visuels. Conserver Lite sans localisation au vu de la précision recherchée en intérieur.
- **12:00:36 · Assistant.** Rapporter le retard des notifications matérielles et le rapprochement avec des impulsions récentes. Le décompte obtenu ne valide pas les pas réels.
- **12:02:20 · Assistant.** Signaler la réussite du retour simple et l’échec du premier essai cumulant flou, masque et nouvelle inclinaison.
- **12:04:18 · Assistant.** Confirmer le succès du cas synthétique après restriction aux points projetables et vérification de leur répartition. Distinguer le meilleur résidu d’exposition de la précision réelle.
- **12:06:41 · Assistant.** Confirmer la compilation et la continuité de signature. Prévoir la vérification de la capture après correction du démarrage.
- **12:09:00 · Assistant.** Signaler les références réutilisées sur mire, le décalage du cap à la reprise et la durée réduite du fichier vidéo sous émulation.

Couverture arrêtée avant la livraison finale du candidat. Les [résultats du code 2e44d8a](MEMOIRE_LITE.md) séparent l’essai physique de la 0.9.0, les relectures, les simulations et l’émulation Android. La validation de la 0.9.1 sur téléphone reste ouverte.

## 12 décembre 2026 · La taille pendant les flexions et le logo

Heures UTC de l’archive de conversation. Synthèses publiables, sans liens ou fichiers privés, traces brutes, identifiants ni échanges internes.

- **12:10:36 et 12:13:27 · Assistant.** Livrer la 0.9.1, préciser les conditions de mesure, les limites de l’émulation et les vérifications encore attendues sur téléphone.
- **12:20:12 · Propriétaire.** Constater une amélioration et signaler un glissement important en se baissant et en s’approchant, un grossissement insuffisant puis un glissement à la remontée. Donner accès aux nouveaux fichiers et demander des solutions nouvelles.
- **12:20:16 · Assistant.** Prévoir de croiser vidéo, hauteur, distance et taille projetée, puis comparer les solutions sur un même mouvement.
- **12:22:44 · Assistant.** Reproduire la sous-estimation sur un premier trajet contrôlé de 62 cm d’approche. Identifier un frein excessif loin de la hauteur initiale. Les mesures définitives utilisent ensuite les cadences du test décrit dans la fiche de validation.
- **12:25:18 · Assistant.** Signaler la perte de vision pendant une forte accélération et proposer un relais inertiel bref.
- **12:28:48 · Assistant.** Donner les premiers résultats sur sol bruité et sur neuf images d’analyse sans repères.
- **12:31:54 · Assistant.** Distinguer distance horizontale et distance de l’objectif au centre. Ajouter les mesures de projection au journal.
- **12:35:17 · Assistant.** Rapporter 94 paires résolues sur 94 et une dégradation de 1 à 1,8 cm du maximum sur un tour à faible contraste.
- **12:36:38 · Propriétaire.** Demander également un logo pour l’application mobile.
- **12:36:43 · Assistant.** Proposer une boule de poils et un fond contrasté. Signaler le retour à 1 cm sur la sonde d’orbite après ajustement de la marge.
- **12:38:39 · Assistant.** Prévoir l’adaptation vectorielle du dessin menthe, sa présence sur l’accueil et une version monochrome.
- **12:41:52 · Assistant.** Confirmer le rendu sur le tableau de bord, annoncer le contrôle du lanceur et la livraison du PNG d’origine en plus de l’APK.

Voir les [essais de hauteur](HAUTEUR_LITE.md) et le [logo de l’application](UNIFIED.md#identité-visuelle-du-12-décembre-2026). Couverture arrêtée avant les dernières vérifications et la réponse de livraison. Seule la 0.9.1 a été observée sur téléphone dans cette campagne.

### 12 décembre 2026 · Retour sur la 0.9.2 et tour en Fixe

Suite chronologique de la campagne précédente. Heures UTC des messages accessibles. La campagne de hauteur est close pour la livraison du logiciel, la validation physique reste ouverte.

- **12:45:40 · Assistant.** Annoncer la disponibilité de la 0.9.2 et le contrôle de sa distribution.
- **12:48:48 · Assistant.** Livrer l’APK et le logo. Distinguer les résultats simulés des observations attendues sur téléphone.
- **12:53:11 · Propriétaire.** Constater une amélioration, des difficultés persistantes pour tourner autour du compagnon et des glissements en Fixe. Mettre les captures à disposition.
- **12:53:17 · Assistant.** Annoncer l’analyse des images et des mesures, en priorité sur le déplacement latéral en Lite.
- **12:54:59 · Assistant.** Distinguer le verrouillage virtuel de la perte de mesures de caméra en virage.
- **12:57:11 · Assistant.** Identifier la sortie du cadre pendant un tour et le retard du rendu sur un demi-tour simulé.
- **12:58:34 · Assistant.** Signaler la perte de translation pendant trois reprises très proches. Proposer de confirmer le déplacement par la paire suivante.
- **13:02:24 · Assistant.** Rapporter la reprise après une image sans texture et une dégradation provisoire du pic sur un quart de tour.
- **13:05:51 · Assistant.** Rapporter la correction de cette régression et un essai synthétique de tour complet avec accélération horizontale.
- **13:08:59 · Assistant.** Confirmer la mise à jour en émulation et le maintien de la caméra sur les répétitions d’image mesurables.
- **13:11:05 · Assistant.** Annoncer l’outil de relecture et une réduction estimée de 24 % du résidu sur trois fenêtres, sous réserve d’une nouvelle recette.
- **13:13:48 · Assistant.** Fournir le lien de l’APK 0.9.3 et confirmer son intégrité et la continuité de la signature.

Voir [AP-LITE-013](ORBITE_LITE.md). Couverture arrêtée avant les derniers contrôles GitHub et la réponse finale. Seuls les résultats agrégés sont conservés. Les messages privés, médias, journaux de mesures, liens de distribution et identifiants sont exclus.

## Contours de la scène

12 décembre 2026, heures UTC de la conversation disponible. Suite de la campagne précédente.

- **13:15:32 · Assistant.** Indiquer la mise à jour du code et du suivi du ticket de rotation.
- **13:18:16 · Assistant.** Remettre le lien privé de la 0.9.3 avec les limites des essais de virage.
- **13:23:02 · Propriétaire.** Constater une amélioration insuffisante. Demander de repérer les lignes visibles des objets et d’étudier l’affinement par des vues successives de la même scène. Fournir une nouvelle vidéo et son journal.
- **13:23:08 · Assistant.** Proposer de confronter la prise, les mesures et la géométrie des tracés existants.
- **13:24:35 · Propriétaire.** Autoriser notamment un petit modèle prédictif local si le téléphone reste suffisamment fluide.
- **13:24:42 · Assistant.** Garder cette piste ouverte et vérifier la charge de la version précédente.
- **13:27:58 · Assistant.** Identifier des traits de déplacement des points et proposer de séparer contours immédiats et arêtes confirmées depuis plusieurs points de vue.
- **13:34:23 · Assistant.** Signaler 41 mesures tardives et privilégier une première solution géométrique locale.
- **13:36:07 · Assistant.** Identifier une vitesse apparente lors d’une reprise d’ancienne référence. Distinguer sa détection en relecture de son effet physique.
- **13:37:58 · Assistant.** Rapporter la détection sur une première image de la vidéo, hors interface.
- **13:40:17 · Assistant.** Décider de renforcer le contraste des traits fins après essai sur fond clair en émulation.
- **13:42:38 · Assistant.** Confirmer la continuité de la signature et vérifier les filtres de tracés.
- **13:44:40 · Assistant.** Signaler la lecture du journal et du MP4 de test, les échecs de caméra en émulation et la réserve sur les performances physiques.

Voir [AP-LITE-014 et les preuves](SCENE_LITE.md). Couverture partielle arrêtée avant les derniers contrôles distants et la remise de la version. Les échanges privés sont synthétisés. Les fichiers de mesure, images, identifiants et liens de livraison restent hors du dépôt.

## Carte en Libre

12 décembre 2026, heures UTC de la conversation disponible.

- **13:46:17 · Assistant.** Confirmer le dépôt du code et la vérification du transfert de la version précédente.
- **13:48:31 · Assistant.** Livrer la 0.9.4 et proposer un essai des contours sous plusieurs angles, avec contrôle du coût et du glissement.
- **13:55:29 · Propriétaire.** Fournir de nouvelles données et signaler la suppression d’anciennes prises pour libérer du stockage.
- **13:55:35 · Assistant.** Prévoir une comparaison à partir des mesures déjà documentées.
- **13:55:42 · Assistant.** Annoncer la lecture croisée de la vidéo et du journal.
- **13:58:03 · Assistant.** Relever des observations en profondeur et 17 propositions de correction sans application.
- **13:59:45 · Propriétaire.** Proposer une mémoire progressive de la topographie en Libre pour faciliter les déplacements, les détours et la tenue du repère.
- **13:59:52 · Assistant.** Distinguer les hypothèses pour la marche et les mesures capables de corriger la caméra. Prévoir l’oubli des obstacles devenus incertains.
- **14:01:46 · Assistant.** Situer deux reprises brusques après des pas pendant une perte de vision et proposer un repli progressif.
- **14:06:01 · Assistant.** Rapporter le gain de couverture 3D en relecture et proposer une vue de dessus de la mémoire.
- **14:08:04 · Assistant.** Décrire les contrôles de détour en simulation et l’oubli lors de mesures contradictoires.
- **14:11:15 · Assistant.** Rapporter la vérification de l’APK en émulation et du cadran dans la vidéo.

Voir [AP-LITE-015 et les résultats](CARTE_LITE.md). Couverture limitée aux échanges accessibles avant les dernières vérifications distantes et la réponse de livraison. Les anciennes prises supprimées ne sont pas reconstituées. Aucun média utilisateur, journal de mesures, identifiant privé ou lien de distribution dans le dépôt.

## Trois essais et livraison

12 décembre 2026, heures UTC de la conversation disponible.

- **14:13:04 · Assistant.** Annoncer la mise à disposition du code de la carte locale et du compte rendu.
- **14:15:57 · Assistant.** Livrer l’APK 0.9.5.
- **14:47:25 · Propriétaire.** Fournir deux essais en extérieur antérieurs à la carte et une prise intérieure plus récente. Demander de retirer les anciens APK du stockage partagé à chaque remplacement, d’identifier la version dans les journaux et de proposer l’envoi de la vidéo après capture. Proposer, si utile, de réaffecter un ancien service distant en préservant la production voisine.
- **14:47:30 · Assistant.** Prévoir d’identifier les versions, les captures et les précédentes livraisons.
- **14:47:45 · Assistant.** Constater une version déjà disponible au démarrage et proposer le code de version et les noms de fichier communs.
- **14:53:14 · Assistant.** Identifier deux essais en 0.9.4 et un en 0.9.5, des difficultés de suivi et des sorties de champ. Conserver les calculs locaux.
- **14:54:49 · Propriétaire.** Préciser que le serveur est une piste différée pour la montée en charge.
- **14:54:55 · Assistant.** Prévoir de documenter cette option et la copie des prises par le fournisseur de documents.
- **14:55:35 · Propriétaire.** Envisager l’apprentissage sur le serveur en parallèle de la collecte en temps réel sur le téléphone.
- **14:55:45 · Assistant.** Distinguer entraînement différé et suivi embarqué, avec évaluation sur d’autres trajets.
- **14:58:18 · Assistant.** Rapporter le taux élevé de sorties de champ en extérieur et proposer une aide de cadrage et un ajustement du placement initial en Libre.
- **15:01:49 · Assistant.** Confirmer les copies locales et leur intégrité après relance en émulation.
- **15:07:08 · Assistant.** Rapporter l’essai de dossier indisponible, la reprise manuelle et l’ouverture de Drive sans connexion.
- **15:11:09 · Assistant.** Confirmer le contrôle du journal et des chevrons sur la prise en émulation.

[Analyse et limites de la 0.9.6](ESSAIS_096.md). Le journal s’arrête avant les derniers contrôles distants et la remise de cette version. Les résultats d’essai sont agrégés. Aucune vidéo, donnée brute, destination personnelle ou information privée d’infrastructure dans le dépôt.

## Tracés et envoi groupé

12 décembre 2026 · Heures UTC des messages accessibles. La suite précise la remise de la version précédente et la révision du transfert.

- **15:13:37 · Assistant.** Rapporter la réussite des deux contrôles distants et le dépôt du nouveau paquet.
- **15:15:09 · Assistant.** Livrer la 0.9.6 et les instructions de copie de la vidéo.
- **15:33:25 · Propriétaire.** Signaler la vue Tout incomplète et demander sa première position. Confirmer l’arrivée de la vidéo et demander que le journal accompagne aussi le transfert. Poursuivre les améliorations à partir des essais.
- **15:33:31 · Assistant.** Prévoir une comparaison des couches et de l’association entre les prises et leurs mesures.
- **15:36:00 · Assistant.** Identifier le journal de la prise parmi quatre et confirmer les omissions de carte et de certains contours 2D.
- **15:40:05 · Assistant.** Proposer une copie du journal commençant au lancement et s’arrêtant à la fin de chaque vidéo, avec un nom commun.
- **15:46:02 · Assistant.** Rapporter la lecture par une application Android de contrôle et les copies vers un dossier et une archive.
- **15:48:00 · Propriétaire.** Proposer aussi des corrections à distance utilisables pendant le suivi malgré le délai de réponse. Demander un avis et la poursuite du travail courant.
- **15:48:10 · Assistant.** Proposer une correction à la date de capture et une propagation des mouvements jusqu’au présent, avec rejet et lissage. Signaler une difficulté de remontée.
- **15:51:24 · Assistant.** Donner les déplacements estimés pendant 300 ms simulées et distinguer cette expérience d’une mesure réseau.
- **15:57:06 · Assistant.** Écarter une première préférence de retour par le côté défavorable au parcours intérieur et la conditionner à une marche confirmée.
- **15:59:09 · Assistant.** Confirmer les vérifications de Tout sur émulateur et la lecture des deux fichiers par une application distincte.
- **16:00:37 · Assistant.** Confirmer les limites de deux exports successifs, la sélection de la prise et la continuité de signature.

[Résultats et limites](ESSAIS_097.md) · [Piste du serveur](RECALAGE_DISTANT.md). Synthèse partielle antérieure aux derniers contrôles et à la remise de la 0.9.7. Les fichiers d’essai, comptes, adresses, destinations privées et sorties techniques brutes sont exclus. Aucune intervention sur un serveur décidée.

## Passage en V1

12 décembre 2026 · Heures UTC des échanges accessibles. Synthèse publiable. Les documents de session, adresses et conversations privées ne sont pas joints.

- **16:01:51 · Assistant.** Distinguer les sorties de champ des difficultés de hauteur lors de deux remontées.
- **16:03:27 · Assistant.** Signaler la publication du bilan et les vérifications avant remplacement du paquet.
- **16:05:54 · Assistant.** Livrer la 0.9.7 et détailler les limites de l’export et de la reprise du suivi. Présenter l’étude de recalage différé.
- **16:11:40 · Propriétaire.** Signaler de nouvelles difficultés en approche et en flexion, un sentiment de stagnation et demander une application complète au-delà du POC.
- **16:11:47 · Assistant.** Annoncer la reprise des essais et l’examen du périmètre de la V1.
- **16:12:29 · Propriétaire.** Laisser à l’assistant l’arbitrage du périmètre de la première version.
- **16:12:59 · Assistant.** Retenir une première version Android solo, avec priorité à la présence sur le téléphone existant, aux interactions, à la progression locale et à une interface soignée. Vidéo et journal identifiés ensemble. Serveur inchangé.

Le [cadrage V1](VERSION_1.md) distingue demande et choix de réalisation. Couverture partielle à l’ouverture du chantier.

### Révision sur le serveur

- **16:15:06 · Assistant.** Relever un déplacement autonome d’environ 84 cm pendant une flexion en Libre.
- **16:16:48 · Assistant.** Identifier deux cadences différentes entre caméra et recherche visuelle.
- **16:20:34 · Assistant.** Annoncer la réussite de la première simulation d’approche et de passage du marcheur.
- **16:21:05 · Propriétaire.** Préciser que le traitement sur le serveur doit être pris en compte dès maintenant.
- **16:21:16 · Assistant.** Intégrer le recalage horodaté et conserver un suivi local indépendant du réseau. Vérifier le cloisonnement sans supprimer d’autre service.

Cette décision remplace le report indiqué au début de la V1. La protection des autres services et des données personnelles reste en vigueur.

## Recalage et suivi rapide

**12 décembre 2026 · UTC · Assistant**. Suite du cadrage V1 et de la demande d’intégration immédiate du serveur. Synthèses des interventions disponibles, sans reproduire les médias ou les identifiants.

- **16:23:15 et 16:26:58.** Confirmer la présence des appareils sur le réseau privé et les premières corrections sur des trajectoires de contrôle.
- **16:28:34.** Annoncer la mise en service isolée et la première série de mesures depuis le PC. Rappeler que le trajet depuis le téléphone reste à vérifier.
- **16:31:44 et 16:35:53.** Tester le client Java et les échanges entre Android émulé et le serveur, y compris les refus. Identifier une reconnexion après inactivité.
- **16:41:28 et 16:42:54.** Séparer le traitement de la luminance de la boucle de rendu. Contrôler quatre orientations et les horodatages du second flux sous Android.
- **16:44:14 et 16:46:06.** Présenter les premiers essais synthétiques de flexion, de rotation autour du compagnon, d’obstruction et de surfaces sans détail.
- **16:47:54.** Utiliser le déplacement intermédiaire pour orienter la recherche de motifs. Garder les vérifications avant mémorisation.
- **16:49:16 et 16:50:36.** Mesurer une interruption simulée du calcul principal, puis empêcher le retour vers une pose ancienne si les deux calculs s’arrêtent.
- **16:52:37.** Réemployer les rotations et dates d’exposition de trois extraits sur des scènes synthétiques. Réduire les rejets en cas de masquage partiel. Distinguer ces mesures d’une observation physique.

## Vie du compagnon

**12 décembre 2026 · UTC · Assistant**. Suite des interventions accessibles sur la réalisation déléguée de la V1.

- **16:54:23 et 16:55:29.** Quantifier les écarts sur un tour et une perte simulés, puis vérifier la reprise.
- **16:57:13 et 16:59:34.** Introduire le profil local, les gestes et le jeu. Vérifier la réaction sans déplacement en Fixe.
- **17:02:13 et 17:04:04.** Relever les ajustements manuels de la hauteur et rendre la calibration et les commandes accessibles en scène.
- **17:05:56 et 17:07:45.** Essayer sous Android les gestes, les récompenses et la désactivation du recalage. Reprendre le compagnon du logo sur l’écran d’accueil.
- **17:11:17 et 17:13:22.** Vérifier les réglages et la progression à la relance ainsi que l’usage sans réseau et sa reprise.
- **17:14:48 et 17:16:52.** Examiner quinze vues du rendu et vérifier le parcours de navigation.
- **17:18:19 et 17:21:23.** Adapter le niveau de pelage à la cadence. Vérifier le rendu et améliorer l’accessibilité des étoiles quand les panneaux sont déployés.
- **17:24:50.** Confirmer les premiers contrôles GitHub et annoncer l’essai de mise à jour.
- **17:26:41 et 17:28:32.** Étudier la répétition des lignes de sol à partir du diagnostic, constater la réussite de la mise à jour et une dérive sur une mire animée avec des capteurs immobiles. Les coordonnées privées restent hors du dépôt.

## Appui et enregistrement

**12 décembre 2026 · UTC · Assistant**. Essais de la V1, avec séparation entre relecture de mesures, cas générés et application installée en émulation.

- **17:31:06, 17:34:37 et 17:36:23.** Vérifier les conditions de repos et deux corrections successives de dérive quand le téléphone est posé devant une image animée.
- **17:38:07 et 17:41:22.** Comparer la hauteur remontée par le suivi à celle qu’indiquent des espacements récurrents du sol. Relever un écart important sans disposer de la trajectoire physique.
- **17:43:17 et 17:45:52.** Essayer un repère de sol appris en session et construire un banc de mesure qui exécute les traitements d’image et de pose.
- **17:47:32, 17:49:40 et 17:51:49.** Observer une régression sur les surfaces peu contrastées, mettre en concurrence cinq variantes puis corriger le suivi rapide.
- **17:54:03, 17:56:41 et 17:58:27.** Vérifier la reprise après trois images sans information et le bouton de contrôle du serveur, y compris après passage en mode avion.
- **18:01:30 et 18:03:14.** Mesurer les écarts sur le sol synthétique et comparer motifs détectés et retenus parmi les segments journalisés sur le téléphone. Distinguer proposition et application de la correction.
- **18:05:00 et 18:06:35.** Tester la mise à jour Android, le refus puis la réouverture de la caméra, l’archive vidéo avec journal et les décisions de recalage pendant la capture.
- **18:08:19 et 18:10:38.** Identifier le coût de l’attente du rendu. Évaluer le calcul sur des expositions supplémentaires lorsque le rendu simulé descend à dix images par seconde.

## Vérification de la première candidate

**12 décembre 2026 · UTC · Assistant**. Essais de continuité du calcul, de lisibilité et d’installation.

- **18:12:27 et 18:14:19.** Mesurer les expositions traitées en amont du rendu et préparer le contrôle de l’effet du serveur sur la pose affichée.
- **18:15:43, 18:17:22 et 18:19:43.** Reproduire une double correction, tenir compte des mouvements jusqu’à réception de la réponse et distinguer un décalage durable d’une dérive locale déjà résorbée.
- **18:21:10 et 18:22:38.** Déployer le protocole révisé en conservant la compatibilité puis mesurer les réponses, les corrections retenues et celles effectivement visibles dans une scène émulée.
- **18:24:34 et 18:27:22.** Lever les chevauchements sur petit écran avec texte agrandi et vérifier le jeu avec les tracés affichés.
- **18:28:45 et 18:30:12.** Rétablir la limite d’âge des touches sur le pelage et vérifier le paquet signé.
- **18:31:49 et 18:33:41.** Contrôler la mise à jour depuis la 0.9.7 et les parcours de l’APK en émulation.

**12 décembre 2026 · Assistant, remise privée**. Fournir l’APK 1.0.0-rc.1, expliquer le test du réseau privé et la hauteur initiale. La date de remise est connue. La copie du message de livraison et les identifiants de partage restent hors du dépôt.

## Vérification des retours et des corrections

**12 décembre 2026 · UTC · Assistant**. Essais de robustesse après remise de la première candidate. Les comparaisons de version sur scènes générées sont distinctes de la validation physique.

- **18:38:38 et 18:39:52.** Relever une dégradation lorsque le motif du sol corrige la position latérale, puis un faux raccord sur des lames répétées malgré une majorité de correspondances visuelles.
- **18:41:31 et 18:43:03.** Distinguer une correspondance locale d’un retour à une ancienne vue. Réduire l’influence des surfaces éloignées et contrôler d’autres sols.
- **18:44:49 et 18:46:31.** Reproduire un saut lors du tour inverse, vérifier la continuité sur plusieurs images et guider la recherche dans les références protégées.
- **18:48:22 et 18:50:29.** Tirer du journal de la 0.9.7 une mesure de cohérence des détails affichés. Séparer perte d’analyse complète et perte de l’image dans les essais de flexion.
- **18:52:30, 18:54:12 et 18:55:49.** Observer que trois petites corrections peuvent détériorer la cohérence avec les repères locaux sur une courte séquence émulée. Tester l’atténuation selon le bruit et le délai, sur des dérives connues puis sur les positions issues de scènes générées.
- **18:57:12.** Expérimenter une comparaison de la zone d’appui en Fixe et examiner un faux positif sur une surface rayée.

## Zone de contact et perte de vue

**12 décembre 2026 · UTC · Assistant**. Essais de la deuxième candidate. Les chiffres sur les scènes générées servent au diagnostic. La validation sur le téléphone existant reste ouverte.

- **18:58:57, 19:00:25 et 19:01:56.** Écarter les faux positifs sur les rayures, comparer le sol vu sous plusieurs angles et limiter la fréquence du calcul sur les appareils plus lents.
- **19:04:10 et 19:05:57.** Constater une amélioration sur le tour inverse puis vérifier la signature et l’ordre des versions d’une première construction de la RC2.
- **19:08:43 et 19:10:26.** Vérifier les réglages, un aller-retour du VPS et l’absence de déplacement distant sur une séquence émulée contenant des réponses tardives, négligeables ou contradictoires.
- **19:11:54 et 19:14:07.** Rendre le budget de calcul indépendant de la charge du PC pour les comparaisons. Relever un pic d’erreur de hauteur pendant trois images blanches.
- **19:15:32 et 19:17:16.** Tester la continuité avec l’accéléromètre entre deux vues, le freinage et les pertes de capteurs. Harmoniser la durée des historiques des axes lors des mesures à cadence élevée.

## Remise de la deuxième candidate

**12 décembre 2026 · UTC · Assistant**. La RC2 remplace la candidate précédente dans la distribution privée.

- **19:19:30 et 19:21:33.** Confirmer les tests du moteur, du diagnostic et du service. Vérifier l’empreinte installée, les réglages, l’aide hors ligne et le retour du service.
- **Remise privée le même jour.** Communiquer le lien direct après réussite des deux contrôles GitHub, remplacement du fichier et vérification de son empreinte. Décrire le réglage de la hauteur, le bouton de test et la confirmation de la zone d’appui. Le lien et les informations du compte restent hors du dépôt.
- **19:23:51 et 19:25:55.** Mesurer le balayage du capteur et tester sur les correspondances déjà enregistrées l’effet potentiel d’une correction progressive. Ces recherches postérieures à la RC2 restent distinctes de la version fournie.

## Caméra et remise de la troisième candidate

**12 décembre 2026 · UTC · Assistant**. Suite des essais Lite dans le périmètre délégué, à partir du même journal de la 0.9.7. [Mesures et limites de la RC3](ESSAIS_RC3.md).

- **19:29:44 et 19:31:35.** La comparaison des heures et des focales sur les données du téléphone ne justifie pas une nouvelle constante pour cet appareil.
- **19:33:22 et 19:36:31.** Tester la lecture progressive sur des rotations puis douze scénarios de flou, de vitesse et de déplacement. Mesurer l’erreur par paire sur des poses connues.
- **19:39:36, 19:42:41 et 19:44:37.** Réduire le coût de la correction et prévoir son interruption en surcharge. Corriger le raccord de deux lignes du maillage de l’aperçu.
- **19:46:25.** Vérifier l’affichage dégagé en petit format. Conserver les tracés et rendre la carte déplaçable pendant la prise.
- **19:48:38 et 19:50:22.** Étudier la durée d’exposition et la baisse du taux d’acceptation pendant les rotations les plus rapides.
- **19:52:17 et 19:54:01.** Reproduire et corriger une erreur au premier appui. Différer l’apprentissage pendant les mouvements rapides et rétablir l’enregistrement de références plus nettes.
- **19:55:43, 19:57:18 et 19:59:39.** Ajouter un lecteur hors ligne. Pendant le pivot devant un objet vertical, repérer une montée extrapolée alors que le sol sort du champ. Rejouer le critère de recouvrement sur les mesures historiques.
- **20:02:13 et 20:03:34.** Consigner le code et tester la mise à jour privée en émulation. Vérifier la réaction à une coupure du réseau et au retour du serveur.
- **20:07:44 et 20:09:00.** Identifier une limitation de téléchargement de dépendances en CI, relancer le contrôle Android, vérifier la vidéo et l’identité du journal inclus dans le ZIP.
- **Remise privée le même jour.** Communiquer le lien direct après succès de la relance et vérification du remplacement du fichier. Rappeler la mise à jour sur place, le test du réseau privé et l’accès à la vue dégagée.

## Meubles et reprise du suivi

**12 décembre 2026 · UTC · Assistant**. Suite du travail délégué, sans nouvelle demande du propriétaire dans cet intervalle. Les versions intermédiaires et les mesures sur scène construite sont distinctes des essais sur le téléphone.

- **20:11:10, 20:13:19 et 20:15:30.** Après la remise de la RC3, reproduire la dérive sur des trajets où un meuble masque l’appui en tournant.
- **20:17:48, 20:19:25 et 20:20:58.** Comparer le mouvement apparent aux mesures de l’accéléromètre. Tester la recherche de la zone d’origine dans une portion plus large du sol.
- **20:22:08, 20:24:35 et 20:26:18.** Écarter un simple assouplissement du seuil. Les motifs répétés donnent des retours erronés. Vérifier le détail de la texture, ajouter des secousses et un décalage temporel.
- **20:27:42, 20:29:20 et 20:31:06.** Renforcer les confirmations nécessaires pour les reprises éloignées. Séparer mouvement observé et mouvement corrigé. Tester les interruptions courtes.
- **20:32:42, 20:34:37 et 20:36:03.** Créer des scènes avec meubles, décentrer l’appui et éprouver une seconde analyse d’image.
- **20:38:29.** Distinguer copie et synchronisation. Garder le journal en cours pendant une brève sélection de fichier.
- **20:41:44 et 20:42:43.** Sur seize trajets supplémentaires, exclure deux trajets où la caméra passait à travers le meuble. Conserver les cas qui régressent dans l’analyse.
- **20:45:52, 20:47:22 et 20:49:21.** Mesurer une distance au plan par les changements de vitesse. Rétablir la vérification indépendante des sauts de motif, même si la position affichée est lissée.
- **20:50:40 et 20:52:02.** Examiner les biais de l’accéléromètre, la fréquence et les intervalles calmes du dernier journal sur téléphone.
- **20:53:19.** Refaire un test du service privé en fonctionnement et distinguer le premier échange des suivants.
- **20:55:08 et 20:56:41.** Refuser de prolonger une estimation sans nouvelle preuve de distance. Une coupure arbitraire pouvait rétablir une échelle fausse en présence de mobilier.
- **20:58:14 et 20:59:30.** Ajouter une flexion lente et un autre profil de capteur. Rechercher la cause d’une dérive importante devant une paroi.
- **21:01:01 et 21:02:03.** Distinguer la confirmation de direction de la mesure de hauteur. Empêcher de petites corrections de relancer inutilement la recherche.
- **21:03:29 et 21:05:55.** Contrôler les essais, préparer le bilan des tours et étudier une référence ouverte aux personnes disposant d’une feuille A4. Le suivi naturel garde la priorité.
- **Décision technique de l’assistant.** Devant les résultats sur scènes calculées, prévoir un placement volontaire sur feuille blanche, limité au mode Fixe. Le faible contraste, les rectangles de même forme et les vues tronquées restent à qualifier.

## Appui A4 et livraison de la RC4

**12 décembre 2026 · UTC · Assistant**. Suite des choix délégués. Aucun échange supplémentaire du propriétaire dans cet intervalle. [Rapport de la RC4](ESSAIS_RC4.md). La remise du lien privé figure ici sous forme de synthèse, sans le lien ni le compte.

- **21:07:15 et 21:09:28.** Étudier la feuille blanche à plat et retenir un placement volontaire en Fixe. Relever les limites sur fond clair et sur des formes ambiguës.
- **21:11:01 à 21:14:32.** Prévoir un calcul local séparé, les contours et les mesures. Vérifier la compilation Android et la relance de l’intégration continue. Conserver le cache des compilations sur les branches prévues.
- **21:16:13.** L’essai émulé montre que le compagnon masque le repère à viser. Dégager l’image pendant le cadrage volontaire et ajouter la commande d’annulation.
- **21:19:13 et 21:20:53.** Identifier le retard sur un support presque uni dans le tour simulé. Comparer les mouvements de la caméra habituelle à ceux déduits des dimensions de la feuille.
- **21:22:30 à 21:25:34.** Évaluer une vitesse datée, la correction du biais des capteurs et la perte du repère. Utiliser aussi le suivi du sol quand les sources concordent.
- **21:27:37 et 21:28:57.** Ralentir la détection et avancer le masquage pendant la flexion. Réutiliser les mesures compatibles à la reprise sans créer un second placement.
- **21:30:30 à 21:33:24.** Vérifier les interruptions, la mise à jour privée, le test réseau et le viseur sur Android 13 émulé, puis les deux tâches GitHub.
- **Remise privée le 12 décembre 2026.** Partager au propriétaire le lien de la RC4, la procédure du test serveur et l’accès à l’appui facultatif. Le fichier privé est unique dans sa destination et son empreinte a été relue.
- **21:36:37.** Vérifier le contenu de l’archive, la continuité du journal et la distinction entre la correction du serveur et celle de la feuille.
- **21:37:58 et 21:39:25.** Relever une dérive encore forte en cours de tour devant un meuble. La bonne position finale ne suffit pas à valider le mouvement.

## Parallaxe et livraison de la RC5

**12 décembre 2026 · UTC · Assistant**. Suite des essais de la RC4 et de la demande d’intégration du serveur. Synthèse des messages accessibles et de la remise privée. Voir les [preuves de la RC5](ESSAIS_RC5.md). Aucune capture personnelle, information de connexion ou donnée de production dans le dépôt.

- **21:42:26 à 21:55:07.** Identifier plusieurs mesures successives prises sur un meuble. Comparer les vitesses de différentes zones, vérifier le coût du second calcul et rejouer le tour inverse.
- **21:59:02 à 22:12:45.** Isoler le cas des parois verticales pendant le tour. Mesurer la direction de translation après compensation de la rotation et tester le coût sous Android émulé.
- **22:19:10 à 22:30:49.** Ajouter du flou et des décalages entre les images et les capteurs. Vérifier la remontée, les interruptions et le calcul pendant un changement de direction.
- **22:32:49 à 22:39:35.** Corriger ensemble hauteur et translation sur une flexion en diagonale. À la suite d’un contre-exemple en pivot, permettre seulement de raccourcir la trajectoire observée. Espacer les calculs complémentaires en cas de charge.
- **22:41:35 et 22:45:04.** Signaler les progrès et les régressions sur les 37 parcours principaux, la mise à jour Android émulée et le retour du service après coupure. Écarter une reprise plus agressive du suivi.
- **Remise privée le 12 décembre 2026.** Donner au propriétaire le lien de la RC5, code 23. Vérifier le fichier unique sur Drive, le paquet, le retour après copie et l’archive vidéo avec journal.
- **22:49:17.** Distinguer une réponse du serveur d’une correction réellement affichée. Comparer ensuite les mêmes vues avec et sans le service privé sur sept parcours de synthèse.

**22:52:56 · Propriétaire**. Demande de terminer la tâche en cours, livrer et déployer la version puis arrêter le travail pour une pause.

**22:53:01 · Assistant**. Confirme que le paquet est disponible et que le service est actif. Termine les contrôles et les documents de livraison. Aucune itération suivante ni surveillance programmée.

**22:57:31 · Propriétaire**. Réitère la demande de s’arrêter dès que la tâche en cours est terminée.

**22:58:20 · Assistant**. Confirme la livraison et le déploiement, puis la pause.

## Suite de la RC5

**13 décembre 2026 à Paris · 12 décembre 2026 en UTC.** Les heures suivantes sont en UTC, comme dans la section précédente. Synthèse du fil accessible. Le ressenti sur la version actuelle ne quantifie ni la dérive au sol ni l’apport du serveur.

- **23:02:27 · Propriétaire**. Juge la version actuelle nettement meilleure que la précédente qu’il a essayée et demande une liste succincte du travail restant.
- **23:03:04 · Assistant**. Propose six rubriques de P0 à P4, avec deux volets en P1. Recommande de préserver la RC5 comme référence et de privilégier la compréhension de la pièce en 3D, l’intégration visuelle de Moka et la crédibilité de son comportement autonome.
- **23:04:34 · Propriétaire**. Demande d’enregistrer et de documenter cette liste dans le dépôt pour le prochain agent.
- **23:04:38 à 23:07:53 · Assistant**. Corrige le décompte initial de 48 à 50 points et relie la [backlog de reprise](BACKLOG.md#suite-de-la-rc5) aux travaux et essais antérieurs. La demande porte sur la documentation. La pause reste en vigueur.

## Reprise des vingt priorités

**13 décembre 2026 · UTC.** Synthèse publiable. Les accès, adresses, archives et données privées ne figurent pas dans ce journal.

- **07:21:33 · Propriétaire**. Relance le développement et sélectionne vingt améliorations de même priorité. Demande notamment un rayon réglable et une vie autonome qui ne soit pas centrée sur lui. Autorise le regroupement des travaux, la mémoire des lieux et l’apprentissage sur les essais.
- **07:21:39 · Assistant**. Prend la RC5 comme référence, avec maintien du fonctionnement local.
- **07:22:34 · Propriétaire**. Demande également la suppression de l’ancienne IA du serveur privé.
- **07:22:38 · Assistant**. Sépare cette opération du service de recalage et des autres services de production.
- **07:26:30 à 07:27:32 · Assistant**. Identifie puis retire le moteur d’inférence obsolète, ses modèles et son interface dépendante. Vérifie la continuité des services à préserver et environ 3,56 Go libérés.
- **07:28:23 à 07:34:31 · Assistant**. Analyse la prise RC5, signale l’absence de promenade autonome et l’orientation quasi constante vers la caméra durant les pauses. Vérifie la référence de départ.
- **07:40:01 à 07:42:05 · Assistant**. Communique une relecture intermédiaire sur 32 variantes du trajet enregistré, puis les contrôles de marche, de rappel et de placement. Ces relectures ne mesurent pas la dérive réelle.
- **07:46:14 à 07:51:14 · Assistant**. Présente la progression locale sans caméra, le widget, les contrôles du moteur, de la lumière et des expressions.
- **07:53:16 à 07:55:33 · Assistant**. Embarque un segmentateur hors ligne et distingue onze lancements dans les journaux disponibles. Réserve le lancement RC5 à une évaluation indépendante de l’entraînement.
- **07:58:47 à 08:00:59 · Assistant**. Décrit la stéréoscopie en mouvement, les contrôles Android de reconnaissance et les premières mesures synthétiques avec positions exactes.
- **08:03:29 à 08:09:41 · Assistant**. Distingue sol et plateaux, teste le choix d’un abri, la présence d’un passant et les masques de premier plan.
- **08:12:51 à 08:17:22 · Assistant**. Signale le rejet du shader d’ombre par OpenGL ES, corrige le nom réservé et vérifie le rendu de la géométrie réelle du compagnon sur émulateur. Décrit la commande locale de mémorisation des lieux.
- **08:19:58 à 08:21:46 · Assistant**. Contrôle les 88 trajectoires de référence et le modèle prédictif. Le premier modèle généralise moins bien sur RC5. Le recalibrage causal améliore l’erreur de probabilité, sans commander la pose.
- **08:25:43 · Propriétaire**. Demande à chaque avancée la liste intégrale des tâches, avec cases cochées pour les travaux terminés, vides avant démarrage et un repère distinct pour les travaux en cours.
- **08:25:59 à 08:27:57 · Assistant**. Adopte la liste ordonnée à trois états, distingue l’intégration vérifiée de la recette sur téléphone et communique les premières mesures de requêtes et de résidu après flexion.
- **08:34:28 à 08:43:46 · Assistant**. Compare les 504 combinaisons de suivi différé, indique les deux légers reculs, vérifie le correcteur déployé sur sept scènes et un décalage connu. Confirme la continuité des services voisins. Relève une silhouette de chaise scindée à tort.
- **08:47:06 à 08:48:46 · Assistant**. Signale la perte possible d’une demande de mémorisation pendant un recalage. Communique les six contrôles Android, la correction du masque de chaise et le réglage du rayon. Le téléphone reste à qualifier.
- **08:53:41 · Assistant**. Décrit les délais d’inférence observés sur émulateur et la priorité accordée aux positions mesurées reçues après l’aperçu d’une même image.
- **08:59:35 à 09:06:22 · Assistant**. Vérifie la reprise et la CI, précise pourquoi une vidéo avec des tracés ne suffit pas pour mesurer la mémoire du décor. Présente la recherche de vues utiles sur une séquence de bureaux.
- **09:09:01 à 09:14:49 · Assistant**. Compare dix réouvertures de la mémoire, puis les erreurs de reconnaissance sur un décor témoin. Marque les vingt améliorations et le retrait de l’ancienne IA vérifiés sur leurs essais ciblés. Poursuit les contrôles d’ensemble avant livraison.
- **09:21:01 à 09:25:29 · Assistant**. Rouvre le point 3 après avoir comparé sur des images publiques les masques de personnes en mouvement aux profondeurs mesurées. Signale la surestimation en cas de pieds hors cadre et contrôle les masquages erronés.
- **09:27:30 à 09:29:29 · Assistant**. Communique une mesure intermédiaire puis relève la disparition des masques mobiles entre deux analyses. Ajoute une recherche de déplacement indépendante du mouvement de la caméra.
- **09:32:18 à 09:33:58 · Assistant**. Referme le point 3 sur un second trajet de contrôle en indiquant la limite en mouvement. Vérifie le carnet du jardin et l’ajout au lanceur sur l’émulateur.
- **09:36:07 à 09:40:06 · Assistant**. Relève 37 interruptions pendant une première session, corrige l’emploi du lecteur graphique lors d’une seconde lecture de l’image Camera2. Après correction, vérifie 57 secondes lectures parmi 498 sans erreur. Vérifie aussi une nouvelle visite, l’oubli et l’absence du nom dans le journal technique.
- **09:41:38 à 09:43:22 · Assistant**. Confirme les contrôles du rayon et des modes sur l’émulateur. Vérifie le parcours de retour au menu et propose de compléter les lieux déjà inscrits sans nouvelle saisie.
- **09:45:53 à 09:52:04 · Assistant**. Durcit la sélection des vues pour ne pas remplir la mémoire avec une répétition pauvre en indices. Vérifie les neuf tests Android, l’affichage agrandi sur petit écran et les dix retours dans les bureaux de contrôle.
- **09:53:41 à 10:00:54 · Assistant**. Identifie la perte prématurée des obstacles sur support immobile. Vérifie la conservation conditionnelle, les délais de péremption et l’identité des mesures caméra sur les 88 trajectoires de la RC5.
- **10:03:12 à 10:07:29 · Assistant**. Communique le premier essai sur sol filmé avec profondeur indépendante. Rouvre le point 3 après avoir mesuré le peu de surfaces occultantes sans étiquette. Distingue la reconnaissance d’une silhouette de la possibilité d’en déduire une distance.
- **10:09:08 à 10:15:04 · Assistant**. Décrit plusieurs variantes intermédiaires de troisième vue par point, d’extension des surfaces et de traitement des bords. Ajoute une évaluation aux hauteurs possibles du corps pour suivre les débordements sur le sol.
- **10:17:12 à 10:21:48 · Assistant**. Vérifie la mémoire courte des occultations, la conservation du mur synthétique, les erreurs de profondeur et l’expiration indépendante des masques.
- **10:24:30 à 10:33:15 · Assistant**. Mesure la couverture sur la pièce entière puis le débordement sur le sol. Ajoute les compteurs des masques et contrôle sur Android les observations de mobilier. Ferme le point 3 après ce premier banc en maintenant la réserve sur téléphone.
- **10:35:20 à 10:42:37 · Assistant**. Vérifie les neuf tests Android et la continuité de signature. Distingue la correction des pieds de meuble à faible hauteur des premiers essais de pièce.
- **10:48:41 à 10:51:56 · Assistant**. Contrôle le passage de la RC5 à la candidate de travail d4267cf sur émulateur. Vérifie le profil, la hauteur, le mode Libre, la progression, la conservation du rayon après arrêt, les deux parcours de menu et la vue dégagée. Les deux contrôles GitHub réussissent.
- **10:53:21 à 11:00:02 · Assistant**. Teste sur un bureau supplémentaire l’effet de la reconnaissance embarquée. Étudie les surfaces unies, relève les risques de confondre une partie du sol avec le meuble et compare les bords inférieurs.
- **11:01:36 · Assistant**. Rouvre le point 3. Une surface ne doit pas cesser de masquer le compagnon du seul fait que le téléphone vient d’être immobilisé. Distingue la durée d’un masque de celle des observations qui ont servi à le construire.
- **11:05:57 · Assistant**. Rapporte la conservation de la surface au repos avec contrôles répétés sur les données initiales et la disparition des masques invalidés.
- **11:11:30 · Assistant**. Distingue le succès des dix contrôles Android après préchauffage et la difficulté reproduite au démarrage.
- **11:17:15 · Assistant**. Détecte un débordement à la limite du tapis et du meuble dans le test de parallaxe.
- **11:23:25 · Assistant**. Compare les améliorations sur la petite armoire aux difficultés persistantes sur la grande surface claire.
- **11:26:53 et 11:34:00 · Assistant**. Attribue une première perte à froid au coût des mesures qui fait expirer une observation avant la troisième vue. Adapte la densité des correspondances et relance les essais.
- **11:35:36 et 11:37:42 · Assistant**. Isole une seconde cause au repos. Une segmentation lente bloque la comparaison d’une surface déjà connue. Sépare la vérification des profondeurs et le calcul des classes. Ajoute le contrôle de l’effacement au changement de scène.
- **11:40:06 et 11:41:18 · Assistant**. Ferme à nouveau le point 3 après les vérifications à froid du contrôle indépendant des surfaces. Donne la liste complète et le statut des essais. Les dix contrôles Android réussissent lors des deux lancements de cette étape.
- **11:43:24 · Assistant**. Compare la grille de points complète à trois niveaux de réduction sur une pièce filmée. La réduction du délai se paie par une couverture plus faible.
- **11:45:14 et 11:46:54 · Assistant**. Identifie une large zone attribuée à une chaise à tort. Tient compte de la distance au sol quand les points sont peu nombreux et la classe incertaine.
- **11:50:24 et 11:51:43 · Assistant**. Distingue grande façade et ouverture dans les essais contrôlés. Le gain de couverture sur les armoires dépend du rejet des intervalles ouverts et du fond.
- **11:56:00 et 11:57:14 · Assistant**. Élargit les essais de fond à 112 combinaisons de distance, de motif et d’écart de pose. Une première version laisse trois erreurs. L’analyse des répétitions et de la vue récente les écarte sur ce banc de réglage.
- **11:59:34 · Assistant**. Intègre le contrôle des montants triangulés, leur tracé et le détail des surfaces dans les mesures du journal technique.
- **12:02:07 · Assistant**. Vérifie la disponibilité du correcteur et l’absence des anciens services d’IA. Distingue le contrôle immédiat des services voisins et les changements observés plus tard, en dehors de ces interventions.
- **12:04:08 à 12:08:19 · Assistant**. Signale la réussite de la CI du code Android, des contrôles du service et des outils. Vérifie la correspondance des vingt priorités avec les essais et les limites publiables.
- **12:10:01 et 12:14:50 · Assistant**. Vérifie le signataire et le passage de 23 à 24. Prépare une installation de la RC5 sur un émulateur isolé pour essayer le paquet destiné à la livraison.
- **12:16:32 et 12:17:40 · Assistant**. Confirme la conservation du profil après mise à jour, les deux modes compatibles hors ligne et le rayon après relance. Teste le partage groupé local.
- **12:19:05 · Assistant**. Vérifie le décodage de la vidéo de test, son association au journal et la continuité du journal principal. Lance la comparaison des trajectoires depuis les sources de la candidate signée.
- **12:21:10 et 12:23:04 · Assistant**. Constate des délais élevés sur l’émulateur en charge. Ajoute au lecteur de journaux la séparation des durées de calcul et la répartition des intentions en Libre. Distingue les durées sur mire des performances du téléphone.
- **12:26:00 · Assistant**. Confirme les 43 tests du lecteur et des outils ainsi que la lecture d’une session antérieure.
- **12:26:44 · Assistant**. Transmet le lien privé de la RC6 et les états de la liste complète. Confirme la mise à jour en place, le contrôle du fichier livré et la comparaison des sept mesures sur 88 trajectoires de référence. Distingue intégration des vingt améliorations, nettoyage demandé et essai physique encore à faire.

### Après la livraison de la RC6

Suite du même fil du 13 décembre 2026, en UTC. Les résultats provisoires restent distincts des mesures de la version retenue. Les contenus des prises privées et les identifiants restent exclus.

- **12:28:07 · Assistant**. Transmet le bilan public de la RC6.
- **12:29:27 et 12:32:08 · Assistant**. Retrouve dans le dossier d’essais un second enregistrement RC5, inconnu lors de la mise au point du prédicteur. Vérifie sa concordance avec son journal et mesure la prévision sur ce lancement à part.
- **12:34:26 et 12:36:44 · Assistant**. Rouvre les points 9 et 12 du suivi demandé. Sépare les pertes de vue lors de la marche des brusques variations de hauteur estimée par la caméra.
- **12:41:29 et 12:45:31 · Assistant**. Écarte un premier changement de dépassement qui rend Moka moins visible. Essaie un contrôle de cohérence entre les images et le mouvement vertical, y compris les prolongements d’une vitesse contestée.
- **12:51:30 et 12:52:38 · Assistant**. Distingue la visibilité et la proximité du marcheur. Retrouve les mesures des 88 trajectoires de référence après introduction du contrôle vertical.
- **12:54:14 à 12:57:31 · Assistant**. Expérimente une préférence pour des destinations déjà cadrées. Ajoute des marches antérieures, sépare les replacements et les reprises de flux. Annonce les premiers résultats et poursuit les essais sur les points de chute.
- **13:00:11 et 13:02:21 · Assistant**. Étend la relecture à près de 21 minutes, signale les variations entre les prises et communique l’état de toute la liste. Maintient les déplacements et les collisions en contrôle.
- **13:04:19 et 13:07:27 · Assistant**. Vérifie les virages, les arrêts et les obstacles sur 288 scénarios. Isole dans les relectures deux situations de chevauchement déjà présentes à l’initialisation.
- **13:10:27 · Assistant**. Mesure les intervalles rapides recoupant une incohérence verticale. Vérifie séparément les vraies flexions simulées et les vitesses erronées injectées.
- **13:12:56 · Assistant**. Documente la comparaison des parcours entre les versions et relance l’audit après une modification du script en cours d’exécution.
- **13:16:09 à 13:20:18 · Assistant**. Communique la liste d’avancement et les mesures de marche, puis confirme les deux contrôles GitHub et la signature d’un premier assemblage de code 25.
- **13:22:28 et 13:24:11 · Assistant**. Rouvre les points 2 et 3 après la perte du relief d’un mur sur l’émulateur à froid. Le même essai réussit à chaud. Retient la livraison pour traiter le problème.
- **13:25:53 et 13:27:46 · Assistant**. Réduit les lectures répétées pendant le calcul du relief et de la segmentation. Confronte les entrées, catégories et scores aux résultats précédents sur quatre formats.
- **13:31:39 à 13:35:37 · Assistant**. Isole une longue attente de la reconnaissance et la perte d’une mesure reçue après son aperçu. Sépare les deux calculs et vérifie leur interruption.
- **13:37:31 et 13:38:57 · Assistant**. Retrouve les quatre contrôles successifs du mur, complète les diagnostics et communique l’état de toute la liste après treize tests Android à froid puis à chaud. Conserve une vérification complémentaire sur la silhouette reconnue tardivement.
- **13:40:43 et 13:42:33 · Assistant**. Retire la profondeur provisoire d’une silhouette mobile et ses cellules récentes. Vérifie la conservation des surfaces voisines et des observations plus récentes.
- **13:44:30 et 13:45:48 · Assistant**. Vérifie le retrait de 964 pixels sur la mire Android et la conservation des 1 060 pixels voisins. Confirme les quatorze contrôles à froid et à chaud, puis signale les limites du maintien d’une personne en rotation.
- **13:48:00 et 13:49:36 · Assistant**. Identifie la perte de la direction de recherche quand tous les candidats sont refusés. Écarte un premier résultat qui ajoute trop d’occultations incorrectes.
- **13:51:40 et 13:53:37 · Assistant**. Réserve deux séquences supplémentaires à la vérification et confronte le déplacement d’une personne à celui de la caméra seule. Annonce les deux contrôles GitHub réussis pour le correctif de charge.
- **13:55:28 et 13:58:34 · Assistant**. Communique les mesures successives, avec puis sans les erreurs supplémentaires à 2 m sur les séquences de réglage. Signale les variations entre les mouvements.
- **14:00:07 et 14:02:54 · Assistant**. Contrôle le suivi partiel en simulation, les refus face à des images incompatibles et prépare la comparaison de la charge sur Android, en alternant l’ordre d’exécution.
- **14:05:41 et 14:07:36 · Assistant**. Fixe la version de comparaison avant les nouvelles scènes. Vérifie la traçabilité des vingt demandes et prépare le contrôle sur deux autres trajectoires.
- **14:09:20 et 14:10:45 · Assistant**. Compare les coûts de projection à froid et à chaud. Sur les trajectoires réservées, mesure un gain en rotation et quelques pertes à caméra fixe à 2 m. Communique toute la liste avec le statut des essais sur téléphone séparé.
- **14:12:41 et 14:14:23 · Assistant**. Confirme les contrôles GitHub, distingue la vérification sur émulateur de la recette physique et vérifie la comparaison entre le journal de capture et le journal complet sur un export précédent.
- **14:15:51 et 14:16:58 · Assistant**. Termine l’audit local et vérifie le paquet signé de code 25, dont la signature et la compatibilité avec la version diffusée.
- **14:18:57 et 14:20:04 · Assistant**. Retient la mise à jour après un échec intermittent à froid. Revoit le point de départ du délai maximal entre deux calculs et annonce un contrôle ciblé.
- **14:24:12 et 14:25:36 · Assistant**. Reprend les contrôles à froid, vérifie le plafond de régulation sur 67 332 cas et complète les mesures du journal. Communique toute la liste avec le relief et les occultations en vérification.
- **14:27:31 à 14:30:55 · Assistant**. Termine deux départs à froid et deux répétitions à chaud de la suite Android, réussis. Distingue la simulation de l’essai sur le téléphone du propriétaire.
- **14:32:22 et 14:34:00 · Assistant**. Confirme la signature du candidat et ses contrôles à distance, sans le présenter comme déposé.
- **14:36:04 à 14:39:08 · Assistant**. Repère un troisième essai RC5. Récupère le journal, vérifie son empreinte et signale que le connecteur ne permet pas de lire cette dernière vidéo de plus d’un gigaoctet. Aucun accès à l’écran en cours d’utilisation.
- **14:42:23 à 14:45:10 · Assistant**. Isole dans le journal deux attentes prolongées après la commande de replacement et réouvre les points 9 et 3. Communique l’ensemble de la liste.
- **14:46:25 et 14:48:34 · Assistant**. Compare les déplacements sur les tronçons où le compagnon avait une position. Préserve sa position lors d’un refus de replacement.
- **14:51:44 à 14:56:22 · Assistant**. Mesure l’effet du rayon et des panneaux sur les possibilités de placement. Vérifie les premiers cas synthétiques et la relecture des tentatives. Écarte une extension du masque qui couvre trop de parquet.
- **15:02:10 et 15:03:49 · Assistant**. Observe des erreurs sur un tapis synthétique et exige une vérification spatiale autour de chaque projection. Rectifie l’interprétation du mode Fixe et des valeurs hors écran dans les anciens journaux.
- **15:05:43 et 15:07:19 · Assistant**. Tient compte de la mini-carte et du sol visible sous l’horizon, rejoue les angles enregistrés et distingue les possibilités géométriques des placements réels.
- **15:08:33 à 15:11:51 · Assistant**. Publie le correctif de replacement sur develop, détaille l’avancement des vingt demandes et du nettoyage du serveur, puis vérifie la lecture des périodes sans appui et des projections dans le cadre. Les deux contrôles GitHub réussissent.
- **15:18:14 et 15:20:28 · Assistant**. Relie les pertes de suivi à une sélection de points trop faible près de l’horizon dans le dernier journal. Rouvre le premier point.
- **15:23:09 · Assistant**. Indique que le complément sur les meubles bas passe les tests Android et actualise la liste.
- **15:25:01 à 15:34:23 · Assistant**. Mesure les gains d’une grille adaptée à la zone visible et teste les retours sur faible contraste et les changements de décor. Réserve un trajet filmé supplémentaire.
- **15:41:13 et 15:43:03 · Assistant**. Détecte puis écarte une erreur de déplacement sur un bureau. Met à jour la liste des travaux et les résultats du premier contrôle.
- **15:44:46 et 15:46:49 · Assistant**. Signale les quatre erreurs du second groupe, resserre le contrôle des grandes corrections et isole le faible contraste dans la seule partie basse de l’image.
- **15:48:50 à 15:55:39 · Assistant**. Compare les déplacements à faible contraste, les pertes et les retours sur quarante trajets. Vérifie la compilation et les premiers essais Android, puis limite la durée du complément de recherche.
- **15:58:27 à 16:03:30 · Assistant**. Situe les cinq erreurs retenues sur le plateau du bureau. Termine les essais de mémoire à froid et à chaud et rouvre la détection des surfaces. Actualise les cases de suivi.
- **16:05:31 à 16:15:54 · Assistant**. Compare la géométrie des vues précédentes, vérifie les corrections locales et protégées et présente les mesures du contrôle par paires, y compris les observations sans amélioration.
- **16:17:33 à 16:26:22 · Assistant**. Repère les cas sans carte initiale, examine les accélérations disponibles et mesure la fréquence des images où le téléphone vise trop haut pour la voie rapide de la RC5.
- **16:28:33 à 16:34:56 · Assistant**. Écarte le simple abaissement du seuil qui confond un mur avec le sol. Essaie une mesure de pente, maintient la vérification d’échelle séparée et communique le résultat des 88 parcours avec la correction géométrique.
- **16:36:30 à 16:44:35 · Assistant**. Étudie les variations rapides de profondeur et plusieurs façons de regrouper les mesures par intervalles. Rejoue des parcours à la cadence initiale des caméras.
- **16:47:18 à 16:55:33 · Assistant**. Corrige le signe des quaternions interpolés dans le banc de test et retire les chiffres affectés. Protège les observations qui ont déjà une mesure de sol fiable. Revérifie 27 trajets sensibles.
- **16:57:18 à 17:03:10 · Assistant**. Présente la relecture du bureau et les essais de mouvement contrôlé. Sur cinq séquences, signale la diminution des erreurs de déplacement importantes et la hausse de l’erreur de position au 95ᵉ percentile sur les translations.
- **17:12:02 à 17:15:58 · Assistant**. Met à jour la liste des vingt points et du nettoyage du serveur. Distingue les essais logiciels de l’essai sur appareil. Vérifie le contrôle Android à faible inclinaison avec et sans capteur, la CI et la comparaison des trajectoires avec la RC5.
- **17:17 à 17:20 UTC · Assistant**. Confirme les quatre passages des seize tests Android, la signature et les vérifications du paquet. Propose les deux parcours de mise à jour.
- **17:20:11 UTC · Propriétaire**. Confirme avoir sauté la RC6 et demande la livraison du prochain APK au plus vite, puis une pause immédiate pour pouvoir tester les nouveautés.
- **17:20 UTC · Assistant**. Donne priorité au contrôle du paquet contre la RC5 et à la remise privée de la RC7. Suspend les essais supplémentaires.

## Retour de la RC7 et reprise des lieux

Suite du 13 décembre 2026, heures UTC de la conversation et repères des tours. Synthèse publiable. Noms des lieux privés, extraits de vidéos, journaux de mesures, signatures et accès exclus.

- **17:20 · Assistant**. Remet le lien privé de la RC7, vérifie le paquet et s’arrête. L’essai des migrations de profil reste ouvert.
- **17:49 · Propriétaire**. Demande de choisir un lieu au début de Lite, de l’enrichir sur la durée de la scène, de rattacher une prise après coup et de corriger les occultations en limitant les essais.
- **17:51 · Assistant**. Identifie la fenêtre de douze secondes et les six vues, puis explique le regroupement des noms identiques. Les prises ne sont pas encore visibles.
- **17:55 · Propriétaire**. Confirme les quatre nouvelles prises disponibles, refuse toute coupure selon un nombre de secondes ou d’angles et autorise la récupération du lieu à partir des enregistrements.
- **17:58 · Assistant**. Observe une seule fiche et une interruption lors du passage à la capture vidéo. Sépare la durée de la visite de celle de l’enregistrement.
- **18:02 à 18:05 · Assistant**. Sépare les vues en attente des pièces déjà choisies et prépare la reprise des enregistrements.
- **18:09 à 18:16 · Assistant**. Retient 193 signatures distinctes des quatre prises. Vérifie la reprise chiffrée et compare les masques hors téléphone. Distingue les améliorations livrées du contrôle physique restant.
- **18:18 à 18:20 · Assistant**. Vérifie le parcours de fin de prise, l’enregistrement puis la proposition de la même pièce au lancement suivant sur émulateur. Prévoit un accès manuel si la recherche des originaux échoue.
- **18:23 à 18:24 · Assistant**. Confirme la mise à jour signée et les limites des occultations mesurées sur scènes de référence.

- **13 décembre, 18:25 à 18:29 UTC · Assistant**. Confirme les contrôles du moteur et d’Android, puis le remplacement privé du paquet et la vérification de son empreinte. Donne la procédure de reprise et s’arrête pour laisser le propriétaire essayer la RC8.

## Retour de la RC8 et mémoire évolutive

14 décembre 2026. Les heures individuelles de ces messages ne sont pas disponibles ici. Les temps repérant un passage dans les prises sont relatifs à la vidéo. Synthèse publiable de la conversation accessible. Les noms des lieux, données identifiantes, médias, accès, signatures, journaux bruts et visualisation privée sont exclus. Aucune reconstitution des échanges absents.

- **Propriétaire.** Demande d’examiner les nouveaux fichiers et de comparer la connaissance acquise après un scan important à la compréhension humaine de la pièce.
- **Assistant.** Distingue la reconnaissance visuelle, le relief exploitable, les objets réellement pris en compte et le masquage du corps.
- **Propriétaire.** Signale particulièrement l’occultation, les volumes et les obstacles encore peu convaincants. Demande d’inclure une par une les vidéos ajoutées entre-temps.
- **Assistant.** Analyse séparément trois prises RC8 et leurs journaux, remet un diagnostic interactif privé et rapporte les limites. La visite longue passe de 385 à 1 365 vues. Sur une fenêtre de quatre secondes, 13 des 20 mesures de relief suggèrent une surface devant Moka, avec couverture estimée nulle sur les 210 rendus. Présente cette divergence comme une piste à vérifier. Propose vingt travaux, dont une carte persistante, une meilleure association des mesures et l’étude conditionnelle du calcul distant.
- **Propriétaire.** Demande de transmettre dans GitHub toutes les consignes, recommandations, intuitions, réserves et étapes vers la cible au prochain agent.
- **Assistant.** Prépare un passage de relais documentaire. Identifie les limites du compteur d’obstacles et de l’estimation de couverture.
- **Propriétaire.** Propose de distinguer les couches passagères, les meubles mobiles qui appartiennent habituellement au lieu et les surfaces structurantes. Souligne que tout peut changer, même la structure, et que l’apprentissage doit pouvoir se réviser.
- **Assistant.** Propose de différencier changement local, zone cachée et erreur de pose. Une modification d’apparence n’efface pas le support.
- **Propriétaire.** Suggère des poids qui évoluent avec les reconnaissances et le contexte, afin que Moka anticipe ce qu’il n’a pas encore revu pendant cette visite.
- **Assistant.** Distingue identité, présence habituelle, emplacement, stabilité et visibilité immédiate. Propose des preuves indépendantes, une révision locale et des essais de réapparition. Les coefficients, la méthode de fusion et les extensions distantes restent à évaluer.

Voir le [relais spatial](RELAIS_SPATIAL.md), les [observations et réserves](RETOUR_RC8.md), les [règles proposées pour la mémoire](MEMOIRE_EVOLUTIVE.md) et les [tickets](BACKLOG.md#suite-spatiale-de-la-rc8).

## Développement après le relais spatial

14 décembre 2026, heures UTC si disponibles. Synthèse publiable. Les journaux détaillés et les médias restent privés.

- **06:23 · Propriétaire.** Relance le développement sur la base du relais spatial et de toutes les nouvelles prises disponibles. Demande de corriger les problèmes relevés pour obtenir une application utilisable.
- **Assistant.** Repère trois nouvelles paires vidéo et journal. Reprend les trois précédentes pour les comparaisons.
- **Propriétaire.** Demande si un apprentissage spécialisé fonctionne déjà à chaque session, indépendamment du lieu.
- **Assistant.** Distingue le prédicteur initial entraîné hors ligne, l’adaptation temporaire d’une session et la persistance des poids sur le téléphone.
- **06:26 · Propriétaire.** Demande que chaque session contribue aussi à la détection, aux placements et aux déplacements, avec plusieurs modèles si utile.
- **Assistant.** Propose des apprentissages séparés par tâche, fondés sur des observations ultérieures et des résultats de trajet vérifiables.

- **Assistant, 14 décembre.** Reprend les trois prises initiales et décrit séparément les trois nouvelles. Sépare les plans détectés du masque effectivement projeté. Implémente un stockage par zone et par exposition, la comparaison des visites, les changements locaux, un lecteur sans caméra et la pondération des déplacements. Conserve les anciennes signatures comme repères d’apparence.
- **Assistant.** Réalise quatre modèles légers partagés entre les visites Lite. Réutilise les six lancements RC8 dédupliqués pour initialiser le seul suivi de la caméra. Les trois autres apprennent sur l’appareil à partir de résultats contrôlables. Aucun nouveau transfert au serveur. Les deux réseaux supplémentaires évalués restent hors APK.
- **Assistant, 08:32 UTC.** Indique le premier échec de fraîcheur sous charge de l’émulateur et la réussite du cas isolé. Le second parcours de quinze contrôles Android réussit sans modifier les seuils. Les mesures sur banc et les réserves sont conservées dans [le rapport RC9](ESSAIS_RC9.md). En attente d’un retour physique du propriétaire. Cette synthèse exclut les médias, les lieux, les identifiants et les échanges techniques internes.
- **Assistant, 08:38 UTC.** Isole une régression sur le tour synthétique. La correction inertielle est limitée aux dérives vers les butées et aux sauts incompatibles avec une immobilité mesurée. Le test de taille revient à 2,6 % d’écart.
- **Assistant, 08:47 UTC.** Confirme les contrôles du moteur et de la mise à jour privée sur émulateur. Communique une hausse de couverture sur les séquences de référence et 352 raccords confirmés sur 781 requêtes. Garde ouvertes la recette physique, la réaction au déplacement réel des meubles et l’efficacité des trajets.

## Retour sur la RC9 et candidate RC10

14 décembre 2026. Synthèse publiable des messages disponibles et des résultats vérifiés. Les heures indiquées sont en UTC. Les fichiers d’essai, les identifiants, les lieux, les données d’accès et les échanges internes sont exclus.

- **17:14 · Propriétaire.** Demande une analyse des nouvelles prises, notamment de la reconstruction de la pièce déjà visitée, des occultations et des progrès de Moka entre sessions. Demande de corriger les défauts constatés.
- **Assistant.** Recoupe les vidéos avec les journaux correspondants, en vérifiant aussi les envois classés séparément. Distingue la reconnaissance visuelle du lieu et sa localisation géométrique.
- **17:21 · Propriétaire.** Signale de nouvelles prises pendant le traitement.
- **Assistant.** Intègre les trois prises de la RC9 aux trois prises supplémentaires de la RC8. Identifie un plateau décalé sans projection, des zones disjointes et une confusion possible entre la mesure d’un trajet envisagé et celle d’un mouvement réalisé. Les dernières vues du lieu se retrouvent aussi après l’arrêt des enregistrements.
- **Assistant.** Reprend les calculs stéréo, la vérification à l’arrêt, le retour sur une zone, la lecture des anciennes cartes et la mesure des quatre apprentissages. Garde les poids déjà appris sur le téléphone. La calibration de hauteur dans Lite demande désormais une validation explicite.
- **18:06 · Assistant.** Confirme les contrôles du moteur, de la candidate signée et de la mise à jour sur émulateur. Le [rapport RC10](ESSAIS_RC10.md) distingue les gains sur banc, les erreurs encore visibles et les contrôles qui nécessitent le téléphone du propriétaire.

## Retour de la RC10 et plan manipulable

15 décembre 2026. Synthèse publiable de la reprise. Les dates disponibles sont en UTC. Les noms, les données de localisation, les médias, les identifiants, les journaux bruts et les messages techniques internes sont exclus.

- **14 décembre, 18:14 · Assistant.** Livre la RC10 signée après les deux contrôles GitHub, signale les limites du maintien à l’arrêt et de la reconstruction par zones. Demande de conserver le même lieu pour les essais suivants.
- **15 décembre, 09:45 · Propriétaire.** Transmet de nouveaux essais, souhaite voir ce qui manque dans la pièce reconstruite et demande de corriger les défauts persistants.
- **Assistant.** Propose de rapprocher les prises des journaux, puis d’indiquer les parties mal observées sur la carte locale.
- **09:46 · Propriétaire.** Précise le besoin d’un plan tridimensionnel interactif avec zoom et rotation.
- **Assistant.** Retrouve deux prises RC10. Retient la manipulation directe, le déplacement à deux doigts, la vue de dessus et le repérage des zones à revoir. Les points captés, les surfaces déduites à la consultation et les prédictions utiles à Moka restent distincts.
- **10:37 · Assistant.** Dresse le point des priorités. Montre comment distinguer les zones faibles, les lacunes possibles et les surfaces calculées sur une pièce témoin. Garde ouvertes la qualité du suivi et celle des occultations sur téléphone.
- **10:50 · Assistant.** Enregistre le code de la RC11 sur develop. Vérifie la consultation sans caméra et la continuité d’installation dans un émulateur isolé.
- **10:58 · Assistant.** Signale le gain de retours confirmés en conditions dégradées sur le banc, et les erreurs qui persistent sur le sol lorsque les vues sont trop espacées.
- **11:01 · Assistant.** Vérifie la conservation de la progression témoin et l’accès au menu de cartes sans permission caméra. Signale la différence entre les mesures du banc et la couverture réelle de la pièce.
- **11:02 à 11:05 · Assistant.** Repère deux numéros superposés dans la vue de dessus, sépare les étiquettes à l’écran, relie chaque numéro à la case correspondante et contrôle les captures Android. Les points mesurés restent à leur place.

## Une pièce choisie, un seul plan

15 décembre 2026. Suite des échanges visibles, heures UTC. Synthèse publiable. Les noms des lieux, données des prises, chemins privés et liens de livraison restent hors du dépôt.

- **11:10 · Assistant.** Livre la RC11 signée après validation des deux contrôles GitHub. Le lecteur permet d’examiner séparément les relevés qui ne disposent pas de correspondance directe.
- **17:30 · Propriétaire.** Corrige ce choix. Une pièce sélectionnée correspond à un seul espace. Il souhaite examiner toute sa reconstruction 3D dans un seul plan et ne veut pas avoir à choisir des divisions techniques.
- **Assistant.** Distingue la pièce de ses repères de caméra internes. Retrouve une prise supplémentaire en RC10, vérifie les interruptions de profondeur et examine comment conserver les raccords malgré ces interruptions.
- **17:47 · Propriétaire.** Signale de nouveaux documents dans le dossier habituel et demande de les intégrer à la suite du travail.
- **Assistant.** Vérifie la vidéo et le journal associés, enregistrés en RC10. Distingue les interruptions de profondeur de la continuité de la trajectoire. Les 13 repères créés pendant la prise peuvent partager la même origine dans la relecture partielle. Le modèle géométrique de toutes les visites antérieures demeure sur le téléphone.
- **Assistant.** Retire la sélection de subdivisions techniques. Relit toute la pièce, rapproche les indices de plusieurs vues et ajoute un placement manuel facultatif, local et révocable. Les légendes séparent les hauteurs observées des catégories probables. Compare le lecteur avec celui de la RC11 sur six scènes publiques. Les contrôles sur téléphone restent ouverts.
- **18:21 · Assistant.** Distingue les parcours alternés de deux parcours séparés dans le temps. En séparation temporelle, le premier assemblage récupère seulement deux scènes sur six. Une tentative de rapprochement à partir de profondeurs partielles donne deux positions erronées. L’estimation est reprise avec des images de contrôle indépendantes.
- **18:37 · Assistant.** Confirme le raccord de quatre parcours séparés sur six. Les deux erreurs restent en attente. Les scènes de référence ne permettent pas de conclure sur l’ensemble de la pièce réelle.
- **18:50 · Assistant.** Après correction d’une attente fragile dans un test de réponse tardive, les 22 vérifications Android passent. Le suivi livré reste inchangé.
- **18:55 · Assistant.** Relit 3 870 vues en un seul plan en répétant deux parcours publics. Ce test contrôle le nombre de vues et ne mesure aucune couverture du logement.
- **18:56 · Assistant.** Vérifie séparément les mises à jour depuis les RC10 et RC11 sur l’émulateur. Le profil de test et sa progression sont conservés. Le plan réel et la fidélité des volumes restent à examiner sur le téléphone. Voir [le rapport de la RC12](ESSAIS_RC12.md).

## Délai et densité des mesures après la RC12

15 décembre 2026. Horaires UTC de la conversation visible. Résumé public, sans données de visite ni lien de partage.

- **19:01 · Assistant.** Livre la RC12 sur le même lien privé après vérification des deux contrôles GitHub et de l’empreinte du paquet. Rappelle les limites des essais de rapprochement et des masquages.
- **22:05 · Propriétaire.** Observe une pièce clairsemée malgré de nombreux passages. Demande le temps par point, propose d’accélérer et de paralléliser les mesures, puis de retraiter la vidéo sur le serveur pour récupérer les observations brèves.
- **Assistant.** Retrouve la même prise en RC10, sans nouveau relevé du plan. Distingue la cadence des lots, les délais de calcul et les points effectivement placés. Constate les obstacles au traitement brut du film d’écran et étudie une seconde analyse à partir de la caméra avant incrustation et des expositions déjà mémorisées.
- **22:27 à 22:35 · Assistant.** Explique la différence entre le temps de calcul d’un lot et les périodes sans mesure, puis retrouve des détails dans les archives existantes. Essaie une seconde passe locale, une vérification par trois ou quatre vues et un budget adaptatif. Aucun envoi de prise au serveur.
- **22:36 à 22:44 · Assistant.** Intègre les premiers repères sans carte et vérifie leur triangulation. Constate sur un bureau public que le cadrage et les marques de désaccord gênent la lecture. Ajuste la caméra du plan et le rendu. Signale un échec du test de personne puis son passage isolé et dans les 25 essais Android. Sur le mur de contrôle, le second calcul alimente le plan alors que le premier est volontairement vide.
- **22:45 à 22:48 · Assistant.** Compare les mêmes parcours avec et sans limitation du calcul. Précise que les écarts importants diminuent en proportion et augmentent en valeur absolue. La validation de la densité et de la fluidité sur le téléphone reste ouverte.
- **22:50 à 22:55 · Assistant.** Explique le compromis sur les vues brèves, la relecture immédiate du plan et les limites de la capture d’écran pour reconstruire une scène distante. Vérifie le code [ad0a38c](https://github.com/goldaj/arpet/commit/ad0a38cf63d0b9b32d8d63f2de32be7f5d553fd4), la signature et la mise à jour privée de la RC12 vers la RC13 sur émulateur. La courbe de la prise et les illustrations restent hors du dépôt. Voir [les mesures, les choix et les limites](ESSAIS_RC13.md). La publication et la réception physique sont à vérifier séparément.
- **22:56 à 22:57 · Assistant.** Signale les blocages de services de l’émulateur lors du contrôle de mise à jour. Distingue les incidents système de la réussite des tests applicatifs.

## 2026-12-26 — Comparer les diagnostics hors ligne d’AR Pet

Date de séance, heures individuelles non disponibles. Résumés limités à ce dépôt, hors échanges privés, identifiants et sorties brutes.

- **Utilisateur** (résumé) — Vérifier l’existant, avancer dépôt par dépôt, tester la parité et documenter la reprise. Étendre ensuite la passe et fusionner les intégrations contrôlées.
- **Assistant** (résumé) — Quatre comparaisons synthétiques couvrent les métadonnées APK, le délai, les mesures optiques et les scores binaires. Différence de représentation de l’AUC indéfinie conservée. [Protocole, limites et retour arrière](../PROJECT_TOOLKIT.md).

## 27 décembre 2026 · Licence du projet

Résumé des échanges disponibles sur la licence de ce dépôt. Heures individuelles indisponibles. Les informations privées et les échanges hors sujet sont exclus.

- **Utilisateur** — Demande une licence très permissive pour partager ses créations et évoque MIT.
- **Assistant** — Compare MIT et 0BSD et précise la différence sur la conservation des mentions.
- **Utilisateur** — Retient MIT avec conservation du copyright et de la licence.
- **Assistant** — Ajoute la licence et précise dans le README la portée de l’autorisation et les droits des tiers.
