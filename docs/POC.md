# AR Pet — Cadrage du premier POC

Date de référence : 9 décembre 2026.

**Statut : orientations du propriétaire à cette date, révisables.** Ce document délimite la première preuve de concept, non la vision finale, ni le périmètre garanti d'une première version distribuée. Le propriétaire autorise désormais les développements du POC avant réception du Pixel 8a ; les arbitrages techniques et fonctionnels ouverts restent à traiter. Aucun développement ni choix technique n'est déclaré réalisé. Les orientations pourront évoluer ; toute nouvelle décision devra être datée et historisée. La [conception produit](CONCEPTION.md) conserve les objectifs de long terme.

## 1. Objectif

Démontrer la crédibilité de la présence d'un animal virtuel 3D dans le monde réel, la fluidité de ses animations et de ses déplacements, et sa capacité à accompagner naturellement son propriétaire pendant la marche. Le POC se concentre sur la sensation de présence et la continuité spatiale, plutôt que sur l'intelligence, les interactions ou la dimension sociale.

## 2. Réponses au questionnaire

| ID | Sujet | Orientation actuelle du propriétaire |
| --- | --- | --- |
| POC-Q01 | Objectifs | Fluidité des animations et des déplacements ; capacité de l'animal à accompagner son propriétaire en marchant ; crédibilité de sa présence dans le monde réel. |
| POC-Q02 | Contenu animalier | Un seul animal 3D de grande qualité : boule de poils fictive, sans pieds, oreilles ni queue, se déplaçant par rebonds. Création originale inspirée des Noiraudes : maquette noire/anthracite, minimaliste, 3D réaliste doux, pelage visible et deux grands yeux. [Brief artistique approuvé](DIRECTION_ARTISTIQUE_POC.md) ; paramètres détaillés à préciser. |
| POC-Q03 | Animations | Déplacement par rebonds (remplace marche/course). Rebonds normaux et rapides, respiration, clignement, tassement et aplatissement au repos : intentions retenues avec la maquette, paramètres précis à définir dans le [brief](DIRECTION_ARTISTIQUE_POC.md). |
| POC-Q04 | Lieux | Intérieur et extérieur. |
| POC-Q05 | Ancrage | Positionnement AR local et géolocalisation GPS. |
| POC-Q06 | Déplacement | Se promène librement autour du propriétaire dans un rayon horizontal de 3 m (orientation du 9 décembre 2026). Centre : position physique du propriétaire, indépendamment de l'orientation de la caméra. Règles détaillées et tolérances de suivi à arbitrer. |
| POC-Q07 | Compréhension physique | Détection du sol uniquement. |
| POC-Q08 | Autres éléments du monde réel | Aucun pour le POC. |
| POC-Q09 | Comportement | Animations aléatoires prédéfinies. |
| POC-Q10 | Interactions | Aucune ; observer uniquement. |
| POC-Q11 | Sauvegarde | Aucune ; réinitialisation à chaque lancement. |
| POC-Q12 | Cycle de vie | **Premier plan uniquement** : l'application fonctionne lorsqu'elle est ouverte et utilisée. Aucun accompagnement, suivi GPS, caméra, rendu ou simulation exigé en arrière-plan. Le changement d'application doit permettre une suspension sûre et une reprise propre ; politique exacte de conservation de l'état à arbitrer. Ancienne orientation arrière-plan reportée à la vision finale. |
| POC-Q13 | Multijoueur | Aucun ; POC entièrement solo. |
| POC-Q14 | Connectivité | Une connexion Internet peut être obligatoire, quelle que soit sa nature (Wi-Fi, réseau mobile 4G/5G ou autre). Ne pas limiter le POC à un réseau Wi-Fi local. Le hors-ligne n'est pas exigé. Le besoin effectif d'Internet, le comportement en cas de perte et de changement de réseau restent à déterminer. |
| POC-Q15 | Interface | Uniquement la caméra et l'animal. |
| POC-Q16 | Validation matérielle | Google Pixel 8a, téléphone prévu par le propriétaire. Certification ARCore/Depth API documentée ; aucun exemplaire reçu ni testé. Développements autorisés avant réception, recette réelle différée. |
| POC-Q17 | Réussite | Impression de présence réelle ; animations naturelles ; accompagnement pendant une promenade de dix minutes ; stabilité du positionnement lors des mouvements de caméra ; fluidité et stabilité de l'application. |

## 2 bis. Dimensions et comportement du compagnon — AP-POC-004

**Orientations exprimées par le propriétaire le 9 décembre 2026 :** boule de poils dont la hauteur au repos arrive approximativement à la cheville d'un adulte de 1,80 m ; rayon de promenade de 3 m ; comportement très simple. Diamètre de 12 cm, pelage compris, proposé comme valeur initiale, non encore arbitré. Le rayon représente une zone de déplacement autour de la position physique du propriétaire, et non autour du centre de l'image.

### Proposition fonctionnelle à valider

Quatre comportements prédéfinis suffisent ; aucune IA, personnalité, mémoire, interaction ou recherche de chemin complexe requise.

| État | Comportement proposé |
| --- | --- |
| Observation / attente | Reste au sol quelques secondes, respire, cligne des yeux et peut tourner son regard vers le propriétaire. |
| Promenade | Choisit une destination locale aléatoire sur le sol détecté, à distance raisonnable du propriétaire, puis avance par petits rebonds. |
| Rattrapage | Lorsque le propriétaire s'éloigne ou que la créature approche de la limite, interrompt l'attente ou le repos, s'oriente vers une cible proche du propriétaire et utilise des rebonds rapides. Revient ensuite au comportement normal. |
| Repos | Parfois, se tasse ou s'aplatit lorsqu'il n'est pas nécessaire de suivre le propriétaire ; reprend ses déplacements automatiquement. |

Paramètres de départ proposés, modifiables : zone préférentielle de 0,7 à 2 m ; rattrapage dès 2,5 m ; retour au régime normal vers 1,5 m ; pauses variables de quelques secondes ; deux vitesses de rebond, lente et rapide. Le rayon cible de 3 m est une limite de planification : le déplacement du propriétaire ou une perte de suivi peut temporairement provoquer un dépassement ; le compagnon revient dès que le suivi et le sol sont fiables, sans téléportation visible. Ne pas traiter la rotation du téléphone comme un déplacement du propriétaire. Ne pas exiger d'évitement de murs/objets, hors périmètre. En cas de sol ou suivi indisponible, suspendre les déplacements et envisager de masquer temporairement la créature, puis la replacer proprement après récupération ; stratégie précise à valider. Tout fonctionne uniquement au premier plan.

Les six animations retenues dans le brief artistique restent utilisées par ces quatre états. La respiration et le clignement peuvent se superposer aux états compatibles. Le rattrapage est prioritaire sur la promenade et le repos. Les valeurs et transitions sont des propositions PO, pas des décisions acquises. Aucun développement ni validation matérielle réalisé ici.

## 3. Limites du POC par rapport à la vision finale

| Dimension | POC | Vision cible / statut |
| --- | --- | --- |
| Animal | Un seul modèle de grande qualité | Espèces, direction artistique, nombre d'animaux possédés à arbitrer. |
| Comportement | Animations prédéfinies et déplacement de proximité | Personnalité évolutive, apprentissage et affection envisagés dans le produit final. |
| Interactions | Aucune | Voix, ordres, jeux et caresses retenus à date pour la vision produit. |
| Monde physique | Sol uniquement | Obstacles, relief, escaliers, météo, jour/nuit, végétation, eau, personnes et animaux réels relèvent de la vision plus large. |
| Social | Solo | Visibilité partagée avec consentement, rencontres, jeux, amitiés et activités communes restent dans la vision finale. |
| Sauvegarde | Aucune entre lancements | Persistance des apprentissages et relations à préciser dans le produit final. |
| Présence | Premier plan uniquement ; aucune activité métier en arrière-plan | Accompagnement en arrière-plan et présence partagée envisagés à terme. |
| Plateformes | Google Pixel 8a prévu uniquement | Android prioritaire ; autres smartphones et équipements AR à envisager ultérieurement. |
| Interface | Caméra et animal | Interface et fonctionnalités complémentaires à définir. |

Les fonctionnalités hors périmètre du POC ne sont pas abandonnées pour le produit final. L'économie, la collection et la personnalisation ne sont pas des objectifs de cette preuve de concept ; leurs modalités restent ouvertes pour le produit.

## 4. Analyse de cohérence et points de vigilance

Aucune contradiction insoluble relevée. Les points ci-dessous ne sont pas des décisions supplémentaires ; ils devront être instruits avant de figer un périmètre de réalisation.

| ID | Sujet | Tension / question |
| --- | --- | --- |
| POC-A01 | Arrière-plan (risque retiré du POC) | L'arrière-plan est désormais hors périmètre. Suspendre les activités métier et libérer les ressources nécessaires à la sortie du premier plan ; aucune continuité GPS ou AR exigée pendant l'absence. |
| POC-A02 | Réinitialisation et reprise | Le nouveau lancement réinitialise l'animal ; le détail de la reprise après interruption reste à arbitrer. Aucun état ne doit évoluer en arrière-plan pour satisfaire le POC. |
| POC-A03 | Sol uniquement et crédibilité | Sans détection de murs et obstacles, l'animal risque de traverser des objets réels ou de rester visible devant un obstacle. Ne pas ajouter implicitement des fonctionnalités de collision ou d'occlusion avancées ; décider du niveau d'illusion acceptable et du comportement quand le sol n'est pas détecté. |
| POC-A04 | Intérieur, extérieur et ancrage | Le GPS peut être imprécis ou indisponible en intérieur ; un repère AR local peut être instable ou perdu. La combinaison des deux ne garantit pas une position précise ou persistante. Déterminer le rôle de chaque repère et les critères de continuité lors de pertes de suivi et des transitions intérieur/extérieur. |
| POC-A05 | Animations aléatoires et déplacement | Des animations déclenchées sans coordination peuvent produire des glissements au sol, des transitions abruptes ou un animal assis qui se déplace. Le caractère prédéfini des animations reste acquis ; la cohérence entre locomotion, vitesse et posture doit être évaluée. La logique exacte de sélection et les règles de suivi restent ouvertes. |
| POC-A06 | Internet et mobilité | La connexion peut être obligatoire quel que soit le réseau disponible. Ne pas imposer de Wi-Fi local. Définir les dépendances éventuelles, les conséquences de la perte de connexion et le changement de réseau sans présumer d'un serveur ou d'une architecture. |
| POC-A07 | Qualité 3D, appareil et performance | Pixel 8a prévu ; compatibilité ARCore documentée. Vérifier le téléphone réel, le rendu et les performances après réception. Les seuils restent à arbitrer. |
| POC-A08 | Interface minimale et permissions | Dialogues système et messages indispensables seulement ; caméra et localisation utilisées au premier plan. Aucun service de localisation d'arrière-plan requis. |

## 5. Critères de réussite et validation

Les cinq critères suivants sont ceux sélectionnés par le propriétaire dans POC-Q17. Les modalités proposées servent à préparer une future recette, sans définir de nouveaux seuils obligatoires.

| ID | Critère retenu | Proposition de vérification / précision ouverte |
| --- | --- | --- |
| POC-V01 | L'animal donne réellement l'impression d'être présent. | Évaluation visuelle en intérieur et extérieur : contact au sol, taille et déplacement crédibles ; niveau acceptable d'occlusion et de traversée d'obstacles à préciser. |
| POC-V02 | Ses animations paraissent naturelles. | Observer rebonds de déplacement, respiration, clignement, postures de repos et transitions selon les adaptations à valider ; cohérence du déplacement avec la pose, absence de glissement gênant. |
| POC-V03 | Il accompagne correctement le propriétaire pendant une promenade de 10 minutes. | Essai sur le téléphone cible ; observer le suivi, le rayon de déplacement et les reprises, sans imposer de distance ou trajet supplémentaire non validé. |
| POC-V04 | Le positionnement reste stable lorsque la caméra bouge. | Bouger et tourner le téléphone, revenir vers l'animal ; évaluer dérive, sauts de position et perte de suivi. Seuils et conditions de test à définir. |
| POC-V05 | L'application reste fluide et stable. | Observer la fluidité et les interruptions durant la recette ; aucun FPS minimal, budget de latence ou taux d'échec chiffré n'est encore validé. |

Contrôles complémentaires de conformité au périmètre à détailler : suspension et reprise après changement d'application (sans continuité en arrière-plan), réinitialisation lors d'un nouveau lancement, usage via Wi-Fi ou réseau mobile (et autres connexions Internet appropriées), utilisation en intérieur et extérieur. Ils découlent du périmètre et ne remplacent pas les cinq critères retenus. La consommation de batterie est un point de faisabilité, pas un critère de réussite chiffré adopté.

## 6. Questions encore ouvertes

- Diamètre précis (hauteur de cheville retenue comme référence), paramètres du pelage et de rendu, provenance, licences et critères de qualité mesurables ; direction et maquette validées.
- Validation sur le Pixel 8a réel différée ; limites du suivi AR et rôle exact du GPS en intérieur et extérieur.
- Rayon de promenade retenu : 3 m. Vitesses, seuils de rattrapage, durées des comportements, transitions, perte du suivi et absence de sol : propositions à valider.
- Politique exacte de reprise au premier plan, distinction entre session interrompue et nouveau lancement ; aucune continuité en arrière-plan dans le POC.
- Besoin réel de connexion Internet et gestion des interruptions ou changements de réseau.
- Niveau acceptable de crédibilité en l'absence de détection d'obstacles ; mesures, seuils et protocole de recette détaillés.
- Choix technologiques, architecture, acquisition des ressources et coûts : à étudier ultérieurement, sans les décider ici.

## 6 bis. Backlog de réalisation

La [backlog priorisée](BACKLOG.md) décline le cadrage en éléments de travail, critères d'acceptation proposés, dépendances, jalons, risques et recette. Elle est évolutive et ne modifie pas les décisions de ce document. L'autorisation ultérieure du propriétaire permet désormais d'avancer sur les développements ; elle ne tranche pas les choix techniques ou fonctionnels ouverts.

## 7. Journal

| Date | Événement | Statut |
| --- | --- | --- |
| 2026-12-09 | Questionnaire de cadrage du premier POC : 17 réponses consignées. | Orientations actuelles révisables. |
| 2026-12-09 | Précision POC-Q14 : Internet peut être fourni par le réseau mobile, le Wi-Fi ou toute autre connexion appropriée ; aucune dépendance exclusive au Wi-Fi local. | Précision du propriétaire, révisable. |
| 2026-12-09 | Analyse de cohérence, limites et propositions de recette documentées. | Pistes à instruire, non arbitrées. |
| 2026-12-09 | Pixel 8a retenu comme cible prévue ; développements possibles avant réception, recette physique différée. | Décision du propriétaire ; GO conditionnel, pas de validation matérielle. |
| 2026-12-09 | POC-Q12 révisé : utilisation au premier plan uniquement. L'arrière-plan reste dans la vision produit. | Décision du propriétaire, révisable. | 
| 2026-12-09 | Créature du POC : boule de poils fictive sans pieds, oreilles ni queue ; rebonds ; référence d'ambiance Noiraudes. | Direction acquise, détails et adaptations à arbitrer. |
| 2026-12-09 | Maquette minimaliste en réaliste doux, boule de poils noire et six intentions d'animation adaptées approuvées. | Référence artistique POC révisable ; aucune cible FPS ni technique de rendu validée. |
| 2026-12-09 | Taille de référence : cheville d'un adulte de 1,80 m ; rayon 3 m ; comportement simple. Quatre états et paramètres initiaux proposés. | Dimensions qualitatives et rayon retenus ; diamètre 12 cm et règles détaillées proposés, non arbitrés. |

Aucun développement, prototype, test sur Pixel 8a ni choix de technologie n'a été réalisé dans le cadre de cette mise à jour.
