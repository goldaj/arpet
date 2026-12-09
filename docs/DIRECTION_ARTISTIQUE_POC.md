# AP-POC-003 — Direction artistique du compagnon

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

## Échelle physique — décision du 9 décembre 2026

Le propriétaire a validé la référence initiale de 12 cm puis demandé de doubler la taille du personnage uniquement : **diamètre / hauteur nominale au repos d'environ 24 cm, pelage compris** (bas du tibia plutôt que hauteur de cheville). Les déformations de rebond et de repos ne doivent pas changer l'échelle nominale. Rayon de promenade inchangé : 3 m ; aucune multiplication des distances de comportement. Voir le [cadrage fonctionnel validé](POC.md#2-bis-dimensions-et-comportement-du-compagnon--ap-poc-004).

## Questions restantes

longueur exacte des poils et détails du rendu, amplitude et rythme des rebonds, paramètres des deux poses de repos, coût et provenance/licences des assets. La palette noire, le réalisme doux et le visage simple sont retenus pour ce POC, sans préjuger des choix du produit final. Aucun moteur ni technique de fourrure sélectionné, aucun achat engagé.

AP-POC-003 : **Terminé pour le cadrage artistique**. Maquette, morphologie, couleur, style, intentions d'animation et dimension nominale approuvés. Le choix technique du pelage et ses budgets relèvent de AP-POC-005 et AP-POC-026 ; l'acquisition/production, le coût et les licences des ressources relèvent de AP-POC-014. Aucune dépense autorisée par défaut. L'image de référence n'est pas encore versée au dépôt ; la description constitue le brief courant. AP-POC-004 consigne les comportements approuvés et la recette à détailler.
