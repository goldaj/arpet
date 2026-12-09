# AR Pet — Cadrage du premier POC

Date de référence : 9 décembre 2026.

**Statut : orientations du propriétaire à cette date, révisables.** Ce document délimite la première preuve de concept, non la vision finale, ni le périmètre garanti d'une première version distribuée. Le propriétaire autorise désormais les développements du POC avant réception du Pixel 8a ; les arbitrages techniques et fonctionnels ouverts restent à traiter. Aucun développement ni choix technique n'est déclaré réalisé. Les orientations pourront évoluer ; toute nouvelle décision devra être datée et historisée. La [conception produit](CONCEPTION.md) conserve les objectifs de long terme.

## 1. Objectif

Démontrer la crédibilité de la présence d'un animal virtuel 3D dans le monde réel, la fluidité de ses animations et de ses déplacements, et sa capacité à accompagner naturellement son propriétaire pendant la marche. Le POC se concentre sur la sensation de présence et la continuité spatiale, plutôt que sur l'intelligence, les interactions ou la dimension sociale.

## 2. Réponses au questionnaire

| ID | Sujet | Orientation actuelle du propriétaire |
| --- | --- | --- |
| POC-Q01 | Objectifs | Fluidité des animations et des déplacements ; capacité de l'animal à accompagner son propriétaire en marchant ; crédibilité de sa présence dans le monde réel. |
| POC-Q02 | Contenu animalier | Un seul animal 3D de grande qualité : boule de poils fictive noire/anthracite, sans pieds, oreilles ni queue, deux grands yeux, pelage visible, minimaliste en réaliste doux, **diamètre au repos de 24 cm environ, pelage compris**. Création originale inspirée des Noiraudes, locomotion par rebonds. [Brief artistique approuvé](DIRECTION_ARTISTIQUE_POC.md). |
| POC-Q03 | Animations | Six intentions validées : rebonds normaux et rapides, respiration, clignement, tassement et aplatissement au repos. Les rythmes, vitesses et transitions détaillées restent à préciser et tester. |
| POC-Q04 | Lieux | Intérieur et extérieur. |
| POC-Q05 | Ancrage | Positionnement AR local et géolocalisation GPS. |
| POC-Q06 | Déplacement | Rayon horizontal cible de 3 m autour de la position physique du propriétaire, indépendamment de l'orientation de la caméra. Zone préférentielle 0,7–2 m ; rattrapage dès 2,5 m, fin vers 1,5 m. Paramètres et règles fonctionnelles validés le 9 décembre 2026 ; tolérances techniques à préciser. |
| POC-Q07 | Compréhension physique | Détection du sol uniquement. |
| POC-Q08 | Autres éléments du monde réel | Aucun pour le POC. |
| POC-Q09 | Comportement | Quatre comportements simples prédéfinis : attente, promenade, rattrapage et repos. Sélection aléatoire sous contraintes ; priorité au rattrapage. Aucune IA, personnalité, mémoire ni interaction dans le POC. |
| POC-Q10 | Interactions | Aucune ; observer uniquement. |
| POC-Q11 | Sauvegarde | Aucune ; réinitialisation à chaque lancement. |
| POC-Q12 | Cycle de vie | **Premier plan uniquement** : l'application fonctionne lorsqu'elle est ouverte et utilisée. Aucun accompagnement, suivi GPS, caméra, rendu ou simulation exigé en arrière-plan. Le changement d'application doit permettre une suspension sûre et une reprise propre ; politique exacte de conservation de l'état à arbitrer. Ancienne orientation arrière-plan reportée à la vision finale. |
| POC-Q13 | Multijoueur | Aucun ; POC entièrement solo. |
| POC-Q14 | Connectivité | Une connexion Internet peut être obligatoire, quelle que soit sa nature (Wi-Fi, réseau mobile 4G/5G ou autre). Ne pas limiter le POC à un réseau Wi-Fi local. Le hors-ligne n'est pas exigé. Le besoin effectif d'Internet, le comportement en cas de perte et de changement de réseau restent à déterminer. |
| POC-Q15 | Interface | Uniquement la caméra et l'animal. |
| POC-Q16 | Validation matérielle | Google Pixel 8a, téléphone prévu par le propriétaire. Certification ARCore/Depth API documentée ; aucun exemplaire reçu ni testé. Développements autorisés avant réception, recette réelle différée. |
| POC-Q17 | Réussite | Impression de présence réelle ; animations naturelles ; accompagnement pendant une promenade de dix minutes ; stabilité du positionnement lors des mouvements de caméra ; fluidité et stabilité de l'application. |

## 2 bis. Dimensions et comportement du compagnon — AP-POC-004

**Décisions du propriétaire, 9 décembre 2026, révisables.** Après une première proposition de 12 cm de diamètre (hauteur approximative de cheville), le propriétaire valide l'ensemble des propositions fonctionnelles et demande de doubler uniquement la taille du personnage. **Diamètre au repos : environ 24 cm, pelage compris.** Le rayon reste 3 m ; les distances de déplacement ne sont pas doublées.

### Paramètres de référence

| Paramètre | Valeur validée |
| --- | --- |
| Diamètre / hauteur au repos | 24 cm environ, pelage compris |
| Centre de la zone | Position physique du propriétaire, indépendante de l'orientation de la caméra |
| Rayon cible | 3 m horizontalement |
| Zone de promenade privilégiée | 0,7 à 2 m |
| Début du rattrapage | Dès 2,5 m, avec priorité sur les autres comportements |
| Fin du rattrapage | Vers 1,5 m |
| Pauses | Durées variables de quelques secondes |
| Locomotion | Rebonds normaux et rapides, deux allures distinctes ; vitesses et amplitudes exactes à déterminer |

Le rayon de 3 m est une limite de planification, non une garantie physique instantanée : un déplacement soudain du propriétaire ou une perte de suivi peut provoquer un dépassement temporaire. Revenir dès que le sol et le suivi sont fiables, sans téléportation visible. Ne pas traiter une simple rotation du téléphone comme un déplacement du propriétaire.

### Contrat de comportement validé

| État | Règles |
| --- | --- |
| Observation / attente | Reste au sol quelques secondes, respire, cligne des yeux et peut tourner son regard vers le propriétaire. |
| Promenade | Choisit une destination locale aléatoire sur le sol détecté, dans la zone de promenade privilégiée, puis avance par petits rebonds. |
| Rattrapage | Interrompt l'attente, la promenade ou le repos lorsque la distance atteint 2,5 m ou lorsque le suivi doit reprendre après dépassement ; s'oriente vers une cible proche du propriétaire et utilise des rebonds rapides. Revient vers 1,5 m avant de reprendre le comportement normal. |
| Repos | Parfois, se tasse ou s'aplatit au sol lorsqu'il n'est pas nécessaire de suivre le propriétaire ; reprend ses activités automatiquement. |

Les comportements sont sélectionnés aléatoirement parmi les états admissibles, jamais au détriment du suivi du propriétaire. La respiration et le clignement peuvent se superposer aux états compatibles. Les postures immobiles n'entraînent aucun déplacement parasite. L'animal n'a ni pieds, ni oreilles, ni queue ; aucune animation de marche anatomique n'est nécessaire.

**Priorité des règles :** la fiabilité du sol et du suivi prévaut sur tout déplacement ; ensuite le rattrapage prévaut sur les autres états ; sinon alternance aléatoire entre attente, promenade et repos. En cas de sol ou suivi indisponible, suspendre les déplacements. Le masquage temporaire et un replacement propre après récupération sont des pistes autorisées à étudier, pas une obligation de masquage systématique. Aucune détection de murs/objets, aucune IA, aucune personnalité, aucune mémoire, aucun multijoueur ni interaction. Premier plan uniquement.

### Vérification fonctionnelle à intégrer à la recette

| Cas | Résultat attendu |
| --- | --- |
| Propriétaire immobile, suivi valide | Attente, repos et rebonds de promenade spontanés dans la zone privilégiée. |
| Distance atteignant 2,5 m, suivi valide | Rattrapage prioritaire, y compris si l'animal était au repos ; retour vers 1,5 m avant comportement normal. |
| Dépassement temporaire de 3 m | Pas de nouvelle destination extérieure au rayon ; retour dès que possible lorsque les conditions le permettent, sans saut visuel arbitraire. |
| Rotation du téléphone sans déplacement | Position de l'animal dans le monde inchangée, hors mouvement autonome normal ; pas de rattrapage déclenché par la seule orientation. |
| Sol ou suivi perdu | Déplacements suspendus ; reprise lorsque le repère et le sol sont fiables, selon politique de récupération à définir. |
| Autre application / nouveau lancement | Suspension sûre au changement d'application ; aucune activité métier en arrière-plan ; nouveau lancement réinitialisé conformément à Q11/Q12. |

Ces cas rendent les décisions fonctionnelles traçables aux cinq critères POC-V01 à V05. Ils ne constituent pas une recette exécutée. Les seuils de dérive, FPS, latence, reprise, temps et amplitude des rebonds, règles d'apparition initiale et tolérances en l'absence d'obstacles restent à préciser lors de la conception technique et des essais. Aucune technologie sélectionnée ici.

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
| POC-A05 | Animations aléatoires et déplacement | Quatre états et priorité de rattrapage validés. Éviter glissements, transitions abruptes ou déplacement en repos ; les paramètres précis des rebonds et des transitions restent à définir. |
| POC-A06 | Internet et mobilité | La connexion peut être obligatoire quel que soit le réseau disponible. Ne pas imposer de Wi-Fi local. Définir les dépendances éventuelles, les conséquences de la perte de connexion et le changement de réseau sans présumer d'un serveur ou d'une architecture. |
| POC-A07 | Qualité 3D, appareil et performance | Pixel 8a prévu ; compatibilité ARCore documentée. Vérifier le téléphone réel, le rendu et les performances après réception. Les seuils restent à arbitrer. |
| POC-A08 | Interface minimale et permissions | Dialogues système et messages indispensables seulement ; caméra et localisation utilisées au premier plan. Aucun service de localisation d'arrière-plan requis. |

## 5. Critères de réussite et validation

Les cinq critères suivants sont ceux sélectionnés par le propriétaire dans POC-Q17. Les modalités proposées servent à préparer une future recette, sans définir de nouveaux seuils obligatoires.

| ID | Critère retenu | Proposition de vérification / précision ouverte |
| --- | --- | --- |
| POC-V01 | L'animal donne réellement l'impression d'être présent. | Évaluer en intérieur et extérieur : fidélité à la maquette, diamètre de 24 cm environ, pelage, contact au sol et déplacement crédible ; tolérances d'occlusion et de traversée d'obstacles à préciser. |
| POC-V02 | Ses animations paraissent naturelles. | Observer les six animations approuvées, leurs transitions et la cohérence entre rebonds, postures et sol, sans glissement gênant. |
| POC-V03 | Il accompagne correctement le propriétaire pendant une promenade de 10 minutes. | Essai sur le Pixel 8a cible : rayon 3 m, zone 0,7–2 m, rattrapage dès 2,5 m et fin vers 1,5 m ; observer suivi et reprises sans inventer de tolérance supplémentaire. |
| POC-V04 | Le positionnement reste stable lorsque la caméra bouge. | Bouger et tourner le téléphone, revenir vers l'animal ; évaluer dérive, sauts de position et perte de suivi. Seuils et conditions de test à définir. |
| POC-V05 | L'application reste fluide et stable. | Observer la fluidité et les interruptions durant la recette ; aucun FPS minimal, budget de latence ou taux d'échec chiffré n'est encore validé. |

Contrôles complémentaires de conformité au périmètre à détailler : suspension et reprise après changement d'application (sans continuité en arrière-plan), réinitialisation lors d'un nouveau lancement, usage via Wi-Fi ou réseau mobile (et autres connexions Internet appropriées), utilisation en intérieur et extérieur. Ils découlent du périmètre et ne remplacent pas les cinq critères retenus. La consommation de batterie est un point de faisabilité, pas un critère de réussite chiffré adopté.

## 6. Questions encore ouvertes

- Diamètre de 24 cm environ et maquette validés ; paramètres techniques du pelage et du rendu, provenance, licences et critères de qualité mesurables restent ouverts.
- Validation sur le Pixel 8a réel différée ; limites du suivi AR et rôle exact du GPS en intérieur et extérieur.
- Rayon 3 m, zone 0,7–2 m, seuils 2,5/1,5 m et quatre états validés ; vitesses, amplitudes, temporisations exactes, apparition et politique détaillée de reprise restent à préciser.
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
| 2026-12-09 | Validation de toutes les propositions de comportement et des seuils de déplacement ; diamètre doublé de 12 à 24 cm environ, rayon inchangé. | Décision propriétaire révisable ; paramètres techniques et protocole de recette détaillé encore ouverts. |

Aucun développement, prototype, test sur Pixel 8a ni choix de technologie n'a été réalisé dans le cadre de cette mise à jour.
