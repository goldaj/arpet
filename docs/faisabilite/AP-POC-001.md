# AP-POC-001 — Qualification du téléphone cible

Date : 9 décembre 2026. **Statut courant : GO documentaire conditionnel pour Google Pixel 8a, en validation sur appareil réel à réception. Développement autorisé avant réception.** Contrôle du Play Store réalisé sur le téléphone ; aucun essai de suivi AR, code ou choix technologique effectué.

## Historique — qualification du Redmi Note 13

Les captures du propriétaire indiquent Android 15 (AQ3A.240829.003), HyperOS 2.0.215.0.VNHEUXM et stockage total 256 Go. La correspondance du firmware avec le Redmi Note 13 4G NFC EEE (nom de code sapphiren) est fortement étayée par deux index de firmware ; les nouvelles captures confirment le modèle commercial 23124RA7EO (Redmi Note 13 4G NFC), le Snapdragon 685 et 8 Go de RAM physique plus 4 Go d'extension virtuelle. Aucune capture originale, nom d'appareil, identifiant ni donnée personnelle n'est publié.

## Capacité et état

| Capacité | Constat documentaire | État |
| --- | --- | --- |
| GPS | Xiaomi annonce GPS L1, GLONASS, BeiDou, Galileo. La précision réelle notamment en intérieur reste à mesurer. | Disponible sur la fiche du modèle présumé ; non testé. |
| Capteurs | Accéléromètre, boussole et gyroscope annoncés. | Disponible sur la fiche ; non testé. |
| Caméra | Caméra arrière avec capture vidéo annoncée jusqu'à 1080p/30 i/s. | Disponible sur la fiche ; non testé en AR. |
| ARCore | Le Redmi Note 13 4G NFC n'apparaît pas dans la liste officielle des modèles certifiés consultée ; le Redmi Note 13 Pro+ y figure. | Incompatibilité confirmée : la fiche Services Google Play pour la RA affiche « Votre appareil n’est pas compatible avec cette version » sur le téléphone cible. NO GO pour une dépendance à ARCore sur ce téléphone ; pas de NO GO global pour l'AR. |
| Suivi spatial 6DoF et sol | Présence de capteurs insuffisante pour démontrer suivi de translation et détection du sol. | Non démontré, critique. |
| Rendu 3D | Snapdragon 685, Adreno 610 selon Xiaomi ; 8 Go de RAM physique et 4 Go d’extension virtuelle confirmés par les paramètres. | À mesurer sur appareil avec scène représentative. |
| Connectivité | LTE 4G et Wi-Fi annoncés. Le POC n'exige pas de 5G. | Compatible sur le papier. |
| Arrière-plan | Android 15 ; restrictions de démarrage et d'accès caméra/localisation selon permissions et état. HyperOS à qualifier spécifiquement. | Non démontré ; AP-POC-002. |

## Contrôles historiques (Redmi)

1. **Fait :** modèle, CPU et RAM confirmés via les paramètres.
2. **Fait :** contrôle de la [fiche officielle Google Play Services for AR](https://play.google.com/store/apps/details?id=com.google.ar.core) : incompatibilité affichée sur l'appareil. Aucun contournement de certification proposé.
3. Si l'incompatibilité est confirmée, comparer les approches de suivi visuel-inertiel et de détection de sol indépendantes d'ARCore avant tout arbitrage de matériel ou de périmètre. Une simple superposition GPS/gyroscope ne satisfait pas par elle-même les critères de positionnement stable.
4. Après autorisation, essai borné sur appareil : suivi stable lors d'une rotation et translation, placement au sol, puis rendu 3D représentatif. Cette condition historique a été révisée : le propriétaire accepte la réalisation avant réception du Pixel 8a.

## Sources consultées

- https://xmfirmwareupdater.com/hyperos/sapphire/stable/OS2.0.215.0.VNHEUXM/ — correspondance du firmware.
- https://mirom.ezbox.idv.tw/en/phone/Sapphiren/ — corroboration variante NFC EEE.
- https://www.mi.com/fr/product/redmi-note-13/specs/ — fiche constructeur française.
- https://developers.google.com/ar/devices — liste de certification ARCore.
- https://developers.google.com/ar/develop/java/enable-arcore — contrôle d'éligibilité à l'exécution.
- https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start — restrictions Android.

État historique avant arbitrage : ticket en cours, aucun changement de cible alors décidé.

## Arbitrage matériel — candidats au 9 décembre 2026

À la demande du propriétaire, recherche d'appareils Android abordables. Les trois modèles ci-dessous sont listés par Google comme compatibles ARCore et Depth API. Certification documentaire, non validation du POC ni décision d'achat. Prix indicatifs issus des résultats marchands consultés, variables, sans engagement d'achat.

| Modèle | Prix repéré | Appréciation |
| --- | --- | --- |
| Pixel 8a reconditionné | env. 227 € (refurbed) | Préférence proposée : Tensor G3, 8 Go RAM, sept ans de mises à jour depuis la sortie 2024. |
| Galaxy A53 5G reconditionné | env. 158 € (rebuy) | Option économique pour un appareil de test ; plus ancien, durée de support et batterie à vérifier. |
| Galaxy A17 5G neuf | env. 203 € (Darty, 128 Go/4 Go RAM) | Option neuve ; marge mémoire et graphique plus limitée. |

Sources : [liste officielle ARCore](https://developers.google.com/ar/devices?hl=fr), [spécifications Pixel](https://support.google.com/pixelphone/answer/7158570?hl=fr), [durée des mises à jour Pixel](https://support.google.com/pixelphone/answer/4457705?hl=fr), [offre Galaxy A17 5G](https://www.darty.com/nav/achat/telephonie/telephone_mobile/mobile/samsung_a17_5g_128gb_noir.html?ofmp=1581035523), [identification du Redmi NFC](https://miuirom.org/phones/redmi-note-13-nfc).

État historique avant arbitrage : le Redmi Note 13 restait la cible. Possibilité d'emprunter un appareil certifié pour éviter un achat prématuré ; à défaut, comparer les approches indépendantes d'ARCore sur le Redmi. Aucune décision d'achat ni de moteur n'était alors actée.

## Arbitrage courant du 9 décembre 2026

Le propriétaire demande de partir du principe qu'il disposera prochainement d'un **Google Pixel 8a**, nouvelle cible prévue du POC ; il autorise les développements avant réception et reporte les essais physiques. Ne plus chercher de contournement pour le Redmi dans le périmètre actif. Le POC est limité au premier plan ; aucune validation d'un service d'arrière-plan requise.

- [Liste officielle ARCore](https://developers.google.com/ar/devices) : Pixel 8a certifié et compatible Depth API. Ce constat est documentaire, pas un choix de moteur ou une validation de performance.
- [Émulateur Android ARCore](https://developers.google.com/ar/develop/java/emulator) : permet de tester des scénarios simulés avec image x86/x86_64 et VirtualScene ; ne remplace pas les essais terrain ni mesures du GPU réel.
- À réception : confirmer l'appareil et l'OS, disponibilité de Google Play Services for AR, lancer l'application, éprouver suivi 6DoF, sol, GPS et rendu 3D représentatif. Mesurer les performances en conditions réelles ; aucun essai effectué à ce jour sur Pixel.

**AP-POC-001 : En validation, GO conditionnel pour avancer.** Aucun achat ni réception constatés, aucune technologie sélectionnée par cette décision.
