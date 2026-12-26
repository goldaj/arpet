# Comparer les diagnostics hors ligne d’AR Pet

Base de comparaison sur `develop` au commit `ef1a50377eb5d926c9a4e44a14bb1c966b926a36`. Le 26 décembre 2026, capacité `mobile-apk-release-qa`, `ar-pose-delay`, `ar-optical-metrics`, `ai-binary-probability-scores` vérifiée sur Agent Toolkit 0.11.1 au commit `523e0e49f1f8b31658f267d4bbf9733318e4a02c`. Contrôle local facultatif avec Git et un clone privé autorisé. Aucun accès privé requis dans la CI publique.

## Reproduire depuis la racine

```powershell
$env:AGENT_TOOLKIT_DIR = 'D:\chemin\agent-toolkit'
python -B -m unittest discover -s tools/tests
python -B -m unittest discover -s server/tests
python -B tools/check_toolkit.py
```

Sur Windows, Python 3.11.1 et Git. Les quatre contrôles lisent les modules déclarés au commit épinglé, puis les témoins locaux en mode bibliothèque. Aucune découverte de session. Les scores reposent sur des paires fictives fixées dans le test. Aucune collecte, utilisation de caméra, lecture de visite, exécution de modèle, intervention sur le serveur ou mise à jour privée.

| Contrôle | Critère et résultat |
|---|---|
| Métadonnées de paquet | Trois sorties synthétiques de aapt et apksigner. Même empreinte fictive, même code et même version. Pas de validation d’un signataire réel par ce test. |
| Délai de pose | Cinq délais de 1 à 600 ms, résultats identiques sur dix poses simulées. |
| Optique | Trois recouvrements et trois instants de mesure du flou, égalité exacte. |
| Scores | Six séries, Brier identique, AUC identique si les deux classes existent. Pour une classe unique, le témoin utilise 0 et le rapport générique utilise null. Probabilité hors intervalle rejetée. |

Les 66 tests des outils et les 12 tests serveur passent avant et après. Les tests Android et du cœur restent dans les deux tâches CI obligatoires. Aucun changement de RC, aucune validation sur téléphone. Garder les contrôles historiques `check-package.py`, `check-delay.py`, `check-motion.py` et la fonction `performance` de `train-forecast.py`. Pour revenir à la procédure autonome, omettre la dernière commande.

La branche de travail part de `28cdce01f837a0b5ef5c11ad6e0e07ed6ab05e27`, commit de fusion de main dont l’arbre est identique à la base develop. Les anciennes PR par mode ne font pas partie de cette intégration.

## Maintenance

Le profil reste dans ce dépôt. Aucun changement de l’outil générique. Conserver les deux commandes, vérifier le catalogue, les tests et les écarts avant un changement de SHA. Aucune synchronisation automatique. La réversion de la PR retire uniquement le contrôle optionnel et sa documentation.
