# Recette POC — exécution et preuves

> Pour la [version candidate Android](ESSAIS_RC3.md), voir aussi la [séquence de contrôle](DIAGNOSTIC.md#campagne-100-rc3-du-12-décembre-2026). Les critères du POC ci-dessous restent historiques.

Complément du 12 décembre 2026 pour [l’APK unifié](UNIFIED.md) · [Parcours A à F, mesures et état des vérifications](audit/README.md#recette-sur-appareil). La suspension et le masquage de T09 visent ARCore. En Lite, la perte des repères visuels seule conserve le flux et le compagnon dans son repère estimé. La preuve sur un mode ne valide pas les autres.

**Priorité sur le téléphone existant**. Commencer par Lite sur Redmi. Les conditions Pixel ci-dessous concernent ARCore. Les [résultats du 12 décembre](REPRISE.md) distinguent calculs, émulation, validation sur appareil et avis artistique.

## Conditions

- Artefact debug identifié par commit, version et run CI ; appareil compatible ARCore, OS et version Services Google Play pour la RA relevés.
- Zone dégagée et bien éclairée, pas de circulation, ne pas filmer de tiers. Noter les conditions de suivi et d'éclairage sans conserver de coordonnées, ni publier de vidéo de caméra.
- Aucun objectif de 60 FPS ou budget de triangles n'a été validé. Mesurer la cadence et le temps de rendu ; fixer les seuils avec le propriétaire après premières mesures.

| ID | Vérification | Preuve attendue |
| --- | --- | --- |
| T01 | Installation et lancement du build sur Pixel 8a ; permissions caméra et localisation | App installée, services AR disponibles ; refus propre, pas de crash |
| T02 | Détection du sol intérieur et extérieur | Apparition automatique sur surface horizontale réelle ; vérifier que la surface n'est pas une table |
| T03 | Modèle unique de 48 cm nominal, pelage, yeux, sans appendices | Comparaison au brief visuel et objet de taille connue ; candidat procédural non encore final |
| T04 | Rotation caméra sans translation | Pose monde stable, pas de rattrapage induit uniquement par orientation |
| T05 | Propriétaire immobile | Attente, respiration, clignement, repos et petits rebonds ; destination dans zone 0,9 à 1,65 m |
| T06 | Éloignement progressif | Rattrapage dès 1,75 m, reprise vers 1,25 m, pas de destination volontaire hors 2 m |
| T07 | Promenade de dix minutes | Suivi crédible et reprise ; tester la dérive lors des changements d'ancre, intérieur/extérieur ; noter dépassements transitoires |
| T08 | Six intentions d'animation | Rebonds normal/rapide, respiration, clignement, tassement, aplatissement ; pas de glissement gênant |
| T09 | Perte de sol ou suivi, reprise | Animal masqué, déplacements suspendus ; reprise du même placement ou relance explicite après perte définitive |
| T10 | Changement d'application et retour | Caméra/GPS/simulation suspendus, reprise propre ; aucune activité métier en arrière-plan |
| T11 | Arrêt effectif et nouveau lancement | Nouveau compagnon réinitialisé ; aucune restauration de l’état du monde. Les fichiers de diagnostic locaux subsistent |
| T12 | Wi-Fi, réseau mobile, absence de réseau après initialisation | Pas de dépendance à un LAN ou serveur applicatif ; ARCore peut nécessiter Internet pour installation/vérification |
| T14 | Retard transitoire au-delà de 2 m et proximité du propriétaire | Rattrapage visible si cadré et suivi fiable ; retour sans téléportation ; retrait et pas de trajectoire à travers la position estimée |
| T13 | Performances et chauffe | Mesures sur téléphone : cadence, temps de frame, mémoire, interruptions, température ; pas de seuil inventé |

Les paramètres numériques de vitesse, amplitude, temporisation et réapparition sont des réglages de départ ; ils peuvent évoluer lors des essais. Un sol non détecté bloque les déplacements. ARCore ne classe pas sémantiquement les sols dans l'approche actuelle et peut identifier une autre surface horizontale. L’occlusion reste hors périmètre. Lite expérimente le contournement de zones probables par parallaxe sans reconnaissance sémantique du mobilier.

## État de validation

La [fiche de reprise](REPRISE.md) consigne les vérifications JVM, le rendu et les parcours Android émulés. Les contrôles physiques T01 à T14 restent à faire sur les appareils concernés. Les dix minutes jouées par le moteur sur sol synthétique ne valident pas T07. Les écarts, l’artefact et les limites sont à relever séparément pour chaque essai.
