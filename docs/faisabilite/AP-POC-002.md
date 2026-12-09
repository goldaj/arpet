# AP-POC-002 — Continuité en arrière-plan

9 décembre 2026 — **REPORTÉ, hors périmètre du POC.** Le propriétaire a ensuite décidé que le POC fonctionne uniquement au premier plan. Le contenu qui suit est conservé comme étude historique pour le produit final et ne constitue plus une exigence ni un blocage du POC. Cible prévue : Google Pixel 8a, pas encore disponible pour les essais. Aucun comportement ci-dessous n'est présenté comme testé ou arbitré par le propriétaire selon l'ancienne orientation POC-Q12, désormais révisée.

## Enjeu

Le POC est solo, sans sauvegarde entre lancements. Il doit néanmoins continuer d'accompagner l'utilisateur quand une autre application est utilisée. La continuité de la simulation et de la localisation doit être distinguée de la continuité d'un repère AR visuel. Le GPS ne permet pas de retrouver avec certitude une position locale précise au sol.

## Étude documentaire

- Google documente la certification ARCore et Depth API du Pixel 8a. Ce n'est pas une validation des performances ni de la reprise du suivi sur l'exemplaire réel.
- Android permet un suivi de localisation via un service de premier plan de type location, lancé pendant que l'activité est visible, sous réserve de permissions et des règles applicables à la version OS et au SDK cible ; notification système visible selon les règles de la plateforme. Une création de service depuis l'arrière-plan est restreinte. Ne pas demander une permission de localisation permanente si le cas d'usage n'en a pas besoin.
- Une session ARCore mise en pause libère la caméra ; sa reprise doit gérer l'indisponibilité de la caméra, les permissions et la perte de suivi. Aucune continuité visuelle exacte ne peut être garantie pendant l'absence de flux caméra.
- L'émulateur Android permet des scénarios AR simulés avec VirtualScene et une image système x86 compatible. Il ne valide pas les capteurs, la stabilité spatiale, la consommation ni les performances du Pixel 8a réel.

Sources consultées le 9 décembre 2026 :
- https://developers.google.com/ar/devices
- https://developer.android.com/develop/sensors-and-location/location/permissions
- https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start
- https://developer.android.com/about/versions/14/changes/fgs-types-required
- https://developers.google.com/ar/reference/java/com/google/ar/core/Session
- https://developers.google.com/ar/develop/java/emulator

## Contrat fonctionnel proposé — à arbitrer

| État | Proposition |
| --- | --- |
| Premier plan | Caméra et AR actives, animal visible et animé sur le sol ; position locale fiable utilisée pour le rendu. |
| Autre application utilisée | L'animal continue virtuellement d'accompagner le propriétaire ; état de session maintenu en mémoire, temps et comportement continuent logiquement, localisation autorisée si disponible. Caméra et rendu 3D suspendus pour ne pas monopoliser les ressources. |
| Retour au premier plan | Réactiver AR, attendre un sol et un repère fiables ; retrouver le même compagnon dans le rayon arbitré, sans saut visible volontairement présenté comme une position précise connue. Ne pas réinitialiser une session encore active. |
| GPS imprécis ou indisponible | Ne pas inventer une localisation exacte ; état dégradé et comportement de reprise à préciser. |
| Écran éteint | Question distincte, non explicitement arbitrée ; proposer une continuité analogue à l'autre application dans les limites Android, à confirmer. |
| Arrêt effectif / processus tué | Nouveau lancement = réinitialisation du compagnon conformément à Q11. Pas de garantie de survie illimitée ni de redémarrage forcé ; préciser les états système avec le PO. |
| Permission révoquée / service arrêté | Arrêter l'accès correspondant ; pas de contournement ; indiquer l'état strictement nécessaire. |

Il s'agit d'une recommandation de contrat, pas d'un choix d'architecture. Les solutions techniques peuvent être comparées dès maintenant (AP-POC-005), en particulier ARCore avec rendu 3D, cycle Android et simulation indépendante. Les détails de l'implémentation, le comportement sur écran éteint, la réapparition et les seuils restent à arbitrer.

## Preuves attendues

- Avant réception : tests de logique avec horloge et positions injectées ; tests de transition d'état, refus/révocation et erreurs ; exécution sur émulateur compatible lorsque l'environnement est disponible. Ne pas déclarer ces essais effectués avant résultats.
- Sur Pixel 8a : session visible, passage à une autre application pendant déplacement, retour à AR Pet, vérification de continuité et reprise ; interruption caméra, permissions, localisation faible, arrêt puis nouveau lancement ; mesures de chauffe/consommation et continuité lors de la promenade de dix minutes.
- Échec de la continuité ou de la reprise : retour au PO, sans suppression implicite du besoin.

Verdict documentaire : **piste plausible sous conditions, GO pour étude et implémentation préparatoire après arbitrages ; validation physique ouverte.** Ce verdict est historique ; AP-POC-002 est reporté et n'est plus sur le chemin critique.

## Décision actuelle

Le POC n'exige aucune activité métier en arrière-plan (caméra, GPS, simulation, rendu). Gérer uniquement la suspension sûre et la reprise au premier plan dans AP-POC-007 et AP-POC-023. Les modalités précises de reprise restent à arbitrer ; AP-POC-013 est également reporté. L'arrière-plan reste dans la vision produit.
