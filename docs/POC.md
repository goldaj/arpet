# AR Pet — Cadrage du premier POC

Date de référence : 9 décembre 2026.

**Statut : orientations du propriétaire à cette date, révisables.** Ce document délimite la première preuve de concept, non la vision finale, ni le périmètre garanti d'une première version distribuée. Aucune technologie sélectionnée, aucun développement autorisé ou commencé par ce cadrage. Les orientations pourront évoluer ; toute nouvelle décision devra être datée et historisée. La [conception produit](CONCEPTION.md) conserve les objectifs de long terme.

## 1. Objectif

Démontrer la crédibilité de la présence d'un animal virtuel 3D dans le monde réel, la fluidité de ses animations et de ses déplacements, et sa capacité à accompagner naturellement son propriétaire pendant la marche. Le POC se concentre sur la sensation de présence et la continuité spatiale, plutôt que sur l'intelligence, les interactions ou la dimension sociale.

## 2. Réponses au questionnaire

| ID | Sujet | Orientation actuelle du propriétaire |
| --- | --- | --- |
| POC-Q01 | Objectifs | Fluidité des animations et des déplacements ; capacité de l'animal à accompagner son propriétaire en marchant ; crédibilité de sa présence dans le monde réel. |
| POC-Q02 | Contenu animalier | Un seul animal avec un modèle 3D de grande qualité. Espèce et direction artistique non définies. |
| POC-Q03 | Animations | Marcher et courir ; respirer et cligner des yeux ; s'asseoir et se coucher. |
| POC-Q04 | Lieux | Intérieur et extérieur. |
| POC-Q05 | Ancrage | Positionnement AR local et géolocalisation GPS. |
| POC-Q06 | Déplacement | Se promener librement autour du propriétaire dans un rayon limité. Rayon exact non défini. |
| POC-Q07 | Compréhension physique | Détection du sol uniquement. |
| POC-Q08 | Autres éléments du monde réel | Aucun pour le POC. |
| POC-Q09 | Comportement | Animations aléatoires prédéfinies. |
| POC-Q10 | Interactions | Aucune ; observer uniquement. |
| POC-Q11 | Sauvegarde | Aucune ; réinitialisation à chaque lancement. |
| POC-Q12 | Arrière-plan | Fonctionner également lorsqu'une autre application est utilisée. Comportement attendu en arrière-plan à préciser ; faisabilité non démontrée. |
| POC-Q13 | Multijoueur | Aucun ; POC entièrement solo. |
| POC-Q14 | Connectivité | Une connexion Internet peut être obligatoire, quelle que soit sa nature (Wi-Fi, réseau mobile 4G/5G ou autre). Ne pas limiter le POC à un réseau Wi-Fi local. Le hors-ligne n'est pas exigé. Le besoin effectif d'Internet, le comportement en cas de perte et de changement de réseau restent à déterminer. |
| POC-Q15 | Interface | Uniquement la caméra et l'animal. |
| POC-Q16 | Validation matérielle | Uniquement le téléphone Android du propriétaire. La compatibilité de cet appareil reste à vérifier ; aucune obligation de prise en charge d'autres modèles pour ce POC. |
| POC-Q17 | Réussite | Impression de présence réelle ; animations naturelles ; accompagnement pendant une promenade de dix minutes ; stabilité du positionnement lors des mouvements de caméra ; fluidité et stabilité de l'application. |

## 3. Limites du POC par rapport à la vision finale

| Dimension | POC | Vision cible / statut |
| --- | --- | --- |
| Animal | Un seul modèle de grande qualité | Espèces, direction artistique, nombre d'animaux possédés à arbitrer. |
| Comportement | Animations prédéfinies et déplacement de proximité | Personnalité évolutive, apprentissage et affection envisagés dans le produit final. |
| Interactions | Aucune | Voix, ordres, jeux et caresses retenus à date pour la vision produit. |
| Monde physique | Sol uniquement | Obstacles, relief, escaliers, météo, jour/nuit, végétation, eau, personnes et animaux réels relèvent de la vision plus large. |
| Social | Solo | Visibilité partagée avec consentement, rencontres, jeux, amitiés et activités communes restent dans la vision finale. |
| Sauvegarde | Aucune entre lancements | Persistance des apprentissages et relations à préciser dans le produit final. |
| Présence | Arrière-plan souhaité, fonctionnement à cadrer | Accompagnement en arrière-plan et présence partagée envisagés à terme. |
| Plateformes | Téléphone Android du propriétaire seulement | Android prioritaire ; autres smartphones et équipements AR à envisager ultérieurement. |
| Interface | Caméra et animal | Interface et fonctionnalités complémentaires à définir. |

Les fonctionnalités hors périmètre du POC ne sont pas abandonnées pour le produit final. L'économie, la collection et la personnalisation ne sont pas des objectifs de cette preuve de concept ; leurs modalités restent ouvertes pour le produit.

## 4. Analyse de cohérence et points de vigilance

Aucune contradiction insoluble relevée. Les points ci-dessous ne sont pas des décisions supplémentaires ; ils devront être instruits avant de figer un périmètre de réalisation.

| ID | Sujet | Tension / question |
| --- | --- | --- |
| POC-A01 | Arrière-plan et observation solo | Sans multijoueur ni interface visible, l'intérêt de l'arrière-plan réside potentiellement dans la continuité du déplacement et de l'état lors du retour au premier plan. Est-ce bien le comportement attendu ? Aucun maintien de la caméra en arrière-plan, suivi permanent ou fonctionnement après arrêt forcé n'est présumé. Préciser le comportement pendant l'absence de vue, écran éteint, suspension ou arrêt du processus, ainsi que les permissions et la consommation. |
| POC-A02 | Réinitialisation et arrière-plan | Ne pas confondre reprise d'une session encore active et nouveau lancement après fermeture effective. La réinitialisation à chaque lancement est retenue ; le traitement des reprises et interruptions système reste à définir. |
| POC-A03 | Sol uniquement et crédibilité | Sans détection de murs et obstacles, l'animal risque de traverser des objets réels ou de rester visible devant un obstacle. Ne pas ajouter implicitement des fonctionnalités de collision ou d'occlusion avancées ; décider du niveau d'illusion acceptable et du comportement quand le sol n'est pas détecté. |
| POC-A04 | Intérieur, extérieur et ancrage | Le GPS peut être imprécis ou indisponible en intérieur ; un repère AR local peut être instable ou perdu. La combinaison des deux ne garantit pas une position précise ou persistante. Déterminer le rôle de chaque repère et les critères de continuité lors de pertes de suivi et des transitions intérieur/extérieur. |
| POC-A05 | Animations aléatoires et déplacement | Des animations déclenchées sans coordination peuvent produire des glissements au sol, des transitions abruptes ou un animal assis qui se déplace. Le caractère prédéfini des animations reste acquis ; la cohérence entre locomotion, vitesse et posture doit être évaluée. La logique exacte de sélection et les règles de suivi restent ouvertes. |
| POC-A06 | Internet et mobilité | La connexion peut être obligatoire quel que soit le réseau disponible. Ne pas imposer de Wi-Fi local. Définir les dépendances éventuelles, les conséquences de la perte de connexion et le changement de réseau sans présumer d'un serveur ou d'une architecture. |
| POC-A07 | Qualité 3D, appareil et performance | La qualité visuelle souhaitée doit rester compatible avec la fluidité sur le téléphone cible. Vérifier la compatibilité AR de l'appareil avant tout choix ; ne présumer ni ses capacités, ni un moteur, ni un modèle précis, ni des performances chiffrées. |
| POC-A08 | Interface minimale et permissions | Les dialogues système de permission, messages indispensables d'erreur ou de perte de suivi, et modalités de gestion de l'arrière-plan restent à cadrer. Ne pas transformer le POC en application complète. |

## 5. Critères de réussite et validation

Les cinq critères suivants sont ceux sélectionnés par le propriétaire dans POC-Q17. Les modalités proposées servent à préparer une future recette, sans définir de nouveaux seuils obligatoires.

| ID | Critère retenu | Proposition de vérification / précision ouverte |
| --- | --- | --- |
| POC-V01 | L'animal donne réellement l'impression d'être présent. | Évaluation visuelle en intérieur et extérieur : contact au sol, taille et déplacement crédibles ; niveau acceptable d'occlusion et de traversée d'obstacles à préciser. |
| POC-V02 | Ses animations paraissent naturelles. | Observer marche, course, respiration, clignement, assise, coucher et transitions ; cohérence du déplacement avec la pose, absence de glissement gênant. |
| POC-V03 | Il accompagne correctement le propriétaire pendant une promenade de 10 minutes. | Essai sur le téléphone cible ; observer le suivi, le rayon de déplacement et les reprises, sans imposer de distance ou trajet supplémentaire non validé. |
| POC-V04 | Le positionnement reste stable lorsque la caméra bouge. | Bouger et tourner le téléphone, revenir vers l'animal ; évaluer dérive, sauts de position et perte de suivi. Seuils et conditions de test à définir. |
| POC-V05 | L'application reste fluide et stable. | Observer la fluidité et les interruptions durant la recette ; aucun FPS minimal, budget de latence ou taux d'échec chiffré n'est encore validé. |

Contrôles complémentaires de conformité au périmètre à détailler : reprise depuis l'arrière-plan, réinitialisation lors d'un nouveau lancement, usage via Wi-Fi ou réseau mobile (et autres connexions Internet appropriées), utilisation en intérieur et extérieur. Ils découlent du périmètre et ne remplacent pas les cinq critères retenus. La consommation de batterie est un point de faisabilité, pas un critère de réussite chiffré adopté.

## 6. Questions encore ouvertes

- Espèce, direction artistique, provenance et critères de qualité du modèle 3D unique.
- Compatibilité du téléphone cible et limites de suivi AR ; rôle exact du GPS en intérieur et extérieur.
- Rayon de promenade, vitesses, rattrapage, sélection et durée des comportements, transitions, perte du suivi, absence de sol.
- Sémantique du fonctionnement en arrière-plan, distinction entre session en cours et nouveau lancement.
- Besoin réel de connexion Internet et gestion des interruptions ou changements de réseau.
- Niveau acceptable de crédibilité en l'absence de détection d'obstacles ; mesures, seuils et protocole de recette détaillés.
- Choix technologiques, architecture, acquisition des ressources et coûts : à étudier ultérieurement, sans les décider ici.

## 6 bis. Backlog de réalisation

La [backlog priorisée](BACKLOG.md) décline le cadrage en éléments de travail, critères d'acceptation proposés, dépendances, jalons, risques et recette. Elle est évolutive et ne modifie pas les décisions de ce document. Son établissement n'autorise ni choix technologique ni démarrage du développement.

## 7. Journal

| Date | Événement | Statut |
| --- | --- | --- |
| 2026-12-09 | Questionnaire de cadrage du premier POC : 17 réponses consignées. | Orientations actuelles révisables. |
| 2026-12-09 | Précision POC-Q14 : Internet peut être fourni par le réseau mobile, le Wi-Fi ou toute autre connexion appropriée ; aucune dépendance exclusive au Wi-Fi local. | Précision du propriétaire, révisable. |
| 2026-12-09 | Analyse de cohérence, limites et propositions de recette documentées. | Pistes à instruire, non arbitrées. |

Aucun développement, prototype, test sur appareil ou choix de technologie n'a été réalisé dans le cadre de cette mise à jour.
