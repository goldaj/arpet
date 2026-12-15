# Délai de détection et densité de la pièce

15 décembre 2026 · Android 1.0.0-rc.13 · code 31 · [Code testé ad0a38c](https://github.com/goldaj/arpet/commit/ad0a38cf63d0b9b32d8d63f2de32be7f5d553fd4) · [Recette sur téléphone](DIAGNOSTIC.md#campagne-100-rc13-du-15-décembre-2026) · [Reproduction](DEVELOPPEMENT.md#livrer-la-rc13)

## Combien de temps pour un point

Une image fournit un **lot**. Un même endroit peut être mesuré dans plusieurs lots. Un lot peut aussi ne rien fournir. L’intervalle entre deux mesures, le délai de traitement et le nombre de nouveaux sommets visibles sont trois grandeurs différentes.

Dernier enregistrement disponible au 15 décembre à 22 h 35 UTC, déjà décrit pour la [RC12](ESSAIS_RC12.md). Le journal indique une **RC10**. Aucune mesure de densité de la RC13 sur le téléphone ne s’en déduit. Les bornes de la prise donnent 283,533 s. La vidéo dure environ 282 s. Le calcul utilise les horloges monotones du journal.

| Étape sur cette prise | Observation |
| --- | ---: |
| Images analysées | 3 167 |
| Poses résolues hors réinitialisation de la chaîne | 1 584 |
| Lots de recherche stéréo | 758 |
| Petites régions d’image testées | 102 729 |
| Correspondances candidates puis confirmées | 6 843 puis 2 534 |
| Lots sans rayon conservé, dont lots sans paire à tester | 482 dont 220 |
| Lots utiles | 276 |
| Rayons conservés, y compris les reprises multivues | 2 429 dont 18 reprises |
| Taille d’un lot utile | médiane de 5, maximum de 68 |
| Débit sur toute la prise | 8,57 mesures/s |
| Plus long intervalle entre deux lots utiles | 21,29 s |

| Délai en ms | Médiane | 90ᵉ centile |
| --- | ---: | ---: |
| Exposition au départ du calcul | 168,63 | 238,06 |
| Calcul de profondeur seul | 14,30 | 39,66 |
| Exposition au signalement d’un lot utile dans le journal de la pièce | 255,89 | 531,14 |
| Entre les expositions de deux lots utiles | 266,56 | 1 472,75 |

Les deux premières lignes concernent les 758 lots, y compris les recherches à vide. La troisième porte sur les 276 lots utiles. Les médianes ne s’additionnent pas. L’évènement `lite.room3d` précède la fin de transaction. Il ne chronomètre ni la synchronisation du disque ni le premier affichage. Les 117 ms par mesure sont l’inverse du débit global. Il serait incorrect de multiplier ce chiffre par le nombre de points demandé pour prévoir la durée d’un scan.

Le dernier compteur du lieu atteint 3 540 vues. La prise ne contient pas de relevé `lite.roomDisplay` du plan reconstitué. Additionner les tailles de cartes locales avant raccordement compterait certains recoins plusieurs fois. On ignore le nombre de sommets distincts sur cet appareil et la fraction réelle de la pièce observée.

## Ce qui change

1. **Dès la réouverture d’une pièce.** L’ancienne cellule de 14 × 14 cm au sol et 10,5 cm en hauteur reste l’unité de mémoire utilisée par le suivi. L’affichage relit maintenant les échantillons de qualité suffisante à l’intérieur des cellules retenues. Une grille de 6 cm limite les doublons. Elle n’implique aucune précision de 6 cm. La relecture fine ignore les cellules retirées ou en désaccord ainsi que les mesures identifiées comme mobiles ou liées à un écran.
2. **Relecture des repères enregistrés.** Trois vues compatibles d’une même trajectoire permettent une triangulation des deux vues extérieures. La vue intermédiaire doit retrouver le point par projection. Les vues antérieures au premier verrou de profondeur y participent aussi. Une vue unique, un simple pivot ou une correspondance visuelle ambiguë ne suffit pas. Le plan ne réécrit aucune ancienne mesure.
3. **Pendant les prochaines visites.** En cas de disponibilité, le délai minimal entre calculs principaux passe de 135 à 86 ms. Le coût récent reste pris en compte. Sous charge, le minimum reste à 230 ms. Le plafond de 920 ms ne change pas. Une simulation sur les 1 584 horaires de pose, en conservant les coûts connus, sélectionne 769 puis 856 calculs. Le journal en signalait réellement 758. Ce modèle de cadence ne prédit pas combien de points le téléphone va trouver.
4. **En parallèle.** Un seul travailleur supplémentaire, à basse priorité, examine des pixels intercalés entre ceux du balayage principal. Il utilise un autre angle, une vue postérieure et, si possible, une quatrième vue. Le calcul s’efface sous charge, sans file d’attente d’images. La fenêtre de travail garde au plus douze petites images de luminance de 128 × 192 pixels pendant le mouvement, sur 1,65 s d’écart entre acquisitions. Ce plafond concerne la mémoire de calcul. Les visites continuent sans limite de temps ni de vues.
5. **Attribution.** Une mesure différée occupe six octets de données utiles, hors index et frais SQLite. Elle est rattachée à l’identifiant, à la visite, à la génération et à la date de l’exposition d’origine. Un brouillon garde ses compléments jusqu’à la sélection du lieu. L’oubli du lieu les supprime. Les formats de visite v1 à v4 et les poids existants sont conservés.
6. **Lecture du plan.** L’ouverture cadre l’ensemble des points et des arêtes projetés. Le relief évite les contours de chaque petit triangle. Les désaccords restent visibles en mode Points et dans À revoir. Le bouton Détails donne la provenance des échantillons. Le compteur de visite en mes./s utilise les trois dernières secondes et compte les observations reçues pour la pièce sélectionnée.

La scène de consultation, ses sommets supplémentaires, les faces et le placement manuel ne valident aucune occultation, décision de trajet, correction de caméra ou étiquette d’apprentissage. Une mesure supplémentaire n’est pas une preuve indépendante de stabilité. La géométrie fragile garde un poids de suivi nul.

## Comparaison reproductible

Les huit parcours publics RGB-D du banc utilisent des poses fournies pour isoler le calcul du relief. Les profondeurs de référence n’interviennent qu’après estimation, pour compter les erreurs. Le premier passage est identique dans les trois colonnes. La référence « points initiaux » garde les sommets de l’ancien plan, y compris ses recoupements. Le total de 4 214 a aussi été vérifié avec la version antérieure. La dernière colonne utilise le second passage systématiquement quand la géométrie le permet, sans limitation du téléphone.

| Parcours du banc | Images | Points initiaux | Archive relue | Avec seconde passe |
| --- | ---: | ---: | ---: | ---: |
| Bureau (office) | 430 | 1 426 | 4 245 | 4 916 |
| Meuble (cabinet) | 229 | 211 | 617 | 660 |
| Sol (floor) | 245 | 371 | 1 091 | 1 217 |
| Table (desk) | 126 | 253 | 702 | 778 |
| Vérification | 382 | 960 | 2 875 | 3 334 |
| Grand parcours | 202 | 393 | 862 | 1 017 |
| Arc | 97 | 308 | 606 | 678 |
| Marche | 78 | 292 | 476 | 560 |
| **Total** | **1 789** | **4 214** | **11 474** | **13 160** |

Le résultat final contient 7 007 mesures fines, 202 recoupements de trajectoire et 1 737 points différés, en plus de la référence. Certains compléments d’un même endroit se remplacent. Le passage de 8 437 à 23 725 faces inclut l’acceptation de triangles plus petits. Ni le nombre de faces ni le facteur 3,12 sur les sommets ne donnent un pourcentage de couverture physique.

Sur 1 484 reprises possibles, 998 donnent des mesures. Elles récupèrent 48 des 241 expositions initialement vides. Les 193 autres restent sans nouvelle profondeur. Les résultats concernant les personnes, les matières brillantes, les fenêtres et les déplacements rapides restent à contrôler sur téléphone.

| Mesures brutes | Première passe | Seconde passe |
| --- | ---: | ---: |
| Observations | 42 198 | 14 826 |
| Avec profondeur de référence | 40 245 | 14 205 |
| Erreur relative inférieure à 10 % | 36 550 (90,82 %) | 13 088 (92,14 %) |
| Erreur relative supérieure à 25 % | 911 (2,26 %) | 234 (1,65 %) |

Le parcours de marche reste difficile avec 12 erreurs supérieures à 25 % sur 122 compléments évaluables. Un contrôle plus optimiste compare chaque sommet à sa meilleure projection parmi toutes les images. Deux sommets manquent de référence dans chaque version. Parmi les autres, 224 sur 4 212 initialement (5,32 %) et 340 sur 13 158 à la fin (2,58 %) restent à plus de 25 cm. Parmi les 1 737 points différés, 68 présentent cet écart. Ce nombre absolu augmente malgré la baisse de sa proportion. Un plan plus dense peut encore présenter des points erronés. Le mouvement rapide ou une pose mal estimée peuvent dégrader davantage la scène réelle.

## Calcul limité et arbitrages

Avec un groupe de pixels sur deux à la première passe, un sur quatre à la seconde et au moins 390 ms entre deux reprises, les mêmes parcours donnent 3 460 points initiaux, 8 669 après relecture et 8 977 avec compléments. Sur 687 reprises, 331 donnent des observations et 14 des 288 expositions vides retrouvent une profondeur. Il s’agit d’un scénario volontairement ralenti. Il ne reproduit ni l’ordonnanceur Android ni les mouvements du propriétaire.

Deux variantes plus sévères ont été écartées sur des parcours difficiles. Sur le grand parcours, resserrer le voisinage, demander une corrélation supérieure aux points isolés et écarter les sorties du quatrième champ réduisait les compléments à plus de 25 cm de 38 à 34. Les expositions vides récupérées passaient de huit à quatre et les sommets différés de 155 à 122. Un seuil d’angle augmentant avec la profondeur ne gardait que 79 sommets différés, dont 25 restaient loin de la référence. Ces variantes temporaires ne sont pas dans l’application. Les prochaines recherches devraient viser les motifs répétitifs et les désaccords persistants avant d’augmenter le nombre de comparaisons.

Quand quatre angles sont disponibles, le quatrième contrôle la projection dans la partie visible de l’image. Une sortie du champ ne prouve pas une disparition. Dans ce cas, comme pour une observation à trois vues, le score de correspondance requis est plus élevé. L’indicateur de quatrième angle est renseigné par lot. Il ne garantit pas que chaque point soit visible dans les quatre images.

## Téléphone et serveur

La vidéo disponible est une capture d’écran compressée. Les boutons, le plan, les diagnostics et le compagnon en recouvrent des parties. Ils peuvent produire des associations erronées si on les traite comme des objets de la pièce. Les pixels de la caméra derrière une interface opaque sont absents de l’enregistrement. Même une image parfaitement nette d’un seul point de vue ne fournit pas à elle seule une profondeur mesurée.

La RC13 utilise les petits plans de luminance de la caméra **avant** dessin et les angles déjà résolus par le téléphone. Elle n’enregistre aucune nouvelle vidéo brute. Elle ne modifie ni le service de recalage distant, ni les transferts existants. La seconde passe en mémoire n’est pas une relecture intégrale du film après fermeture. Les visites sauvegardées sont relues à l’ouverture du plan à partir de leurs points, descripteurs et poses. Un passage trop court, flou, entièrement caché ou sans parallaxe peut rester vide.

Pour juger ultérieurement de l’intérêt d’un traitement déporté, commencer sur ces séquences publiques en gardant les poses et les scènes identiques. Mesurer les points distincts corrects gagnés, les erreurs, le coût de transfert et le temps de retour. Toute intégration de données privées exigerait un choix explicite. La simple disponibilité d’un serveur n’autorise pas à y copier une visite.

## Vérifications et limites

- Le test de texture synthétique compare les rayons à une intersection connue. Il vérifie aussi l’absence de profondeur nouvelle en cas d’immobilité, de paroi uniforme ou de changement de génération, et l’exclusion du flou et d’un masque mobile. Trois poses sans aucune profondeur initiale retrouvent 16 repères sur le mur témoin. Une séparation entre deux visites annule ce résultat.
- Sur l’émulateur sans caméra, **25 essais instrumentés** couvrent notamment l’archivage des compléments, le profil local, la consultation, le changement de lieu, l’oubli, la segmentation et le résultat de personne retardé. Ce dernier contrôle a échoué une fois à l’attente du déclenchement de l’inférence. Il passe isolément puis dans la suite complète, sans assouplissement du test. La cause du premier échec reste indéterminée.
- Sur un mur virtuel à 1,60 m, le premier passage est volontairement vide. Le second fournit dans le plan 183 points à moins de 12 cm de ce mur. Sur les 430 prises du bureau public, l’application dessine 1 427, 4 246 puis 4 916 points respectivement avec les points initiaux, l’archive relue et la seconde passe. Les trois captures utilisent le même rendu de la RC13. L’émulateur reconstruit aussi les cellules à partir des données réencodées, ce qui explique le décalage d’un point possible avec la lecture directe sur ordinateur.
- Le 15 décembre 2026, audit JVM du moteur, 66 tests Python et compilation Android de mise à jour réussis. Lint de livraison sans erreur, avec 25 avertissements concernant notamment l’accessibilité, l’orientation, des textes et des ressources. Le test de texture retrouve 1 077 points à moins de 12 cm sur sept expositions.
- Paquet privé de 24 546 472 octets, même certificat, version croissante, non débogable, trois modes et lanceur unique vérifiés, ainsi que l’alignement et les trois entrées privées. Empreinte SHA-256 `596bea232aff5edf0c598fcd5ccb7398e3694d01e547f8286ca6b8d7f22b857b`. Passage du code 30 au code 31 sur l’émulateur sans désinstallation. Date de première installation conservée et accueil ouvert avec permission caméra refusée.
- L’interface système de l’émulateur s’est bloquée pendant le contrôle du paquet signé. Les évènements Android désignent les services système de l’interface et de téléphonie. Aucun évènement de blocage ou plantage d’AR Pet n’a été observé dans ce contrôle. Ne pas en déduire une mesure de fluidité du téléphone.

Cette validation ne teste ni la température ni l’autonomie du téléphone, ni le détail réel des meubles, ni la justesse physique des occultations. Pour la prochaine comparaison, rouvrir le plan avant de scanner, relever Détails, effectuer un passage court devant un meuble, puis rouvrir le plan pendant la capture. Lire également [la recette](DIAGNOSTIC.md#campagne-100-rc13-du-15-décembre-2026).
