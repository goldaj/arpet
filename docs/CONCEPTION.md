# AR Pet — conception fonctionnelle

Dernière mise à jour : 9 décembre 2026.

## 1. Origine et décisions acquises

Idée du 8 décembre 2026, issue des anciennes références Notepad N-0011 et B-0031. Le 9 décembre, le propriétaire décide de démarrer la conception sur le dépôt autonome `goldaj/arpet`. Le texte qui suit restitue l'intégralité du besoin utile en reformulation, sans republier mot pour mot une conversation privée dans ce dépôt public.

- Une application dédiée affiche le monde réel par la caméra du téléphone, avec un animal virtuel 3D animé en surimpression AR.
- L'animal est lié à la position GPS du téléphone de son propriétaire ; il peut se déplacer autour de cette position, se promener, suivre son propriétaire, s'asseoir, se gratter et effectuer d'autres comportements animaliers.
- Le mode partagé envisage de voir également les animaux d'autres utilisateurs présents à proximité, y compris si leur application est allumée en tâche de fond, sous réserve de faisabilité et d'autorisation.
- Un second mode AR s'adresse aux équipements dédiés, avec une expérience adaptée à ces supports.

Ces éléments définissent la vision, non une promesse de faisabilité ou de fonctionnalités déjà implémentées.

## 2. Promesse d'expérience

Piste formulée lors de la discussion du 9 décembre : des animaux numériques qui cohabitent dans le monde réel, plutôt qu'un simple Tamagotchi limité à son écran. Par exemple, deux utilisateurs se croisent dans un parc ; chacun pourrait observer le compagnon de l'autre et les deux animaux pourraient spontanément interagir. La rencontre et les interactions spontanées constituent des propositions à discuter, non des décisions validées.

## 3. Questions fonctionnelles à traiter ensemble

Toutes les questions suivantes sont ouvertes. Aucune option n'a été validée à ce stade.

| ID | Domaine | Question |
| --- | --- | --- |
| AP-F01 | Animaux | Espèces réelles, fantastiques ou les deux ? |
| AP-F02 | Personnalité | Chaque animal possède-t-il son propre caractère ? Quelles différences sont perceptibles ? |
| AP-F03 | Autonomie | Que fait-il quand son propriétaire ne le regarde pas ? |
| AP-F04 | Progression | Grandit-il, apprend-il, évolue-t-il ? |
| AP-F05 | Interaction | Peut-on le caresser, le nourrir, jouer avec lui, communiquer avec lui ? |
| AP-F06 | Social | Comment deux animaux se rencontrent-ils ? Peuvent-ils interagir spontanément ? |
| AP-F07 | Persistance | L'animal peut-il rester quelque part sans son propriétaire ? |
| AP-F08 | Économie | Jeu gratuit, collection, personnalisation ? Quel modèle éventuel, sans présupposer de monétisation ? |
| AP-F09 | Monde réel | L'animal réagit-il à la météo, au terrain, aux obstacles ? |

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

## 5. Journal des décisions

| Date | Décision | Statut |
| --- | --- | --- |
| 2026-12-08 | Idée du compagnon 3D géolocalisé, mode caméra mobile, présence partagée et mode AR dédié. | Vision initiale exprimée par le propriétaire |
| 2026-12-09 | Lancement du projet autonome et centralisation de la documentation ; retrait des entrées actives de Notepad demandé. | Validé par le propriétaire |
| 2026-12-09 | Propositions AP-F01 à AP-F09 et questions AP-T01 à AP-T06 consignées. | Ouvertes, à arbitrer |

## 6. Méthode de collaboration

Discuter d'abord de la vision et des choix fonctionnels, consigner les décisions explicites avec leur date et conserver les idées non validées à l'état de questions ou d'hypothèses. Définir les priorités et les critères d'acceptation lorsque le périmètre est décidé. Ne pas engager un prototype ou une implémentation sans demande du propriétaire.
