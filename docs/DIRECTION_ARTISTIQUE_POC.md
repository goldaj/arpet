# AP-POC-003 — Direction artistique du compagnon

> **12 décembre 2026.** La [V1](VERSION_1.md) conserve la silhouette et le diamètre. Le rendu procédural ajoute une réponse à la lumière du décor, un niveau de pelage adapté au coût des images, les réactions et la danse. La planche et les [contrôles en émulation](ESSAIS_V1.md) donnent des repères de comparaison. L’appréciation sur téléphone reste ouverte.

9 décembre 2026 — orientations du propriétaire, révisables, limitées au POC.

## Décisions exprimées

- Créature fictive très simple, de forme sphérique : une petite boule de poils.
- Effet de pelage visible et perceptible, à conserver.
- Aucun pied, aucune oreille, aucune queue ; aucun appendice nécessaire à la locomotion.
- Déplacement par rebonds.
- Référence d'ambiance : les Noiraudes (Susuwatari) des films de Miyazaki. Concevoir une créature originale, et non reproduire un personnage ou un asset de ces films.
- Objectif : réduire les degrés de liberté d'animation tout en conservant la qualité visuelle attendue en AR. Le modèle final n'est pas encore réalisé.

## Maquette retenue par le propriétaire — 9 décembre 2026

La planche « Boule de poils – Style minimaliste / Réaliste doux · Léger · Performant », générée lors de la discussion puis approuvée par le propriétaire, est la référence artistique actuelle du POC. La description ci-dessous consigne la référence visuelle ; le fichier image lui-même n'est pas encore versé au dépôt.

- Compagnon unique de couleur noire / anthracite, corps très rond légèrement aplati au contact du sol, silhouette sans pieds, oreilles ni queue.
- Pelage doux, visible, dense et légèrement ébouriffé ; rendu 3D réaliste doux, à simplifier techniquement sans perdre l'effet de fourrure.
- Deux grands yeux expressifs aux blancs crème et iris bruns foncés, reflets discrets, sans nez ni bouche visible sur la maquette retenue.
- Aucun effet lumineux magique, aucun appendice, aucun accessoire nécessaire.
- Les vues face, profil et dos doivent conserver la même morphologie. Les autres couleurs présentées sur la planche restent des exemples, non des variantes à produire pour le POC.
- Les six intentions d'animation de la planche sont retenues : respiration, clignement, rebonds normaux et rapides, tassement au repos, aplatissement au repos profond.

Les mentions de 1 000–2 000 triangles, textures 1K, mémoire GPU ≤ 10 Mo et ≥ 60 FPS figurant dans l'image sont uniquement des indications illustratives. Elles ne constituent ni un budget technique approuvé ni des performances démontrées. Le choix du moteur, de la technique de pelage, les budgets de rendu et les seuils de recette restent à instruire et mesurer sur Pixel 8a.

## Recommandations de conception et contraintes de réalisation

Silhouette ronde légèrement irrégulière par le pelage, yeux expressifs simples, déformation souple à l'impulsion et à la réception. Privilégier la simplicité du rig ; rechercher un effet de fourrure crédible sans présumer d'une simulation physique complexe. La technique de rendu du pelage devra être qualifiée sur le Pixel 8a. Ne pas confondre simplification de la morphologie et diminution de la qualité graphique.

| Intention initiale (POC-Q03) | Adaptation proposée |
| --- | --- |
| Marche | Petits rebonds de déplacement |
| Course | Rebonds plus rapides |
| Respiration | Variation subtile du volume du corps, éventuellement du pelage |
| Clignement | Clignement des yeux |
| Assise | Corps légèrement tassé au sol |
| Coucher | Posture plus aplatie, de repos |

Les six intentions et leur adaptation à la morphologie sont retenues à date par l'approbation de la maquette ; les paramètres précis, rythmes et transitions restent à définir. Ne pas réintroduire de pattes, oreilles ni queue dans le modèle.

## Échelle physique — décision révisée du 9 décembre 2026

Le diamètre nominal a évolué de 12 à 24 cm puis, après validation de Lite V1 le 9 décembre 2026, à **48 cm (0,48 m), pelage compris**. Ce dernier doublement concerne uniquement le diamètre du compagnon partagé. Le rayon alors maintenu à 3 m a ensuite été ramené à **2 m** après essai de Lite V2.

Voir le [contrat comportemental et les paramètres validés](POC.md#2-bis-dimensions-et-comportement-du-compagnon--ap-poc-004).

## Critères fonctionnels du brief

- Un seul compagnon original, noir/anthracite, de forme ronde, sans appendices, yeux simples et expressifs, rendu réaliste doux.
- Respect de la maquette approuvée en face, profil et dos ; pelage perceptible, silhouette stable, contact au sol cohérent ; diamètre nominal de 48 cm au repos.
- Six intentions d'animation retenues, compatibles avec la morphologie simple. Aucun besoin de rig de membres, d'oreilles ou de queue.
- Priorité à la qualité perceptible sur le téléphone cible et à la simplicité d'animation. Les nombres illustratifs de triangles, textures, mémoire ou FPS ne sont pas des objectifs approuvés.

**AP-POC-003 : Terminé pour le cadrage artistique**. La maquette, la direction et l'échelle sont approuvées. La réalisation du modèle n'est pas terminée ni engagée par cette clôture. Coût, provenance, droits d'utilisation et redistribution des assets relèvent désormais d'AP-POC-014, qui ne pourra pas engager de dépense sans autorisation. Technique de pelage et budgets de rendu : AP-POC-005 et AP-POC-026 ; intégration et contrôle visuel : AP-POC-015 et AP-POC-021. Les paramètres détaillés des animations et des rebonds relèvent d'AP-POC-016 à 020.

Le brief est révisable. La planche originale reste identifiée dans cette documentation mais son fichier image n'est pas versé au dépôt à ce stade. Aucun moteur ni technique de fourrure sélectionné, aucun achat engagé.

## Réalisation initiale sur la branche de travail

Un candidat procédural 3D original est généré par `Mesh` et affiché par `PetRenderer` : sphère noire, mèches géométriques courtes, grands yeux, ombre de contact, lumière et six intentions d'animation paramétriques. Aucun rig de membres, aucun asset externe et aucune dépense. Il sert à éprouver le rendu et l'échelle sur le Pixel. Il n'est pas encore le modèle final approuvé ; fidélité à la maquette, technique de pelage, performance et droits des éventuels futurs assets restent à valider. La planche image originale n'est toujours pas déposée dans Git.

## Itération V2 — pelage plus détaillé (9 décembre 2026)

Après essai de la première simulation, le propriétaire demande un pelage plus réaliste. La morphologie, l'échelle nominale alors fixée à 24 cm (historique, désormais 48 cm), les yeux, les six intentions d'animation et le comportement validés ne changent pas. Le modèle procédural partagé évolue vers deux couches (sous-poils courts, poils externes plus longs), des rubans effilés incurvés, des orientations et longueurs variées, une silhouette légèrement irrégulière et un éclairage plus doux. Trois niveaux de qualité sont disponibles dans la simulation ; le niveau Détaillé est utilisé par défaut dans les deux variantes. Voir [SIMULATION.md](SIMULATION.md) pour les budgets géométriques expérimentaux et la recette comparative. Aucun résultat de performance ni conformité finale à la maquette n'est présumé ; validation visuelle attendue après essai sur Redmi puis Pixel.

Le 9 décembre 2026 après validation Lite V1, le propriétaire double à nouveau le diamètre : 48 cm dans toutes les variantes suivantes, sans changement de forme ou de règles de locomotion. Les maquettes et APK antérieurs restent des références historiques.
