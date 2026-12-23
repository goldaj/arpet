# Apprendre une pièce qui change

**Proposition du 14 décembre 2026** · [Intuition du propriétaire](CONVERSATIONS.md#retour-de-la-rc8-et-mémoire-évolutive) · [Plan de reprise](RELAIS_SPATIAL.md) · [Tickets SP-12, 13, 19 et 20](BACKLOG.md#suite-spatiale-de-la-rc8)

La RC8 mémorise des signatures 2D. Le fonctionnement décrit ici est à construire. Les exemples sont génériques. Les coefficients sont des hypothèses à comparer, sans calibration acquise.

## Ce que Moka devrait anticiper

À l’ouverture d’un lieu familier, Moka se souvient qu’une table occupe souvent une zone. Dès que la caméra est correctement recalée, il préfère un passage habituellement libre pendant que la table reste hors champ. Si la caméra révèle un sol vide puis retrouve la table ailleurs, il libère l’ancien passage, évite le nouvel obstacle et apprend la nouvelle disposition. Il n’a pas besoin de réapprendre tout le lieu.

**Principe proposé** — Donner à la mémoire le droit d’anticiper. Réserver la correction de pose, l’effacement d’une surface et le masquage du corps aux preuves qui leur conviennent. Une prédiction ne doit jamais s’auto-confirmer.

## Un même lieu, plusieurs rythmes de changement

| Famille initiale | Ce que la mémoire peut conserver | Traitement en cas de changement |
|---|---|---|
| Structure habituelle · sol, mur, plafond, encadrement | Repères de recalage, orientation et limites stables, avec incertitude sur leur position | Exiger plusieurs points de vue cohérents pour réviser une grande zone. Suspendre immédiatement un repère contredit. Autoriser les travaux, une cloison retirée ou un nouveau sol. |
| Mobilier durable mais déplaçable · table, canapé, bibliothèque | Identité probable, forme par parties, positions récentes et habituelles | Distinguer « même meuble » et « même position ». Une nouvelle position crédible devient immédiatement pertinente pour l’évitement. La vieille position perd son autorité quand l’espace est revu libre. |
| Partie mobile d’un objet stable · porte, tiroir, chaise près d’une table | Encadrement ou support et états possibles, avec géométrie propre à chaque état | Fermer ou rouvrir le passage sans apprendre deux portes ni déplacer le mur. |
| Couche temporaire · plaid, sac, coussin | Relation au support, contour et épaisseur actuels, traces de récurrence si utiles | Le retrait du plaid modifie l’apparence de l’assise. Il ne supprime pas le canapé. La surface auparavant cachée redevient à vérifier. |
| Présence dynamique · personne ou animal | Silhouette et trajectoire de très courte durée pour l’instant présent | Exclure de l’ancrage et de la mémoire durable. Éviter et masquer pendant le passage, puis retirer le masque sans laisser de volume fantôme. |

Partir du comportement observé. Une étiquette donne un a priori. Un fauteuil déplacé dix fois doit peser moins qu’un meuble resté fixe lors de nombreux retours. Un meuble solidaire du mur peut devenir un bon appui. Aucune catégorie n’est irrévocable. Créer une hypothèse géométrique même si sa catégorie est inconnue.

## Quels poids conserver

| Question distincte | Représentation proposée | Utilisation |
|---|---|---|
| Cette entité revient-elle dans cette pièce ? | Fréquence sur les visites où elle pouvait être observée, compatibilité de forme et d’apparence | Chercher la bonne entité et reconnaître une réapparition. |
| Est-elle toujours ici ? | Confiance par position candidate, dispersion, dates de dernière confirmation et contradiction | Prévoir les trajets. Garder séparées deux positions possibles au lieu de créer un emplacement moyen fictif. |
| Peut-elle servir de repère fixe ? | Stabilité relative à d’autres repères indépendants, diversité des angles et des visites | Pondérer la pose. Diminuer le poids des objets qui se déplacent fréquemment. |
| Quelle matière occupe cette zone ? | Occupation par cellule ou portion de surface, hauteur, incertitude, visibilité et éventuels vides | Distinguer pied, plateau, sol libre, ouverture et zone inconnue. |
| Que voit-on maintenant ? | Profondeur récente, qualité locale, opacité, mouvement, heure de capture | Calculer le masque et l’obstacle immédiat. La cadence est indépendante de la mémoire longue. |
| Le repère de la pièce est-il fiable dans la scène ? | Qualité du recalage, résidu, dispersion spatiale des appuis, cohérence d’échelle et version de carte | Autoriser ou suspendre la projection de la mémoire dans la scène courante. |

La confiance du classifieur décrit une catégorie. Elle ne donne directement ni la distance, ni la rigidité, ni la probabilité qu’un chemin soit libre. Conserver également la quantité et la provenance des preuves. Deux confirmations et deux cents confirmations ne justifient pas la même assurance.

## Première règle de mise à jour à tester

Je commencerais par un calcul explicable pour chaque hypothèse binaire, avant d’envisager un modèle appris. Une paire de compteurs pondérés permet de reproduire les décisions sur les journaux. Ne pas traiter chaque image successive comme un nouveau vote indépendant.

1. **Qualifier l’observation.** Utiliser le flou, le recadrage, l’angle, la parallaxe, la qualité de pose, la profondeur et le délai. Regrouper les images d’une même rafale. Limiter le poids cumulé d’un seul point de vue. Une vue différente ou une visite ultérieure apporte une preuve plus indépendante.
2. **Tester la visibilité attendue.** Projeter la zone normalement occupée par l’objet. Vérifier champ, taille apparente, occlusion par un premier plan et capacité réelle de mesure. Une absence de classification seule ne prouve rien.
3. **Séparer les preuves.** Une matière cohérente au bon endroit renforce l’occupation. Un rayon fiable qui passe par l’ancien volume et rejoint une surface plus loin soutient sa libération. Un rayon arrêté avant ce volume ne renseigne pas ce qu’il cache. Une observation dégradée reste neutre.
4. **Réviser localement.** Conserver une trace de l’incertitude et du dernier changement. Des contradictions répétées déclenchent une hypothèse de déplacement ou de disparition. Après confirmation d’un changement, commencer une nouvelle période pour la position concernée. Conserver la forme et l’historique utiles.
5. **Comparer les hypothèses concurrentes.** Une grande partie du décor qui se décale ensemble suggère d’abord une erreur de pose, d’échelle ou de lieu. Un seul objet qui bouge face à des voisins stables suggère un changement local.

Exemple de calcul expérimental pour la présence à un emplacement donné, avec deux masses de preuves positives et négatives, initialement nulles.

```text
q = qualité géométrique × visibilité × indépendance de la vue
si la surface est confirmée         ajouter q aux preuves positives
si le volume est traversé et libre  ajouter q aux preuves négatives
sinon                              ne compter aucun vote
score = (1 + positives) / (2 + positives + négatives)
force = positives + négatives
```

Avec huit confirmations de poids un, le score atteint 0,90. Cent images hors champ le laissent inchangé. Trois observations indépendantes de l’ancien emplacement vide le ramènent à 9/13, soit environ 0,69, sans abaisser mécaniquement la probabilité que le meuble soit toujours dans la pièce. **Une observation actuelle solide doit déjà pouvoir écarter l’ancienne position pour le rendu.** Le score historique seul réagirait trop lentement.

Comparer une mémoire à masse plafonnée par époque et une pondération décroissante. Le temps sans visite augmente l’incertitude de position selon la mobilité apprise. Il ne constitue pas un vote d’absence. Utiliser des seuils distincts pour confirmer et abandonner une hypothèse afin d’éviter les oscillations. Calibrer ces seuils sur des visites séparées. La limite du poids d’une preuve ne doit jamais interrompre l’acquisition des vues.

## Retrouver un objet déplacé

- Rechercher d’abord les entités compatibles par forme, dimensions approximatives, apparence partielle, parties et voisinage. Accepter un nouvel exemplaire. Deux chaises semblables peuvent coexister.
- Devant une association ambiguë, conserver plusieurs possibilités temporaires. Ne pas effacer l’ancienne chaise au premier aperçu d’une autre, ni compter les deux hypothèses d’une même chaise comme deux obstacles certains.
- Si l’emplacement A est revu libre et que B convient à l’objet, maintenir l’identité probable, réviser la distribution des positions et retirer les obstacles périmés en A. Un retour ultérieur en A doit rester possible.
- Si un changement est structurel, isoler la zone contestée. Valider une nouvelle version locale à partir des alentours restés stables. Si aucune référence indépendante ne tient, ouvrir une sous-carte provisoire. Ne pas transformer une erreur de reconnaissance en réécriture de toute la pièce.
- L’oubli explicite d’un lieu efface aussi ses poids, ses versions, les données dérivées et les calculs en attente. Un retour de calcul ne peut pas ressusciter une fiche supprimée.

## Exploiter ce qui reste hors champ

| État actuel | Décision proposée en Libre | Décision proposée pour le rendu |
|---|---|---|
| Lieu choisi, pose non retrouvée | Préserver le comportement local. Utiliser la mémoire pour rechercher des correspondances. | Aucune projection de l’ancienne carte. |
| Recalage fiable, obstacle habituel encore invisible | Pénaliser doucement la route, garder un itinéraire de repli, anticiper un ralentissement. | Aucun masque fondé sur la seule habitude. |
| Passage souvent libre, encore inconnu aujourd’hui | En faire une destination possible. Vérifier l’espace proche avant chaque avance. | Ne rien déduire sur la visibilité du corps. |
| Obstacle actuel en désaccord avec l’habitude | Donner la priorité à l’obstacle immédiat. Chercher à le contourner ou attendre. | Utiliser la profondeur actuelle fiable, y compris pour un objet temporaire. |
| Surface durable retrouvée et vérifiée | Réutiliser le volume compatible avec le sol et le gabarit de Moka. | Compléter les mesures locales dans les zones étayées. Retirer le complément dès qu’il devient incompatible. |

**Exemple de prédiction avant observation.** Sur dix visites, la table a été identifiée dans la pièce neuf fois. Son emplacement habituel était réellement visible huit fois, dont six avec la table et deux avec une zone libre. Sur les deux autres visites, l’emplacement était caché. Garder séparés la récurrence de l’objet et les six confirmations sur huit occasions de vérifier cette position. À la visite suivante, donner un coût modéré au trajet qui traverse cet emplacement si la pièce est recalée. Comparer à un détour court. Si le meuble a été vu ailleurs lors des dernières visites, donner plus de poids à cette disposition récente. Si le seul passage est incertain, approcher prudemment jusqu’à pouvoir vérifier le sol. Ne pas condamner toute la pièce.

Pour initier le choix d’itinéraire, comparer la longueur du trajet, le risque d’occupation sur le volume parcouru et le coût de l’incertitude. Pondérer la mémoire par la qualité du recalage. Un blocage observé localement a droit de veto. Un souvenir incertain ne fournit jamais une autorisation de traverser. Journaliser les contributions agrégées à la décision et l’issue lors de la réobservation, sans identifiant de lieu.

Le mode Fixe conserve la position et le cap du compagnon. En Libre, la curiosité peut favoriser un endroit peu observé ou un recoin familier, sans forcer le regard vers l’utilisateur ni utiliser un angle mort comme preuve de passage.

## Comment décider si cette approche aide

Comparer sur les mêmes trajectoires une variante locale seule, une carte sans pondération et la carte pondérée. Retenir des visites entières pour l’évaluation. Au début d’une visite, figer les prédictions faites avant de revoir la zone, puis les confronter aux observations nouvelles et à quelques annotations indépendantes. Éviter de noter la carte avec ses propres extrapolations.

| Scénario | Signal de réussite |
|---|---|
| Plaid ajouté, caché, retiré | Le canapé reste identifiable. Les profondeurs du tissu cessent d’agir quand l’assise est revue. |
| Table déplacée et remise en place | Le nouveau meuble est évité sans délai dangereux. L’ancienne zone redevient praticable après preuve. Aucune duplication permanente. |
| Personne devant un meuble, puis départ | Le meuble n’est pas oublié et la silhouette ne laisse pas de masque durable. |
| Porte ouverte puis fermée | L’embrasure reste stable. Seule la traversabilité de l’ouverture change. |
| Caméra floue, mouvement brusque, deux pièces ressemblantes | Le système suspend la fusion plutôt que d’inventer une disparition générale. |
| Cloison réellement déplacée ou sol refait | Les observations répétées sous plusieurs angles finissent par réviser même les repères les plus stables. |

Mesurer le nombre de faux changements, les objets fantômes, le temps de retrait après preuve de vide, les doublons, les collisions, les attentes inutiles et la justesse des hypothèses avant observation. Comparer les erreurs par tranche de confiance et par type de changement. Si les poids améliorent la reconnaissance mais ralentissent dangereusement l’adaptation, réduire leur autorité sur les décisions immédiates.
