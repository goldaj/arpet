# AR Pet · Première version Android

## Décision de produit du 12 décembre 2026

Le propriétaire demande de passer du prototype à une application utilisable, de continuer l’analyse de ses essais et de corriger en priorité l’approche et la flexion. Il confie le détail du périmètre à l’assistant. Ce document porte le cadrage actuel. Le [POC](POC.md) et ses résultats restent accessibles comme historique. La [vision](CONCEPTION.md) conserve les pistes de collaboration, de monde partagé et d’équipements spécialisés.

### Choix de réalisation délégués

La V1 vise un compagnon individuel sur Android, utilisable hors ligne et au premier plan sur le téléphone existant. L’entrée principale est Lite. L’APK conserve Simulation, ARCore optionnel, les films et les diagnostics. Le modèle noir au pelage doux, son diamètre de 48 cm et le rayon autonome de 2 m restent les références. Le propriétaire peut s’approcher, se baisser et toucher son compagnon. Il peut aussi le maintenir sur place et observer son appui sur le sol. La caméra ne doit pas servir de commande de locomotion.

- **Arrivée.** Une prise en main qui explique le placement et la hauteur, un réglage mémorisé par appareil et des commandes immédiatement compréhensibles. Aucune saisie obligatoire pour rencontrer le compagnon.
- **Présence.** Suivi relatif local réactif, attitude et échelle cohérentes pendant l’approche, la flexion, la remontée et les tours. La caméra et les détails du décor restent disponibles même sur un appareil modeste. Un mouvement d’objectif n’est pas à lui seul un déplacement des pieds.
- **Compagnon.** Déplacements autonomes plausibles, contact au sol, regard, repos, réactions au toucher, jeu et commandes volontaires. Nom personnalisable et progression locale positive. Une absence n’entraîne aucune perte. Aucune transaction.
- **Usage quotidien.** La scène s’ouvre sans écran de diagnostic couvrant le compagnon. Les instruments, les journaux et la capture restent disponibles. Les préférences et le vécu subsistent à la relance. La pose physique se construit dans la nouvelle scène. Les images de travail restent en mémoire volatile.
- **Diffusion.** Nouvelle version installable en mise à jour privée. Vérification du paquet signé, de l’APK unique, des droits, des tests et des parcours de bout en bout avant remise. L’évaluation en émulation et le niveau de preuve sur le téléphone sont indiqués séparément.

Ce choix de première version conserve les services sur le poste, le serveur et les autres projets intacts. Le recalage distant, la collecte pour apprentissage, les interactions entre propriétaires, la présence partagée en arrière-plan et la publication sur une boutique restent des pistes distinctes. Aucun envoi de données, service distant ou droit supplémentaire n’est déduit du changement de version.

## Critères de livraison

Mesurer séparément le déplacement du téléphone, le déplacement décidé par le compagnon et la dérive apparente sur des points du décor. Vérifier les retours sur une zone, les pertes courtes, les reprises Android, les gestes et les limites des obstacles. Tester le nouveau parcours depuis une installation précédente et sur un profil vierge. L’acceptation physique du Redmi et les essais sur appareil compatible ARCore restent distincts. Voir la [backlog active](BACKLOG.md#première-version-android).
