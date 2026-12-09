# AP-POC-001 — Qualification du téléphone cible

Date : 9 décembre 2026. **Statut : étude documentaire en cours ; GO conditionnel pour poursuivre la faisabilité, pas de GO de réalisation.** Aucun essai physique, code ou choix technologique effectué.

## Identification

Les captures du propriétaire indiquent Android 15 (AQ3A.240829.003), HyperOS 2.0.215.0.VNHEUXM et stockage total 256 Go. La correspondance du firmware avec le Redmi Note 13 4G NFC EEE (nom de code sapphiren) est fortement étayée par deux index de firmware ; le numéro de modèle exact reste à confirmer dans les informations détaillées. Aucune capture originale, nom d'appareil, identifiant ni donnée personnelle n'est publié.

## Capacité et état

| Capacité | Constat documentaire | État |
| --- | --- | --- |
| GPS | Xiaomi annonce GPS L1, GLONASS, BeiDou, Galileo. La précision réelle notamment en intérieur reste à mesurer. | Disponible sur la fiche du modèle présumé ; non testé. |
| Capteurs | Accéléromètre, boussole et gyroscope annoncés. | Disponible sur la fiche ; non testé. |
| Caméra | Caméra arrière avec capture vidéo annoncée jusqu'à 1080p/30 i/s. | Disponible sur la fiche ; non testé en AR. |
| ARCore | Le Redmi Note 13 4G NFC n'apparaît pas dans la liste officielle des modèles certifiés consultée ; le Redmi Note 13 Pro+ y figure. | Risque bloquant pour cette approche, à confirmer sur téléphone ; pas de NO GO global pour l'AR. |
| Suivi spatial 6DoF et sol | Présence de capteurs insuffisante pour démontrer suivi de translation et détection du sol. | Non démontré, critique. |
| Rendu 3D | Snapdragon 685, Adreno 610 selon Xiaomi ; 8 Go de RAM pour configuration française 256 Go annoncée, RAM effective à confirmer. | À mesurer sur appareil avec scène représentative. |
| Connectivité | LTE 4G et Wi-Fi annoncés. Le POC n'exige pas de 5G. | Compatible sur le papier. |
| Arrière-plan | Android 15 ; restrictions de démarrage et d'accès caméra/localisation selon permissions et état. HyperOS à qualifier spécifiquement. | Non démontré ; AP-POC-002. |

## Prochain contrôle

1. Confirmer le modèle et la RAM via Paramètres > À propos de l'appareil > Infos détaillées et spécifications. Ne pas transmettre IMEI, numéro de série ou autres identifiants.
2. Sur le téléphone cible, ouvrir la fiche officielle Google Play Services for AR : https://play.google.com/store/apps/details?id=com.google.ar.core . Relever si elle indique incompatibilité, installation/mise à jour possible ou service déjà présent. Ce contrôle ne démontre pas à lui seul un suivi AR fonctionnel ; une vérification d'éligibilité en exécution et une session réelle seraient nécessaires pour retenir ARCore.
3. Si l'incompatibilité est confirmée, comparer les approches de suivi visuel-inertiel et de détection de sol indépendantes d'ARCore avant tout arbitrage de matériel ou de périmètre. Une simple superposition GPS/gyroscope ne satisfait pas par elle-même les critères de positionnement stable.
4. Après autorisation, essai borné sur appareil : suivi stable lors d'une rotation et translation, placement au sol, puis rendu 3D représentatif. Ne pas commencer le développement du POC avant levée des inconnues critiques.

## Sources consultées

- https://xmfirmwareupdater.com/hyperos/sapphire/stable/OS2.0.215.0.VNHEUXM/ — correspondance du firmware.
- https://mirom.ezbox.idv.tw/en/phone/Sapphiren/ — corroboration variante NFC EEE.
- https://www.mi.com/fr/product/redmi-note-13/specs/ — fiche constructeur française.
- https://developers.google.com/ar/devices — liste de certification ARCore.
- https://developers.google.com/ar/develop/java/enable-arcore — contrôle d'éligibilité à l'exécution.
- https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start — restrictions Android.

AP-POC-001 reste en cours. Aucun achat, changement d'appareil ni choix d'architecture décidé.
