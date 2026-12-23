# AR Pet 1.0.0-rc.8 · Visite entière et occultations

**13 décembre 2026 · Android · code 26 · [Sources](https://github.com/goldaj/arpet/commit/bd3b2fdcd8c4ecb9d43e46c93ecf1c57d8735bbd) · [Contrôle sur téléphone](DIAGNOSTIC.md#campagne-100-rc8-du-13-décembre-2026)**

**Après livraison, 14 décembre 2026.** Le [retour sur les trois prises](RETOUR_RC8.md) complète ces essais. L’enrichissement des vues est observé. La cohérence du masquage et des volumes reste insuffisante. Voir le [passage de relais](RELAIS_SPATIAL.md).

## Pourquoi les visites semblaient perdues

Les quatre prises RC7 montrent au plus une fiche enregistrée. L’apprentissage manuel s’arrêtait à douze secondes, six vues ou une interruption de la caméra. Le dernier arrêt pouvait survenir dès la demande de capture Android. Les journaux ne permettent pas de déduire le nom du lieu.

En RC8, **Lieu** permet de confirmer une suggestion, de choisir une fiche existante ou d’en créer une. Le choix reste actif au fil de la scène, indépendamment des prises vidéo. **Changer** concerne la suite. Les vues nettes distinctes sont enregistrées au fil de l’eau dans la base privée. Une fiche réutilise le même nom après normalisation des espaces, de la casse et des caractères Unicode. Les anciennes fiches sont reprises.

Sans choix initial, les vues de la visite restent en mémoire. L’arrêt vidéo propose alors une affectation, y compris à une pièce existante, ou l’abandon des repères avant le partage. Une fermeture forcée peut perdre ce brouillon. Une suggestion seule ne décide jamais de l’affectation.

Il n’y a plus de durée maximale ni de quota d’angles. Le prélèvement porte sur toute la visite au premier plan, jusqu’à quatre images par seconde selon la charge. Le flou et les vues redondantes sont filtrés. La mémoire conserve des signatures visuelles, sans film permanent ni restauration automatique de la pose ou de la profondeur d’une ancienne scène.

## Reprise facultative de prises antérieures

Sur 3 007 échantillons tirés des quatre vidéos, 447 ont passé le contrôle de stabilité. Après filtrage des recouvrements et des répétitions, 193 signatures issues des quatre prises restent candidates à la fusion. L’interface, le compagnon et les tracés réduisent les zones utilisables. Il est impossible de recréer les images masquées.

La mise à jour privée contient une archive authentifiée et chiffrée hors Git. Une seule des quatre vidéos originales permet de l’ouvrir localement. Chaque original a été vérifié séparément hors appareil. Si la recherche automatique dans les vidéos de l’application échoue, utiliser **Réglages → Gérer mes lieux → Récupérer avec une vidéo RC7** dans Lite. La fusion écarte les doublons. Une suppression volontaire ne doit pas être annulée par la reprise. La compilation publique ne contient aucune visite.

## Distance et occultation

Dans les journaux RC7, seules 8 des 56 silhouettes de mobilier et d’objets fixes comptées avaient une distance exploitable. Le retour des détections était décalé dans les 56 cas. La RC8 recoupe les silhouettes avec le relief de leur image, utilise aussi des mesures intérieures sans catégorie et limite le comblement à des surfaces suffisamment étayées. Un masque conservé entre deux analyses garde l’heure de son acquisition. Le mouvement, l’apparence et l’âge limitent sa réutilisation. Un contour seul ne crée jamais un obstacle.

Relecture des [séquences RGB-D](DEVELOPPEMENT.md) aux mêmes poses et emplacements virtuels. Pour le mobilier, on compte les détections avec distance exploitable. La couverture est la part du premier plan attendu correctement masquée. Les erreurs indiquent la part des masquages où le relief de référence était derrière le corps.

| Scène | Mobilier RC7 → RC8 | Couverture | Erreurs |
|---|---:|---:|---:|
| Meuble, 229 vues | 2/15 → 9/15 | 14,74 → 15,61 % | 0,86 → 0,93 % |
| Bureau, 430 vues | 31/82 → 52/82 | 25,89 → 26,13 % | 1,37 → 1,39 % |
| Sol, 245 vues | 0/0 | 0,66 % inchangé | 0,88 % inchangé |

Le gain sur le masquage reste faible et les faux masquages augmentent légèrement. Ces mesures hors ligne ne permettent pas de conclure à une occultation complète ni à une fluidité suffisante sur le téléphone.

## Livraison privée

Tests JVM ciblés sur les lieux, les masques et le mobilier. Sur émulateur Android 13, reprise de l’ancien stockage, enrichissement et oubli, puis vérification du parcours arrêt vidéo, création, partage et réouverture. Import final de la visite et qualité du masquage sur le téléphone à confirmer.

Mise à jour signée contrôlée contre la RC7, code croissant, configuration privée, lanceur unique, trois modes. Lint release sans erreur, neuf avertissements. Le paquet contient l’archive chiffrée et aucun film ou journal de test.

SHA-256 de l’APK privé `857a242e3f17d3832f6e55ea2065ac20baf5363538b806cde2d05d8313b1bd8c`.
