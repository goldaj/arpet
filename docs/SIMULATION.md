# Simulation · 12 décembre 2026

Ouvrir **Simulation** depuis le menu de [l’APK unifié](UNIFIED.md) sur `develop`. Le modèle, les poses et le rendu sont communs aux trois modes. La caméra est virtuelle. Voir la [recette](REPRISE.md) et les [anciennes instructions par variante](https://github.com/goldaj/arpet/blob/b7f1d81ac852cbbd0ebbb81a02d385a15b6a4414/docs/SIMULATION.md).

## Commandes

- **Autonome** laisse le moteur enchaîner ses quatre comportements. Marcher déplace le propriétaire simulé à 1,2 m/s. La commande +3,5 m provoque volontairement un écart pour observer le rattrapage.
- **Vue large** montre la grille et les rayons de référence. **Gros plan** suit le centre du corps et conserve son propre angle de vue. Glisser horizontalement pour tourner, puis utiliser Zoom.
- **Perdre sol** suspend le scénario. Rétablir sol permet de le reprendre.
- **Aperçus** permet de comparer respiration, clignement, rebonds normal et rapide, tassement et aplatissement. L’avance et la marche sont indisponibles en aperçu. Revenir à Autonome pour observer les transitions réelles.
- **Réinitialiser** remet à zéro le parcours avec la même graine et rétablit la vue initiale. Un même scénario requiert aussi les mêmes commandes et durées.
- **Localisation** active un diagnostic facultatif après autorisation. La source et la fraîcheur y sont distinguées. Les coordonnées ne sont pas affichées ni enregistrées.
- **Rendus/s** compte les appels de rendu. La mesure ne donne ni la cadence de la caméra en Lite ni la durée GPU.

## Pelage

Comparer les trois niveaux sur la même pose. Lite utilise Léger. Simulation et ARCore démarrent en Détaillé.

| Niveau | Poils courts | Poils longs | Triangles du corps, hors yeux/ombre |
| --- | ---: | ---: | ---: |
| Léger | 1 100 | 420 | 9 888 |
| Détaillé | 2 800 | 1 100 | 24 808 |
| Très détaillé | 5 600 | 2 200 | 49 040 |
