# Un serveur pour corriger une pose passée pendant la marche

**12 décembre 2026 · proposition du propriétaire · [essais 0.9.7](ESSAIS_097.md) · piste à évaluer**

Le téléphone continue à calculer la caméra et à dessiner à son rythme. En parallèle, un serveur pourrait réexaminer plusieurs angles déjà acquis, reconnaître une zone ou recalculer la trajectoire sur une fenêtre plus longue. Une réponse peut encore être utile après plusieurs images si elle apporte une information fiable sur une vue précise. L’apprentissage sur des sessions antérieures reste une seconde piste indépendante.

## Que représente le délai sur l’essai intérieur ?

Le [calcul hors ligne](../tools/check-delay.py) lit la prise de 0.9.6. Pour chaque pose alignée distincte, il relève le déplacement 3D de la caméra estimée et l’angle entre les axes optiques à la première vue disponible après le délai, avec 55 ms de tolérance. Il exclut les franchissements de réinitialisation, de réglage de hauteur, de changement de flux et les trous de plus de 150 ms.

| Délai simulé | Paires | Déplacement médian | 95e centile | Angle médian | 95e centile |
| --- | ---: | ---: | ---: | ---: | ---: |
| 100 ms | 5 202 | 1,9 cm | 15,1 cm | 2,4° | 8,6° |
| 300 ms | 5 157 | 5,8 cm | 30,6 cm | 5,4° | 20,1° |
| 600 ms | 5 102 | 10,8 cm | 45,9 cm | 9,2° | 33,2° |

Reproduire avec `python tools/check-delay.py JOURNAL.jsonl.gz --video 1 --delay 100 300 600`. Le journal reste local. Ces écarts incluent le mouvement et les erreurs du suivi. Ils montrent ce qu’une réécriture brute de la pose risque de perdre même lorsque les deux calculs s’accordent sur le passé. La latence réseau, le gain de précision et les ressources du serveur restent inconnus. Les durées et tolérances de cette expérience ne sont pas des objectifs approuvés.

## Comment exploiter une réponse en retard

1. **Dater la vue sur le téléphone.** Conserver une histoire courte de poses, orientations, pas, hauteurs et références. Indexer les requêtes par session, génération du repère, numéro de vue et instant monotone de capture. Le serveur renverrait la même clé. Inutile de soustraire l’heure du serveur de celle du téléphone.
2. **Demander une seconde mesure quand elle peut être meilleure.** Donner la priorité aux retours sur une zone, aux incohérences d’échelle et aux vues avec parallaxe. Soumettre d’abord des correspondances et mesures choisies. Des images peu informatives ou sans référence métrique peuvent rester ambiguës même avec davantage de calcul. Le partage d’une vidéo de diagnostic ne déclenche aucun envoi à un serveur.
3. **Vérifier la cohérence.** Comparer la proposition du serveur à la pose locale de la même exposition. Vérifier l’accord sur plusieurs vues, la dispersion des repères, la reprojection et la compatibilité avec les capteurs. Rejeter les réponses en double, contradictoires, antérieures au dernier recalage déjà incorporé ou étrangères au repère. Ignorer une réponse si l’historique requis a expiré.
4. **Reporter le changement jusqu’au présent.** Pour une pose rigide caméra vers monde, si les repères et l’échelle sont compatibles, un candidat est `T_corrigée(maintenant) = T_serveur(t) × inverse(T_locale(t)) × T_locale(maintenant)`. Une fusion avec historique peut aussi reprendre l’état au temps t et rejouer les incréments acceptés, sans ajouter deux fois les mêmes pas. Toute correction d’échelle exige une vérification distincte.
5. **Éviter le saut visible.** Appliquer la correction progressivement, garder le point et le cap du compagnon en Fixe. Réévaluer les observations locales liées aux poses révisées avant d’en tirer un obstacle. Une absence de réponse ne doit bloquer ni le rendu, ni les capteurs, ni la caméra.

### Expérience à mener avant une intégration

D’abord produire des propositions en parallèle sans les appliquer. Sur des trajets où l’appui réel est mesurable, comparer le suivi actuel, la correction datée et le résultat hors ligne. Mesurer erreur d’appui en pixels et sur marque au sol, faux retours, sauts entre images, délai de bout en bout, données transférées et chauffe. Inclure une coupure réseau, des paquets inversés et des changements de hauteur. N’envisager une activation que si le bilan des mouvements difficiles et des erreurs extrêmes est favorable.

Un exemple de combinaison d’une odométrie locale, d’une localisation distante et d’un filtre à état retardé est décrit par [Ding et coll.](https://arxiv.org/abs/1903.03968). [VIO-APR](https://arxiv.org/abs/2308.05394) examine l’utilisation du suivi inertiel et visuel local pour évaluer la fiabilité des corrections en réalité augmentée. Ces travaux portent sur d’autres systèmes. Les méthodes, le calcul disponible et les résultats doivent être évalués séparément pour Lite.

**État du projet.** Seul le calcul local des écarts est disponible. L’APK conserve son fonctionnement sans permission Internet. Aucune connexion au VPS, installation, suppression de service, transmission de mesures ou dépense. Toute expérience ultérieure devra isoler les ressources du service de production existant.
