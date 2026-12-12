# Assistance au suivi Lite sur serveur privé

**12 décembre 2026 · AP-V1-09 · [Comparaison de la RC5 avec le service actif](ESSAIS_RC5.md#comparaison-avec-le-vps-réel) · [résultats et limites](ESSAIS_V1.md) · [service et protocole au commit 4ba2a41](https://github.com/goldaj/arpet/tree/4ba2a41943f4ea070defb991a860dd207c8f6234/server)**

## Utilisation

La version privée active **Aide du VPS** par défaut. L’interrupteur se trouve sur l’accueil et dans Réglages en Lite. Connecter le téléphone au réseau Tailscale du propriétaire. **Tester** envoie deux fois une trajectoire synthétique contenant une erreur volontaire de 6,5 cm et contrôle la réponse. Le temps affiché est celui du second échange. Le test ne demande aucun accès caméra. Une liaison fonctionnelle ne prouve pas qu’une correction améliore la pose physique.

- **Local** indique le suivi sur le téléphone. La compilation publique ne contient ni destination ni certificat privé de déploiement.
- **VPS en attente** peut indiquer que la série de mouvements est encore trop courte, que le téléphone est immobile ou que la liaison se prépare.
- **VPS** avec une durée indique une réponse récente. Les compteurs, le motif de décision et la correction effectivement affichée figurent dans les [mesures](DIAGNOSTIC.md).
- **VPS indisponible** laisse la caméra fonctionner. Une reprise est tentée en cas de mouvement, avec un délai croissant de 1 à 16 s. La désactivation ou la sortie du mode ferme la connexion.

Le logiciel ne demande ni réseau Wi-Fi local ni localisation pour ce calcul. Le réseau privé utilise une [adresse propre au réseau Tailscale](https://tailscale.com/kb/1033/ip-and-dns-addresses). Une absence de connectivité limite la disponibilité de l’aide.

## Données et traitement

Le téléphone conserve l’orientation et le rendu. Le calcul à distance réexamine des **positions relatives** de la caméra en tenant compte des accélérations. L’application peut ainsi détecter un décalage après une perte de confiance. Un décor sans détail, une hauteur initiale fausse ou un déplacement mal mesuré peuvent encore tromper les deux calculs.

1. [PoseWindow](../app/src/lite/java/fr/arpet/app/lite/PoseWindow.java) conserve de 6 à 24 observations sur 3,5 s maximum. Chaque fenêtre requiert quatre mesures visuelles assez sûres. Deux observations sont espacées de 80 à 360 ms. Un trou inertiel ou une discontinuité de repère annule la fenêtre.
2. Chaque message ARP2 contient une génération, un numéro, un instant relatif et une suite de 11 nombres par observation. Ces nombres représentent le temps relatif, les trois écarts de position à la dernière mesure, la confiance et les six composantes des intégrales d’accélération. Taille maximale de 1 088 octets avant TLS. La pose d’origine reste côté téléphone.
3. [Le solveur](../server/refine.py) ajuste la trajectoire selon l’incertitude visuelle et les variations de vitesse. Il recherche aussi une rupture de position après une perte de confiance. Il retire le mouvement connu par les capteurs, estime une trajectoire à partir d’au moins cinq mesures cohérentes et vérifie que le décalage reste cohérent après la rupture. Ce contrôle rejette une erreur isolée ou un retour déjà résolu. La réponse ARR2 de 64 octets donne la correction, la confiance, le résidu, la vitesse terminale et la durée du calcul. Le service sait encore répondre au premier format expérimental.
4. [PoseAdjustment](../app/src/lite/java/fr/arpet/app/lite/PoseAdjustment.java) contrôle la génération, l’ordre et la fraîcheur. Une observation de plus de 480 ms par rapport à l’image ou de 650 ms par rapport à l’horloge du téléphone est refusée. Le contrôle utilise les temps du téléphone. Un échange parvenu à temps peut encore être incohérent ou sous le seuil de bruit. La RC2 retient le plus élevé entre 9 mm et 1,8 fois le résidu. Au-delà de 190 ms de retard sur l’image, elle y ajoute 5,5 mm par tranche de 100 ms, au prorata du retard supplémentaire. Le gain démarre progressivement au-dessus de ce seuil.
5. Pour une réponse utile, le client applique une fraction du décalage, plafonnée à 11,5 cm. À chaque image, la vitesse terminale et les mesures inertielles postérieures à la demande servent à retirer la part déjà rattrapée localement. Le contrôle peut réduire cette correction pendant son extinction. Il ne crée jamais de déplacement supplémentaire. La cible de recalage expire après 245 ms sans réponse admissible. Sur support immobile, la position affichée reste tenue. Le point fixe, les obstacles, la mémoire visuelle et le centre de marche ne reçoivent pas cette translation.

Le serveur traite chaque fenêtre en mémoire. Aucun cliché, extrait vidéo, journal, nom du compagnon, identifiant du téléphone ou position GPS n’entre dans le protocole. Les déplacements relatifs sont néanmoins des données de mouvement. Le service ne conserve pas ces séries, ne produit pas de jeu d’entraînement et ne réalise pas d’apprentissage. Les métadonnées réseau et l’état du service peuvent relever de l’administration du système. La copie vers Drive est une action distincte.

## Exploitation

- [Installation](../server/install.sh) et [unité systemd](../server/arpet-pose.service) dédiées. Le processus Python utilise la bibliothèque standard, un compte dynamique et des fichiers en lecture seule. La liaison TLS est limitée à l’adresse du réseau privé et à des clients admis. La vérification s’appuie sur le certificat public prévu et le nom d’hôte de la liaison. Voir les [précautions Android sur TLS](https://developer.android.com/privacy-and-security/security-ssl).
- Les limites configurées sont de 12 % d’un cœur, 48 Mio au seuil de pression, 80 Mio au maximum et huit tâches. Le service attend au moins 65 ms entre deux calculs d’une même connexion. Voir les [paramètres de ressources de systemd](https://www.freedesktop.org/software/systemd/man/latest/systemd.resource-control.html). Les autres services du serveur gardent leurs propres configurations et cycles de vie.
- Avant déploiement, exécuter `python3 -B -m unittest discover -s server/tests`, contrôler l’archive du commit et réexécuter les tests sur la machine cible. Depuis le répertoire `server/` de cette copie vérifiée, passer au script d’installation la révision Git, l’adresse privée du serveur puis les adresses privées admises séparées par des virgules. Conserver ces valeurs hors dépôt. Le script compare les fichiers si la version existe déjà. Il réutilise le certificat si son adresse et sa validité conviennent.
- Contrôler `systemctl is-active arpet-pose`, la révision active, les plafonds, puis **Tester** avant la distribution. Pour un retour, réinstaller l’archive vérifiée d’une révision compatible avec le client. Si la révision du serveur précède ARP2, l’APK V1 repasse en local.
- Le certificat créé à la première installation est valable 730 jours. Le contrôle d’installation exige au moins une semaine de validité restante. Anticiper son renouvellement avant l’échéance ou le changement d’adresse. Préparer séparément la paire suivante, son certificat public pour l’APK privé et une mise à jour signée compatible. Conserver hors Git le matériel de retour, basculer le seul service AR Pet puis tester. Les anciens clients liés au certificat précédent continuent en local après la rotation.

## Étude initiale conservée

Les sections suivantes décrivent la proposition et les mesures en 0.9.6 et 0.9.7, avant la demande de mise en service immédiate. La reconnaissance de lieux sur serveur et l’apprentissage restent des pistes ouvertes.

Le téléphone continue à calculer la caméra et à dessiner à son rythme. En parallèle, un serveur pourrait réexaminer plusieurs angles déjà acquis, reconnaître une zone ou recalculer la trajectoire sur une fenêtre plus longue. Une réponse peut encore être utile après plusieurs images si elle apporte une information fiable sur une vue précise. L’apprentissage sur des sessions antérieures reste une seconde piste indépendante.

### Que représente le délai sur l’essai intérieur ?

Le [calcul hors ligne](../tools/check-delay.py) lit la prise de 0.9.6. Pour chaque pose alignée distincte, il relève le déplacement 3D de la caméra estimée et l’angle entre les axes optiques à la première vue disponible après le délai, avec 55 ms de tolérance. Il exclut les franchissements de réinitialisation, de réglage de hauteur, de changement de flux et les trous de plus de 150 ms.

| Délai simulé | Paires | Déplacement médian | 95e centile | Angle médian | 95e centile |
| --- | ---: | ---: | ---: | ---: | ---: |
| 100 ms | 5 202 | 1,9 cm | 15,1 cm | 2,4° | 8,6° |
| 300 ms | 5 157 | 5,8 cm | 30,6 cm | 5,4° | 20,1° |
| 600 ms | 5 102 | 10,8 cm | 45,9 cm | 9,2° | 33,2° |

Reproduire avec `python tools/check-delay.py JOURNAL.jsonl.gz --video 1 --delay 100 300 600`. Le journal reste local. Ces écarts incluent le mouvement et les erreurs du suivi. Ils montrent ce qu’une réécriture brute de la pose risque de perdre même lorsque les deux calculs s’accordent sur le passé. La latence réseau, le gain de précision et les ressources du serveur restent inconnus. Les durées et tolérances de cette expérience ne sont pas des objectifs approuvés.

### Comment exploiter une réponse en retard

1. **Dater la vue sur le téléphone.** Conserver une histoire courte de poses, orientations, pas, hauteurs et références. Indexer les requêtes par session, génération du repère, numéro de vue et instant monotone de capture. Le serveur renverrait la même clé. Inutile de soustraire l’heure du serveur de celle du téléphone.
2. **Demander une seconde mesure quand elle peut être meilleure.** Donner la priorité aux retours sur une zone, aux incohérences d’échelle et aux vues avec parallaxe. Soumettre d’abord des correspondances et mesures choisies. Des images peu informatives ou sans référence métrique peuvent rester ambiguës même avec davantage de calcul. Le partage d’une vidéo de diagnostic ne déclenche aucun envoi à un serveur.
3. **Vérifier la cohérence.** Comparer la proposition du serveur à la pose locale de la même exposition. Vérifier l’accord sur plusieurs vues, la dispersion des repères, la reprojection et la compatibilité avec les capteurs. Rejeter les réponses en double, contradictoires, antérieures au dernier recalage déjà incorporé ou étrangères au repère. Ignorer une réponse si l’historique requis a expiré.
4. **Reporter le changement jusqu’au présent.** Pour une pose rigide caméra vers monde, si les repères et l’échelle sont compatibles, un candidat est `T_corrigée(maintenant) = T_serveur(t) × inverse(T_locale(t)) × T_locale(maintenant)`. Une fusion avec historique peut aussi reprendre l’état au temps t et rejouer les incréments acceptés, sans ajouter deux fois les mêmes pas. Toute correction d’échelle exige une vérification distincte.
5. **Éviter le saut visible.** Appliquer la correction progressivement, garder le point et le cap du compagnon en Fixe. Réévaluer les observations locales liées aux poses révisées avant d’en tirer un obstacle. Une absence de réponse ne doit bloquer ni le rendu, ni les capteurs, ni la caméra.

### Expérience à mener avant une intégration

D’abord produire des propositions en parallèle sans les appliquer. Sur des trajets où l’appui réel est mesurable, comparer le suivi actuel, la correction datée et le résultat hors ligne. Mesurer erreur d’appui en pixels et sur marque au sol, faux retours, sauts entre images, délai de bout en bout, données transférées et chauffe. Inclure une coupure réseau, des paquets inversés et des changements de hauteur. N’envisager une activation que si le bilan des mouvements difficiles et des erreurs extrêmes est favorable.

Un exemple de combinaison d’une odométrie locale, d’une localisation distante et d’un filtre à état retardé est décrit par [Ding et coll.](https://arxiv.org/abs/1903.03968). [VIO-APR](https://arxiv.org/abs/2308.05394) examine l’utilisation du suivi inertiel et visuel local pour évaluer la fiabilité des corrections en réalité augmentée. Ces travaux portent sur d’autres systèmes. Les méthodes, le calcul disponible et les résultats doivent être évalués séparément pour Lite.

**État de la 0.9.7.** Seul le calcul local des écarts est disponible. L’APK conserve son fonctionnement sans permission Internet. Aucune connexion au VPS, installation, suppression de service, transmission de mesures ou dépense. Toute expérience ultérieure devra isoler les ressources du service de production existant.
