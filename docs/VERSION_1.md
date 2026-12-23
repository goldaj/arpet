# AR Pet · Première version Android

## Densité du plan et délai de mesure du 15 décembre 2026

Le propriétaire signale un plan très vide malgré de nombreuses visites. Il souhaite accélérer les mesures et propose un calcul parallèle ou une relecture sur le serveur. Distinguer le débit de rayons, le délai de confirmation, les points distincts affichés et la couverture réelle. Exploiter en priorité les mesures conservées et les images de caméra déjà disponibles en mémoire au premier plan. La vidéo de l’écran comporte les boutons, les tracés et le compagnon. Étudier l’intérêt du calcul différé sans envoyer le contenu du logement au serveur. Le service de correction de pose existant reste indépendant.

## Décision du 15 décembre 2026 · Un plan par pièce

La pièce désignée par son propriétaire est l’unité de mémorisation et de consultation. Toutes ses visites contribuent au même plan 3D. Aucune sélection de repère de caméra ne doit être demandée. Cette décision remplace le parcours de consultation de la RC11. Les changements d’origine, contrôles et mesures brutes restent internes. Les raccords de présentation restent séparés de la pose en direct, des collisions, des poids et des mesures. La position d’une observation encore impossible à situer ne doit pas être inventée.

## Reprise du 13 décembre 2026

Le propriétaire relance la réalisation sur [vingt priorités de même rang](BACKLOG.md#vingt-priorités-du-13-décembre). La pause est levée sur cette sélection. Les autres propositions restent ouvertes. La RC5 signée sert de référence. Voir les [vingt réalisations de la RC6](ESSAIS_RC6.md) et les [ajustements de la RC7](ESSAIS_RC7.md).

- **Perception Lite.** Mémoriser le décor dans la scène et reconnaître les lieux familiers après relance. Relier surfaces, volumes, obstacles, catégories d’objets et occultations des personnes et meubles. Conserver les repères privés sur le téléphone, avec possibilité d’oubli. Ne pas enregistrer d’image de la pièce pour ce souvenir.
- **Présence.** Travailler l’appui, les ombres, la lumière, la respiration et les expressions. En Libre, Moka mène ses propres activités, tient compte de l’utilisateur, explore et peut utiliser un meuble dont la géométrie est confirmée. Un bouton règle son rayon de promenade. Les 2 m deviennent la valeur par défaut. Le réglage ne déplace jamais l’ancre en Fixe et ne sert pas au masquage.
- **Temps et calcul.** Prolonger la vie du compagnon hors caméra, sans pénaliser une absence. Améliorer le recalage distant, mesurer le bénéfice avant tout transfert de calcul lourd et entraîner un prédicteur à partir des sessions enregistrées. Distinguer analyse locale des essais et service privé de pose. Conserver l’utilisation hors ligne et le cloisonnement des services.

Les limites numériques, les choix de modèles et les procédures de vérification relèvent de la réalisation. Les mesures sur téléphone restent distinctes des essais sur PC.

## Décision de produit du 12 décembre 2026

Le propriétaire demande de passer du prototype à une application utilisable, de continuer l’analyse de ses essais et de corriger en priorité l’approche et la flexion. Il confie le détail du périmètre à l’assistant. Ce document porte le cadrage actuel. Le [POC](POC.md) et ses résultats restent accessibles comme historique. La [vision](CONCEPTION.md) conserve les pistes de collaboration, de monde partagé et d’équipements spécialisés.

### Choix de réalisation délégués

La V1 vise un compagnon individuel sur Android, utilisable hors ligne et au premier plan sur le téléphone existant. L’entrée principale est Lite. L’APK conserve Simulation, ARCore optionnel, les films et les diagnostics. Le modèle noir au pelage doux, son diamètre de 48 cm et le rayon autonome de 2 m restent les références. Le propriétaire peut s’approcher, se baisser et toucher son compagnon. Il peut aussi le maintenir sur place et observer son appui sur le sol. La caméra ne doit pas servir de commande de locomotion.

- **Arrivée.** Une prise en main qui explique le placement et la hauteur, un réglage mémorisé par appareil et des commandes immédiatement compréhensibles. Aucune saisie obligatoire pour rencontrer le compagnon.
- **Présence.** Suivi relatif local réactif, attitude et échelle cohérentes pendant l’approche, la flexion, la remontée et les tours. La caméra et les détails du décor restent disponibles même sur un appareil modeste. Un mouvement d’objectif n’est pas à lui seul un déplacement des pieds.
- **Compagnon.** Déplacements autonomes plausibles, contact au sol, regard, repos, réactions au toucher, jeu et commandes volontaires. Nom personnalisable et progression locale positive. Une absence n’entraîne aucune perte. Aucune transaction.
- **Usage quotidien.** La scène s’ouvre sans écran de diagnostic couvrant le compagnon. Les instruments, les journaux et la capture restent disponibles. Les préférences et le vécu subsistent à la relance. La pose physique se construit dans la nouvelle scène. Les images de travail restent en mémoire volatile.
- **Diffusion.** Nouvelle version installable en mise à jour privée. Vérification du paquet signé, de l’APK unique, des droits, des tests et des parcours de bout en bout avant remise. L’évaluation en émulation et le niveau de preuve sur le téléphone sont indiqués séparément.

### Révision du 12 décembre 2026 à la demande du propriétaire

Le propriétaire précise que le serveur doit être pris en compte immédiatement. La V1 intègre donc aussi le recalage distant en cours d’utilisation. Le téléphone conserve son suivi local, y compris si le serveur est hors ligne. Pour la livraison privée, utiliser le réseau privé déjà commun au téléphone et au serveur, limiter les ressources et isoler le traitement des autres services. N’envoyer que des mesures géométriques et inertielles temporaires, sans image, profil, vidéo, coordonnées géographiques ou journal. Indiquer l’état et permettre de désactiver l’aide. L’historique précédent est conservé dans le journal des échanges.

La collecte pour apprentissage, les interactions entre propriétaires, la présence partagée en arrière-plan et la publication sur une boutique restent des pistes distinctes. Les autres services du serveur doivent rester intacts.

### Complément de calibration du 12 décembre 2026

Choix de réalisation de l’assistant dans le périmètre délégué, à vérifier sur téléphone. Ajouter en Fixe une référence physique de dimensions connues pour les sols pauvres en détails. L’option **Poser sur une feuille A4** utilise une feuille blanche horizontale, non imprimée, éclairée et distincte du sol. Le choix reste volontaire, limité à la scène. Il ne faut ni accessoire obligatoire ni changement d’échelle en Libre. L’utilisateur choisit explicitement ce placement. Une perte de la feuille conserve le point virtuel, le suivi naturel et la possibilité de retrouver le repère. Distinguer une correspondance géométrique de la reconnaissance d’un objet. L’image reste locale.

## Critères de livraison

Mesurer séparément le déplacement du téléphone, le déplacement décidé par le compagnon et la dérive apparente sur des points du décor. Vérifier les retours sur une zone, les pertes courtes, les reprises Android, les gestes et les limites des obstacles. Tester le nouveau parcours depuis une installation précédente et sur un profil vierge. L’acceptation physique du Redmi et les essais sur appareil compatible ARCore restent distincts. Les résultats des [essais V1](ESSAIS_V1.md), de la [RC3](ESSAIS_RC3.md), de la [RC4](ESSAIS_RC4.md) et de la [RC5](ESSAIS_RC5.md) séparent l’essai sur téléphone de la version précédente, les scènes générées et les contrôles d’installation. Voir la [backlog de la première version](BACKLOG.md#première-version-android).

## Suite de la RC5

Le 13 décembre 2026, le propriétaire demande de conserver les [50 propositions classées par priorité](BACKLOG.md#suite-de-la-rc5) pour une reprise ultérieure. Le cadrage ci-dessus reste celui de la candidate livrée. La sélection des évolutions pour la version stable reste ouverte.

## Retour sur la RC7 du 13 décembre 2026

Le propriétaire demande que la visite couvre toute la scène Lite. Le choix du lieu est explicite, au début ou a posteriori. La prise vidéo est facultative. Une visite identifiée enrichit la même pièce sans limite de durée ni de nombre d’angles. Garder les signatures des vues utiles sur le téléphone. Si le lieu reste indéfini, proposer une attribution volontaire à la fin de la prise. La récupération demandée pour les captures antérieures ne doit ni écraser les lieux existants ni diffuser de données personnelles. Le relief de la scène courante doit aussi mieux masquer le compagnon.

## Cible spatiale après la RC8

Le 14 décembre 2026, le propriétaire demande un diagnostic des prises RC8 puis un passage de relais complet. Il signale les occultations insuffisantes et le manque de cohérence des volumes et des obstacles. La RC8 demeure la version livrée. Le [relais spatial](RELAIS_SPATIAL.md) et les [tickets SP](BACKLOG.md#suite-spatiale-de-la-rc8) décrivent la trajectoire recommandée. Leur découpage, leurs priorités techniques et les options de calcul restent des propositions.

L’expérience recherchée est de retrouver une pièce connue, de l’enrichir sur toute la visite, de pouvoir changer de point de vue en conservant l’appui de Moka et de le voir disparaître progressivement derrière la matière réelle. En Libre, il doit pouvoir prévoir un détour ou attendre et réutiliser un passage réellement dégagé. Une pièce sélectionnée peut être en cours de recalage. Aucune ancienne carte ne doit modifier la scène sans vérification géométrique.

Conserver le téléphone actuel, le fonctionnement hors ligne, l’effacement volontaire, les trois modes dans le même APK et la distinction entre la pose de la caméra et celle du compagnon. Le correcteur distant existant reste indépendant de la mémoire des lieux. La présente demande porte sur la documentation et ne change ni les transferts autorisés ni les services déployés.

Le propriétaire propose ensuite de différencier le décor passager, le mobilier mobile habituel et les éléments structurants, avec des poids qui évoluent selon les observations. Il souhaite étudier l’anticipation des zones encore invisibles pendant la visite. Tout élément peut changer, y compris les murs. Voir la [mémoire évolutive proposée](MEMOIRE_EVOLUTIVE.md) pour les hypothèses, les contre-exemples et les conditions de réapprentissage.

## Reprise du 14 décembre après le relais spatial

La demande suivante du propriétaire relance le développement sur la base du [relais spatial](RELAIS_SPATIAL.md). Les mesures des nouvelles prises complètent la RC8. Ajouter un apprentissage local continu sur les sessions exploitables, indépendant du lieu, qui aide le suivi, la détection, le placement et les déplacements. Maintenir à part les souvenirs propres à chaque pièce. Un apprentissage ne doit pas créer sa propre vérité terrain, bloquer la caméra, déplacer une ancre fixe ni envoyer des données de visite au serveur. Préserver la désactivation, l’effacement et le fonctionnement local.

**Candidate RC9 du 14 décembre.** Le [rapport de réalisation](ESSAIS_RC9.md) détaille les quatre modèles légers, la carte par zone, la recherche de pose et les corrections du relief. Les signatures antérieures restent utilisables. Il faut de nouvelles mesures pour construire les volumes. L’activation des modèles de profondeur ou de classification supplémentaires et le transfert de cartes sur le serveur restent écartés à cette étape. La validation physique reste à faire.

**Candidate RC10 du 14 décembre.** Les [six prises complémentaires](ESSAIS_RC10.md) motivent une vérification des surfaces à l’arrêt, une comparaison sur plusieurs vues et une superposition des anciennes zones validées à la consultation. La sélection du lieu reste indépendante de la démonstration de la pose. La comparaison entre prises porte sur les scores effectivement utilisés et sur les marches revérifiées. La qualité des raccords dans la pièce réelle et l’impact des erreurs de profondeur au sol restent à mesurer.

## Plan interactif du 15 décembre 2026

Le propriétaire précise les tickets SP-16 et SP-17. Il veut examiner la reconstruction du lieu sous plusieurs angles, zoomer et repérer les endroits à compléter. Le plan est accessible hors caméra, sur l’appareil, avec une vue de dessus. Il indique l’incertitude locale et les endroits mal renseignés à l’intérieur des observations. La surface totale inconnue ne donne lieu à aucun pourcentage fictif. Une surface déduite pour faciliter la lecture ne devient jamais une nouvelle preuve de profondeur ou un obstacle.
