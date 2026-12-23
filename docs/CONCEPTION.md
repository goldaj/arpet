# AR Pet — conception fonctionnelle

> **12 décembre 2026** · Le [cadrage V1](VERSION_1.md) devient la référence de réalisation. Ce document conserve les décisions et limites antérieures.

Dernière mise à jour : 9 décembre 2026.

## 1. Origine et décisions acquises

Idée du 8 décembre 2026, issue des anciennes références Notepad N-0011 et B-0031. Le 9 décembre, le propriétaire décide de démarrer la conception sur le dépôt autonome `goldaj/arpet`. Le texte qui suit restitue l'intégralité du besoin utile en reformulation, sans republier mot pour mot une conversation privée dans ce dépôt public.

- Une application dédiée affiche le monde réel par la caméra du téléphone, avec un animal virtuel 3D animé en surimpression AR.
- L'animal est lié à la position GPS du téléphone de son propriétaire ; il peut se déplacer autour de cette position, se promener, suivre son propriétaire, s'asseoir, se gratter et effectuer d'autres comportements animaliers.
- Le mode partagé envisage de voir également les animaux d'autres utilisateurs présents à proximité, y compris si leur application est allumée en tâche de fond, sous réserve de faisabilité et d'autorisation.
- Un second mode AR s'adresse aux équipements dédiés, avec une expérience adaptée à ces supports.

Ces éléments définissent la vision, non une promesse de faisabilité ou de fonctionnalités déjà implémentées.

## 2. Promesse d'expérience

Orientation actuelle du 9 décembre : des animaux numériques qui cohabitent dans le monde réel, plutôt qu'un compagnon isolé dans son écran. Par exemple, deux utilisateurs se croisent dans un parc ; chacun peut envisager d'observer le compagnon de l'autre lorsque le partage est activé, et les animaux peuvent spontanément interagir. Le principe des rencontres et des interactions spontanées est retenu à date (Q01, Q13, Q14) ; les modalités et la faisabilité restent ouvertes.

## 3. Cadrage fonctionnel — photographie du 9 décembre 2026

**Statut : orientations actuelles du propriétaire, validées à cette date mais révisables.** Les réponses au questionnaire ne sont ni des exigences immuables, ni un engagement de livraison. Elles peuvent évoluer au fil de la conception, des essais et des nouvelles décisions. Les questions non tranchées restent ouvertes ; une option non sélectionnée n'est pas nécessairement exclue définitivement. En cas de changement, dater la nouvelle décision, mettre à jour l'état courant et conserver la trace de l'ancienne orientation dans le journal.

### Réponses au questionnaire

| ID | Domaine | Orientation actuelle / réponse du propriétaire | Statut |
| --- | --- | --- | --- |
| Q01 | Vocation | Un véritable compagnon virtuel et une expérience sociale entre propriétaires. | Retenu à date |
| Q02 | Types d'animaux (AP-F01) | À déterminer plus tard. | Ouvert |
| Q03 | Direction artistique | À déterminer plus tard. | Ouvert |
| Q04 | Nombre de compagnons possédés ou actifs | À déterminer plus tard. | Ouvert |
| Q05 | Personnalité (AP-F02) | Personnalité évoluant selon son vécu. | Retenu à date |
| Q06 | Autonomie (AP-F03) | Le compagnon vit naturellement autour de son propriétaire. | Retenu à date |
| Q07 | Interactions (AP-F05) | Lui parler vocalement, lui donner des ordres, jouer avec lui, le caresser et le toucher. | Retenu à date |
| Q08 | Progression (AP-F04) | Apprendre de nouveaux comportements et développer son affection pour son propriétaire. | Retenu à date |
| Q09 | Entretien | Aucune obligation ; le compagnon vit très bien seul. | Retenu à date |
| Q10 | Déplacements | Se promène librement dans un rayon limité autour de son propriétaire. | Retenu à date |
| Q11 | Présence en arrière-plan | Accompagne son propriétaire lorsque l'application fonctionne en arrière-plan. | Retenu à date ; faisabilité à instruire |
| Q12 | Réactions au monde réel (AP-F09) | Sol, relief et escaliers ; murs et obstacles physiques ; météo réelle ; heure réelle et cycle jour/nuit ; végétation et étendues d'eau ; personnes et animaux réels. | Retenu à date ; faisabilité à instruire |
| Q13 | Visibilité | Tous les utilisateurs à proximité lorsque le partage est activé. | Retenu à date |
| Q14 | Relations sociales (AP-F06) | Se saluer et interagir spontanément, jouer ensemble, développer une amitié persistante et participer à des activités communes. | Retenu à date |
| Q15 | Fonctionnalités complémentaires | À déterminer plus tard. | Ouvert |
| Q16 | Modèle économique (AP-F08) | À déterminer plus tard. | Ouvert |
| Q17 | Plateforme initiale | Android uniquement dans un premier temps. | Retenu à date |
| Q18 | Ambition de la première version | Un compagnon 3D autonome et crédible. | Retenu à date |

### Lecture produit (synthèse, non décision supplémentaire)

Le cœur d'AR Pet associe présence naturelle, attachement progressif et cohabitation sociale dans le monde réel. L'entretien obligatoire, les sanctions liées à l'absence et les contraintes de connexion quotidienne ne correspondent pas à l'orientation actuelle Q09. La progression positive peut enrichir l'attachement sans transformer celui-ci en obligation. La première version vise la crédibilité du compagnon sur Android ; la vision complète est plus large que cette première version.

### Questions résiduelles et arbitrages à instruire

Les cinq réponses explicitement reportées (Q02, Q03, Q04, Q15, Q16) sont conservées sans hypothèse imposée. Les questions initiales AP-F01 à AP-F09 restent traçables ; leurs parties déjà répondues figurent dans le tableau ci-dessus. Les précisions suivantes restent ouvertes :

- **AP-F02 / AP-F04 — personnalité et apprentissage :** quels traits et vécus influencent l'animal, quelles manifestations visibles, quels comportements appris, quelles règles d'affection, et que se passe-t-il pendant une longue absence ? Croissance physique, transformations et autres compétences non retenues dans le cadrage actuel ne sont pas définitivement exclues.
- **AP-F03 / AP-F07 — autonomie et persistance :** que fait-il lorsqu'il n'est pas regardé, lorsque le système suspend ou arrête l'application, lorsqu'il est hors ligne ? Peut-il rester seul à un endroit sans son propriétaire ? Le fonctionnement hors connexion ou après fermeture forcée n'est pas décidé.
- **AP-F05 — interactions :** quelles commandes vocales, gestes, jeux et réactions ? L'interprétation de la voix, les réponses éventuelles de l'animal, la nécessité d'un écran actif, l'alimentation et les autres interactions non sélectionnées restent à arbitrer.
- **AP-F06 — social :** distance de visibilité, conditions de rencontre, identification et consentement, mémoire des amitiés, déclenchement et durée des interactions entre animaux ; modalités des activités communes.
- **AP-F08 — économie et contenu :** gratuité, achats, collection, personnalisation et fonctionnalités complémentaires restent ouverts.
- **AP-F09 — environnement :** définir le niveau de réalisme et les comportements pour chaque élément retenu ; aucune promesse de reconnaissance universelle.
- **Déplacements et crédibilité :** rayon exact, règles de suivi et de rattrapage, obstacles, téléportation éventuelle, continuité de la position et des animations.
- **Première version :** critères observables d'un compagnon autonome et crédible, choix minimal d'un animal, niveau d'interactions et d'environnement, présence éventuelle du mode social et de l'arrière-plan dans cette version. Q18 fixe une ambition, pas un périmètre détaillé.

### Analyse de cohérence et points de vigilance

Aucune contradiction fonctionnelle insoluble identifiée entre les réponses. Les tensions suivantes sont à arbitrer ; les solutions évoquées sont des pistes, non des décisions du propriétaire.

| Sujet | Tension ou ambiguïté | Piste à discuter |
| --- | --- | --- |
| Affection et absence (Q05, Q08, Q09) | L'évolution par le vécu et l'affection ne doit pas rendre les visites obligatoires. | Progression positive lors des interactions, sans sanction liée à l'absence ; règles précises à définir. |
| Vision sociale et première version (Q01, Q14, Q18) | La vision comporte un monde partagé mais la première version privilégie la crédibilité d'un seul compagnon. | Distinguer objectifs de première version et vision cible ; décider explicitement si une première brique sociale est nécessaire au lancement. |
| Arrière-plan et fermeture (Q11) | Une application en arrière-plan n'est pas une application complètement arrêtée ; la présence continue n'est pas garantie par l'OS. | Préciser les états de présence et leurs effets pour le propriétaire et les autres utilisateurs. Étudier permissions, batterie et interruptions Android. |
| GPS et réalisme physique (Q10, Q12) | Le GPS seul ne fournit pas la géométrie des obstacles ni une localisation suffisamment fine pour tous les comportements souhaités. | Étudier le rôle respectif de la position géographique, du repère AR local et des informations d'environnement ; définir des comportements dégradés. |
| Monde partagé et confidentialité (Q13, Q14) | Un animal visible près de son propriétaire peut révéler sa localisation et permettre un suivi non souhaité. | Prévoir un partage contrôlable et révocable, limiter les informations révélées et déterminer les règles des rencontres et des amitiés persistantes. |
| Autonomie et ordres (Q05–Q08) | Un compagnon doté de personnalité n'est pas nécessairement un exécutant systématique ; la manière dont il répond aux ordres reste inconnue. | Définir comment tempérament, apprentissage et contexte modulent ses réactions. |
| Ambition environnementale et crédibilité (Q12, Q18) | Tous les types de réactions au monde réel représentent un objectif étendu ; le niveau de réalisme requis pour une première version n'est pas fixé. | Définir les réactions indispensables et les critères de réussite avant de détailler le périmètre. |

## 4. Questions de faisabilité à instruire ultérieurement

| ID | Sujet | Question |
| --- | --- | --- |
| AP-T01 | Ancrage spatial | Comment concilier imprécision GPS et placement visuel crédible, en intérieur et extérieur, avec occlusions et changements de contexte ? Comment partager un repère spatial cohérent entre appareils ? |
| AP-T02 | Architecture | Quelle architecture 3D/AR, quel système d'animations et quels mécanismes de synchronisation entre utilisateurs ? |
| AP-T03 | Confidentialité et consentement | Comment contrôler le partage de position, la visibilité des animaux d'autrui et le consentement, prévenir les risques de traçage, permettre la désactivation ? |
| AP-T04 | Arrière-plan | Quelles limitations Android et iOS concernant localisation, permissions, activité en arrière-plan, batterie et présence ? |
| AP-T05 | Matériel AR | Quels appareils de réalité augmentée dédiés seront compatibles au moment de la réalisation ? Quelle expérience adaptée ? |
| AP-T06 | Exploitation | Quels coûts, besoins de connectivité et contraintes de compatibilité pour l'expérience solo et partagée ? |

Aucun moteur, serveur, fournisseur, méthode de géolocalisation ou architecture technique n'a été choisi. Les comportements sociaux et la présence en arrière-plan ne sont pas démontrés.

## 4 bis. Premier POC

Le [cadrage du premier POC](POC.md) consigne les 17 orientations du propriétaire au 9 décembre 2026, ainsi que la précision sur la connectivité : Internet peut être obligatoire via réseau mobile, Wi-Fi ou autre connexion appropriée. Arbitrage ultérieur du 9 décembre : le POC fonctionne uniquement au premier plan, sur Google Pixel 8a prévu ; développements autorisés avant réception, validation physique différée. L'arrière-plan de Q11 reste dans la vision cible. Pour ce seul POC, le propriétaire a retenu la maquette de boule de poils noire minimaliste en réaliste doux, sans appendices, de diamètre nominal 48 cm au repos, rayon de promenade 2 m et quatre comportements prédéfinis (attente, promenade, rattrapage, repos). Le [brief artistique](DIRECTION_ARTISTIQUE_POC.md) et le [contrat fonctionnel](POC.md#2-bis-dimensions-et-comportement-du-compagnon--ap-poc-004) détaillent les décisions ; elles ne fixent pas les espèces, le style ou les comportements du produit final. Le compagnon du POC est une boule de poils noire minimaliste en réaliste doux, sans appendices, diamètre nominal 48 cm, rebonds, rayon 2 m, quatre comportements prédéfinis. Voir le [brief](DIRECTION_ARTISTIQUE_POC.md) et le [contrat de déplacement](POC.md#2-bis-dimensions-et-comportement-du-compagnon--ap-poc-004). Les limites de ce POC ne modifient pas la vision cible et ne valent pas abandon des fonctionnalités différées. Les arbitrages de réalisation, les seuils de validation et la faisabilité restent ouverts.

## 5. Journal des décisions

| Date | Décision | Statut |
| --- | --- | --- |
| 2026-12-08 | Idée du compagnon 3D géolocalisé, mode caméra mobile, présence partagée et mode AR dédié. | Vision initiale exprimée par le propriétaire |
| 2026-12-09 | Lancement du projet autonome et centralisation de la documentation ; retrait des entrées actives de Notepad demandé. | Validé par le propriétaire |
| 2026-12-09 | Propositions AP-F01 à AP-F09 et questions AP-T01 à AP-T06 consignées. | État initial, avant questionnaire |
| 2026-12-09 | Questionnaire Q01 à Q18 : 13 orientations retenues à date et 5 réponses reportées ; Android seul en priorité, première version axée sur un compagnon 3D autonome et crédible. | Cadrage courant révisable ; aucune technologie ni implémentation validée |
| 2026-12-09 | Le propriétaire précise que ses réponses reflètent ses préférences du jour et peuvent évoluer dans le temps. | Règle de gestion du cadrage : versionner les changements et ne pas figer les réponses |
| 2026-12-09 | Questionnaire du premier POC : 17 orientations révisables, dont la précision de connectivité (Wi-Fi, réseau mobile ou autre). | Périmètre de preuve de concept documenté séparément ; aucune technologie ni réalisation engagée. |
| 2026-12-09 | POC : Pixel 8a prévu, développement autorisé avant réception, premier plan uniquement. | Décisions POC révisables ; vision cible inchangée. |
| 2026-12-09 | POC : maquette noire minimaliste en réaliste doux, diamètre 24 cm, rayon 3 m et règles comportementales validées. | Décisions POC révisables ; choix techniques et recette détaillée encore ouverts. |
| 2026-12-09 | POC : maquette approuvée ; taille du compagnon doublée à 24 cm, rayon 3 m inchangé ; règles de comportement et seuils de suivi validés. | Décisions POC révisables ; vision cible inchangée. |

## 6. Méthode de collaboration

Discuter d'abord de la vision et des choix fonctionnels, consigner les orientations explicites avec leur date et leur statut révisable, conserver les idées non validées à l'état de questions ou d'hypothèses. Une décision ultérieure du propriétaire peut modifier toute réponse au questionnaire ; mettre à jour le cadrage courant et tracer l'évolution sans effacer l'historique. Définir les priorités et les critères d'acceptation lorsque le périmètre est décidé. Ne pas engager un prototype ou une implémentation sans demande du propriétaire.

Révision POC du 9 décembre 2026 : diamètre doublé de 24 à 48 cm après validation Lite V1. À ce stade, vision produit et rayon inchangés ; rayon réduit ensuite à 2 m en V3.
