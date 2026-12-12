# AR Pet — Cadrage du premier POC

> **12 décembre 2026** · Le [cadrage V1](VERSION_1.md) devient la référence de réalisation. Ce document conserve les décisions et limites antérieures.

Date de référence : 9 décembre 2026.

**Statut : orientations du propriétaire à cette date, révisables.** Ce document délimite la première preuve de concept, non la vision finale, ni le périmètre garanti d'une première version distribuée. Le propriétaire autorise désormais les développements du POC avant réception du Pixel 8a ; les arbitrages techniques et fonctionnels ouverts restent à traiter. Première réalisation en cours sur la branche de travail : voir ADR-001 et DEVELOPPEMENT.md ; le cadrage reste la source de vérité fonctionnelle. Aucun essai réel du Pixel ni validation finale. Les orientations pourront évoluer ; toute nouvelle décision devra être datée et historisée. La [conception produit](CONCEPTION.md) conserve les objectifs de long terme.

## 1. Objectif

Démontrer la crédibilité de la présence d'un animal virtuel 3D dans le monde réel, la fluidité de ses animations et de ses déplacements, et sa capacité à accompagner naturellement son propriétaire pendant la marche. Le POC se concentre sur la sensation de présence et la continuité spatiale, plutôt que sur l'intelligence, les interactions ou la dimension sociale.

## 2. Réponses au questionnaire

| ID | Sujet | Orientation actuelle du propriétaire |
| --- | --- | --- |
| POC-Q01 | Objectifs | Fluidité des animations et des déplacements ; capacité de l'animal à accompagner son propriétaire en marchant ; crédibilité de sa présence dans le monde réel. |
| POC-Q02 | Contenu animalier | Un seul animal 3D de grande qualité : boule de poils noire/anthracite, sans pieds, oreilles ni queue, se déplaçant par rebonds. Création originale inspirée des Noiraudes, maquette minimaliste en réaliste doux, deux grands yeux et pelage visible. **Diamètre nominal au repos : 48 cm, pelage compris.** [Brief artistique approuvé](DIRECTION_ARTISTIQUE_POC.md). |
| POC-Q03 | Animations | Six intentions validées : rebonds normaux et rapides, respiration, clignement, tassement et aplatissement au repos. Les rythmes, vitesses et transitions détaillées restent à préciser et tester. |
| POC-Q04 | Lieux | Intérieur et extérieur. |
| POC-Q05 | Ancrage | Positionnement AR local et géolocalisation GPS. |
| POC-Q06 | Déplacement | Rayon cible horizontal de 2 m autour de la position physique du propriétaire, indépendamment de l'orientation de la caméra. Zone préférentielle 0,9 à 1,65 m ; rattrapage dès 1,75 m (anticipé dès 1,45 m en marche) ; retour vers 1,25 m. Valeurs proposées pour la recette. Voir contrat en section 2 bis. |
| POC-Q07 | Compréhension physique | Détection du sol uniquement. |
| POC-Q08 | Autres éléments du monde réel | Aucun pour le POC. |
| POC-Q09 | Comportement | Quatre comportements simples prédéfinis : attente, promenade, rattrapage et repos. Sélection aléatoire compatible avec les états ; priorité au suivi du propriétaire. Aucune IA comportementale. |
| POC-Q10 | Interactions | Aucune ; observer uniquement. |
| POC-Q11 | Sauvegarde | Aucune ; réinitialisation à chaque lancement. |
| POC-Q12 | Cycle de vie | **Premier plan uniquement** : l'application fonctionne lorsqu'elle est ouverte et utilisée. Aucun accompagnement, suivi GPS, caméra, rendu ou simulation exigé en arrière-plan. Le changement d'application doit permettre une suspension sûre et une reprise propre ; politique exacte de conservation de l'état à arbitrer. Ancienne orientation arrière-plan reportée à la vision finale. |
| POC-Q13 | Multijoueur | Aucun ; POC entièrement solo. |
| POC-Q14 | Connectivité | Une connexion Internet peut être obligatoire, quelle que soit sa nature (Wi-Fi, réseau mobile 4G/5G ou autre). Ne pas limiter le POC à un réseau Wi-Fi local. Le hors-ligne n'est pas exigé. Le besoin effectif d'Internet, le comportement en cas de perte et de changement de réseau restent à déterminer. |
| POC-Q15 | Interface | Uniquement la caméra et l'animal. |
| POC-Q16 | Validation matérielle | Google Pixel 8a, téléphone prévu par le propriétaire. Certification ARCore/Depth API documentée ; aucun exemplaire reçu ni testé. Développements autorisés avant réception, recette réelle différée. |
| POC-Q17 | Réussite | Impression de présence réelle ; animations naturelles ; accompagnement pendant une promenade de dix minutes ; stabilité du positionnement lors des mouvements de caméra ; fluidité et stabilité de l'application. |

## 2 bis. Dimensions et comportement du compagnon — AP-POC-004

**Orientations du propriétaire au 9 décembre 2026, révisables.** Diamètre nominal 48 cm au repos, pelage compris ; rayon autonome de 2 m (anciennement 3 m). Après essai Lite V2 : rebonds plus calmes, pas de passage à travers le propriétaire et rattrapage visible si dépassement temporaire. Les autres valeurs de réglage ci-dessous sont proposées pour la recette.

| Paramètre | Valeur de référence actuelle |
| --- | --- |
| Diamètre / hauteur approximative au repos | 0,48 m, pelage compris ; dimension du corps au repos, et non hauteur maximale d'un rebond |
| Rayon cible horizontal | 2,0 m autour de la position physique du propriétaire |
| Zone de promenade privilégiée | 0,9 à 1,65 m |
| Déclenchement du rattrapage | À partir de 1,75 m, anticipé dès 1,45 m si le propriétaire s'éloigne (réglages initiaux) |
| Retour au comportement normal | Vers 1,25 m (réglage initial) |
| Espace personnel | 0,90 m entre centres (réglage initial) ; anticiper un retrait si le propriétaire approche |
| Allures | Rebonds normaux plus calmes, période 0,95 s ; rattrapage 0,75 s (réglages expérimentaux) |
| Pauses | Variables, de quelques secondes ; durées détaillées non fixées |

Les dimensions sont des références fonctionnelles modifiables ; les tolérances de mesure et de rendu restent à établir. Le rayon est centré sur le propriétaire et non sur la direction de la caméra. Les distances concernent le plan de déplacement local, pas la distance à l'objectif photographique ni la longueur du trajet GPS.

### Comportements validés

| État | Comportement |
| --- | --- |
| Observation / attente | Reste au sol quelques secondes, respire, cligne des yeux et peut tourner son regard vers le propriétaire. |
| Promenade | Choisit une destination locale aléatoire dans sa zone privilégiée et avance par petits rebonds sur le sol détecté. |
| Rattrapage | Si le propriétaire s'éloigne ou si la créature atteint le seuil de 1,75 m, interrompt l'attente, le repos ou la promenade ; rebondit plus rapidement vers une cible proche du propriétaire. Retour au régime normal vers 1,25 m. |
| Repos | Parfois, se tasse ou s'aplatit au sol lorsqu'il n'est pas nécessaire de suivre le propriétaire ; reprend ses activités automatiquement. |

Règles validées à date :

- La sélection des comportements est simple et aléatoire dans les états compatibles ; la nécessité de suivre le propriétaire est toujours prioritaire. Pas d'IA, de personnalité évolutive, de mémoire, d'interaction ni de recherche de chemin complexe.
- Les six animations du [brief artistique](DIRECTION_ARTISTIQUE_POC.md) restent utilisées : respiration et clignement peuvent se superposer aux états compatibles ; deux allures de rebond ; deux poses de repos.
- Rayon de 2 m : limite de promenade autonome et cible à maintenir en déplacement. Rattrapage prioritaire, anticipé si le propriétaire s'éloigne. Un dépassement temporaire est possible ; le compagnon reste visible dans le champ tant que le suivi est fiable, et accélère pour revenir sans téléportation. Le rayon n'est jamais une limite d'affichage.
- Lorsque le sol ou le suivi spatial n'est pas exploitable, suspendre les déplacements. La stratégie détaillée de masquage, de relocalisation et de réapparition reste à préciser dans AP-POC-022 ; ne pas inventer une position fiable ni recourir à des sauts visibles comme comportement normal.
- Une rotation du téléphone sans déplacement ne doit pas provoquer de rattrapage ni faire tourner la position de l'animal autour du propriétaire. L'évitement des murs et objets reste hors périmètre.
- Fonctionnement au premier plan uniquement. Aucun état de comportement ne progresse en arrière-plan pour satisfaire le POC.

Les paramètres détaillés de locomotion (vitesses en m/s, amplitude, fréquence, durée des transitions, temporisations et distribution aléatoire), le placement initial, la politique de reprise et les tolérances techniques seront affinés à la réalisation et à la recette. Ne pas les présenter comme des valeurs déjà approuvées. Le cadrage du comportement est validé ; le contrat de recette détaillé reste à compléter (AP-POC-004, AP-POC-022, AP-POC-026 et AP-POC-029).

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
| POC-A05 | Animations aléatoires et déplacement | Les quatre comportements et les seuils de distance sont validés. Éviter glissements, rebonds incohérents et déplacement pendant le repos ; les paramètres d'animation, transitions et tolérances restent à définir. |
| POC-A06 | Internet et mobilité | La connexion peut être obligatoire quel que soit le réseau disponible. Ne pas imposer de Wi-Fi local. Définir les dépendances éventuelles, les conséquences de la perte de connexion et le changement de réseau sans présumer d'un serveur ou d'une architecture. |
| POC-A07 | Qualité 3D, appareil et performance | Pixel 8a prévu ; compatibilité ARCore documentée. Vérifier le téléphone réel, le rendu et les performances après réception. Les seuils restent à arbitrer. |
| POC-A08 | Interface minimale et permissions | Dialogues système et messages indispensables seulement ; caméra et localisation utilisées au premier plan. Aucun service de localisation d'arrière-plan requis. |

## 5. Critères de réussite et validation

Les cinq critères suivants sont ceux sélectionnés par le propriétaire dans POC-Q17. Les modalités proposées servent à préparer une future recette, sans définir de nouveaux seuils obligatoires.

| ID | Critère retenu | Proposition de vérification / précision ouverte |
| --- | --- | --- |
| POC-V01 | L'animal donne réellement l'impression d'être présent. | Évaluer en intérieur et extérieur : fidélité à la maquette, diamètre de 48 cm environ, pelage, contact au sol et déplacement crédible ; tolérances d'occlusion et de traversée d'obstacles à préciser. |
| POC-V02 | Ses animations paraissent naturelles. | Observer les six animations approuvées, leurs transitions et la cohérence entre rebonds, postures et sol, sans glissement gênant. |
| POC-V03 | Il accompagne correctement le propriétaire pendant une promenade de 10 minutes. | Essai sur le Pixel 8a cible : rayon 2 m, zone 0,9 à 1,65 m, rattrapage dès 1,75 m et fin vers 1,25 m ; observer suivi et reprises sans inventer de tolérance supplémentaire. |
| POC-V04 | Le positionnement reste stable lorsque la caméra bouge. | Bouger et tourner le téléphone, revenir vers l'animal ; évaluer dérive, sauts de position et perte de suivi. Seuils et conditions de test à définir. |
| POC-V05 | L'application reste fluide et stable. | Observer la fluidité et les interruptions durant la recette ; aucun FPS minimal, budget de latence ou taux d'échec chiffré n'est encore validé. |

Contrôles complémentaires de conformité au périmètre à détailler : suspension et reprise après changement d'application (sans continuité en arrière-plan), réinitialisation lors d'un nouveau lancement, usage via Wi-Fi ou réseau mobile (et autres connexions Internet appropriées), utilisation en intérieur et extérieur. Ils découlent du périmètre et ne remplacent pas les cinq critères retenus. La consommation de batterie est un point de faisabilité, pas un critère de réussite chiffré adopté.

### Cas de recette fonctionnelle — propositions de vérification

Les règles comportementales ci-dessus sont approuvées ; ces scénarios sont leur traduction QA proposée, pas des essais exécutés ni des seuils de performance supplémentaires validés.

| ID | Situation | Résultat attendu |
| --- | --- | --- |
| POC-R01 | Animal immobile, au sol, dans la zone préférentielle | Échelle nominale 48 cm ; attente, respiration et clignement crédibles, sans glissement. |
| POC-R02 | Propriétaire immobile, suivi fiable | L'animal alterne des comportements prédéfinis et planifie ses promenades dans la zone privilégiée, sans cible volontaire hors du rayon de 2 m. |
| POC-R03 | Le propriétaire s'éloigne et la distance atteint 1,75 m | Le rattrapage prime sur attente/promenade/repos ; rebonds rapides vers la proximité du propriétaire. |
| POC-R04 | La distance revient vers 1,25 m | Le comportement normal reprend sans alternance intempestive ; tolérance de mesure à affiner. |
| POC-R05 | Rotation de la caméra, propriétaire immobile | Le changement de direction de la caméra ne déplace pas à lui seul l'animal dans le monde ni ne déclenche un rattrapage. |
| POC-R06 | Perte de suivi ou de sol fiable | Déplacements suspendus ; reprise propre à qualifier selon le contrat AP-POC-022. |
| POC-R07 | Promenade de dix minutes sur Pixel 8a | Accompagnement crédible, transitions et rattrapage observables ; relever pertes, écarts, dérive et fluidité. |
| POC-R09 | Dépassement transitoire des 2 m en marchant | Le compagnon accélère pour revenir, reste visible s'il est cadré et le suivi fiable ; aucun masquage pour le seul dépassement. |
| POC-R10 | Propriétaire qui s'approche / trajectoire autonome | Pas de trajet à travers le propriétaire estimé ; retrait préventif, traitement de proximité en cas de contact subi. |
| POC-R08 | Passage à une autre application puis retour, ou nouveau lancement | Suspension en quittant le premier plan, reprise sûre ; nouveau lancement réinitialisé conformément à Q11. |

Les seuils d'acceptation chiffrés de dérive, FPS, latence, pertes de suivi, temps de récupération et écarts de distance ne sont pas encore validés. Les tests devront distinguer positions simulées de mesures sur appareil réel.

## 6. Questions encore ouvertes

- Diamètre de 48 cm environ et maquette validés ; paramètres techniques du pelage et du rendu, provenance, licences et critères de qualité mesurables restent ouverts.
- Validation sur le Pixel 8a réel différée ; limites du suivi AR et rôle exact du GPS en intérieur et extérieur.
- Rayon 2 m, quatre états validés ; zone 0,9 à 1,65 m et seuils 1,75/1,25 m proposés pour la recette ; vitesses, amplitudes, temporisations exactes, apparition et politique détaillée de reprise restent à préciser.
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
| 2026-12-09 | Le propriétaire valide les quatre comportements, règles de suivi et paramètres proposés, en doublant uniquement la taille de l'avatar : 24 cm au lieu de 12 cm. Rayon 3 m inchangé. | Cadrage fonctionnel approuvé, révisable ; recette technique détaillée encore ouverte. |

État historique de la mise à jour de cadrage : aucun développement ni essai sur Pixel 8a n'avait alors été réalisé.

## Réalisation initiale

Le propriétaire autorise le démarrage des développements. Voir [ADR-001](architecture/ADR-001.md), [état de développement](DEVELOPPEMENT.md) et [plan de recette](RECETTE_POC.md). Les paramètres provisoires du code (vitesses, hauteur des rebonds, temporisations, heuristiques) ne modifient pas les décisions fonctionnelles ci-dessus. Aucun changement de périmètre ni preuve sur téléphone.

### Révision du diamètre — après validation de Lite V1 (9 décembre 2026)

Historique Lite V2 : diamètre doublé de 24 à 48 cm, rayon alors inchangé à 3 m. Depuis la révision Lite V3, la référence courante est 2 m de rayon ; voir ci-dessous.

### Révision Lite V3 — 9 décembre 2026

Le propriétaire fixe le rayon de promenade à 2 m, demande des rebonds moins rapides et l'évitement de sa position. Il précise que le dépassement transitoire en marche ne doit pas provoquer la disparition du compagnon : il doit se dépêcher de revenir. Voir [AR_LITE.md](AR_LITE.md) pour les réglages de réalisation, les tests et leurs limites. Diamètre 48 cm inchangé. Pas d'ajout de collision avec des obstacles du décor.

### Itération expérimentale Lite V4 — 10 décembre 2026

Suite à l'essai V3, le propriétaire demande de considérer les obstacles et de calmer le compagnon en espace étroit, ainsi qu'un bouton temporaire fixe/libre pour tester l'ancrage. Mise en œuvre dans Lite (AP-LITE-004/005) avec estimation visuelle locale et règles de navigation partagées. L'évitement d'obstacles est expérimental et ne constitue pas une détection de profondeur ; pas de modification implicite du périmètre ARCore, ni de commande de test dans son interface. Rayon de 2 m et diamètre de 48 cm inchangés. Voir [AR_LITE.md](AR_LITE.md).

## Révision unifiée du 10 décembre 2026

La référence de développement est désormais `develop` et le livrable unique `arpet-unified.apk`, avec menu ARCore / Simulation / Lite. Les procédures par APK/branche précédentes sont historiques. ARCore optionnel au niveau de l'installation ; sélection et permissions propres à chaque mode. La correction Lite V5.1 rend Vision facultative et conserve caméra/ancre lors d'une perte de repères. Voir [UNIFIED.md](UNIFIED.md) et [AR_LITE.md](AR_LITE.md). Recettes matérielles ouvertes.

### Ajustement des outils d’essai du 12 décembre 2026

Le propriétaire demande de rendre la version installée visible dans les journaux et de proposer l’envoi de la vidéo de test vers son dossier Drive après l’arrêt. Cette option ne concerne que les MP4 finalisés. Le consentement à la capture reste indépendant de la copie. Le suivi, les images de travail et les calculs demeurent locaux. L’option d’utiliser un serveur a été proposée si un gain est démontré. Aucune migration décidée. Les critères de présence et la limite du suivi au premier plan restent inchangés.

### Révision du 12 décembre 2026 après l’essai de la 0.9.6

Le propriétaire demande que le journal correspondant accompagne chaque vidéo transférée. Cette décision remplace le partage limité au MP4 ci-dessus. L’application doit constituer une copie lisible des mesures de la session jusqu’à la fin de la prise, préserver la suite du journal local et informer du contenu avant activation de la copie automatique du lot. La vue Tout de Lite doit être la première et réunir toutes les couches de tracés.
