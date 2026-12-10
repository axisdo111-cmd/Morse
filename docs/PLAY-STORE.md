# Publier Morse Pro sur Google Play

Ce guide accompagne le dossier `fastlane/metadata/android/fr-FR/`, qui contient toute la fiche
Play Store. Les textes se copient-collent dans la Play Console (ou s'envoient avec `fastlane supply`).

## 1. Ce qui est prêt

| Élément Play Console | Fichier | Contrôle |
| --- | --- | --- |
| Nom de l'appli | `title.txt` | 22 caractères (max. 30) |
| Description courte | `short_description.txt` | 76 caractères (max. 80) |
| Description complète | `full_description.txt` | ≈ 3 000 caractères (max. 4 000) |
| Notes de version 1.0.0 | `changelogs/1.txt` | 323 caractères (max. 500) |
| Icône de l'appli | `images/icon.png` | 512 × 512, PNG 32 bits |
| Image de présentation | `images/featureGraphic.png` | 1024 × 500, PNG 24 bits |
| Captures téléphone | `images/phoneScreenshots/1…7_*.png` | 7 captures 1080 × 1920 (min. 2, max. 8) |

Captures, dans l'ordre : émission d'un message (chemin de J), manipulateur (SOS puis L en cours),
réception à la caméra, exercice réussi, mémo OTAN, saisie d'un message, menu Réception.
L'icône et l'image de présentation se régénèrent avec `python3 tools/generate_store_graphics.py`.

## 2. Créer la clé d'envoi (une seule fois)

Google Play signe l'appli avec sa propre clé (« signature d'application par Google Play ») ;
vous signez seulement les envois avec une **clé d'envoi**. À créer une fois, **hors du dépôt** :

```bash
keytool -genkeypair -v -keystore ~/cles-android/morse-pro-upload.jks \
  -alias morse-pro -keyalg RSA -keysize 4096 -validity 10000
```

Puis créer `keystore.properties` à la racine du projet (ignoré par git, comme `*.jks`) :

```properties
storeFile=/home/daniel/cles-android/morse-pro-upload.jks
storePassword=VOTRE_MOT_DE_PASSE
keyAlias=morse-pro
keyPassword=VOTRE_MOT_DE_PASSE
```

**Sauvegardez le fichier `.jks` et son mot de passe** (clé USB, gestionnaire de mots de passe).
En cas de perte, la clé d'envoi peut être réinitialisée par le support Google, mais c'est long.

## 3. Construire le paquet à envoyer

```bash
./gradlew bundleRelease
```

Résultat : `app/build/outputs/bundle/release/app-release.aab` (≈ 5 Mo), signé avec la clé d'envoi.
Version 1.0.0 (versionCode 1). Pour chaque mise à jour, augmenter `versionCode` et `versionName`
dans `app/build.gradle.kts`, et ajouter `changelogs/<versionCode>.txt`.

La version release est optimisée (R8) : elle a été essayée sur l'émulateur (manipulateur,
réception micro et caméra) sans erreur. Permissions déclarées : **micro** (`RECORD_AUDIO`) et
**caméra** (`CAMERA`) seulement. La permission réseau ajoutée par une bibliothèque de CameraX
est retirée.

## 4. Créer l'appli dans la Play Console

*Tous les apps → Créer une application*

- Nom : **Morse Pro : code Morse** ; langue par défaut : **français – fr-FR**
- Application (pas un jeu) ; **gratuite**
- Accepter les règles du programme pour les développeurs et les lois d'exportation des États-Unis

## 5. Fiche Play Store principale

*Développer l'audience → Présence sur le Play Store → Fiche principale*

- Textes et images : ceux du dossier `fr-FR` (voir tableau du §1)
- Catégorie : **Éducation** ; tags proposés : Éducation, Référence, Outils
- E-mail de contact : **developpeur@moncv.net**
- Site web : l'adresse de la page WordPress Morse Pro (par ex. `https://moncv.net/morse-pro/`)

## 6. Contenu de l'appli : réponses aux questionnaires

*Règles et programmes → Contenu de l'application*

| Rubrique | Réponse |
| --- | --- |
| Règles de confidentialité | URL de la page WordPress, par ex. `https://moncv.net/morse-pro/confidentialite/` (elle mentionne déjà le micro et la caméra) |
| Accès à l'appli | **Toutes les fonctionnalités sont disponibles sans restriction** (pas de compte) |
| Annonces | **Non**, l'appli ne contient pas d'annonces |
| Identifiant publicitaire | **Non**, l'appli ne l'utilise pas |
| Classification du contenu | Catégorie « Toutes les autres applications » ; répondre **Non** à toutes les questions (violence, peur, sexualité, jeux d'argent, langage, drogues, achats, échanges entre utilisateurs, localisation partagée) → classement attendu : **3 ans et plus / PEGI 3** |
| Public cible | **13 ans et plus** conseillé (voir ci-dessous) ; l'appli ne vise pas spécialement les enfants |
| Applis d'actualités | Non |
| Applis gouvernementales | Non |
| Fonctionnalités financières | Aucune |
| Santé | Aucune fonctionnalité de santé |

**Public cible** : inclure les moins de 13 ans fait entrer l'appli dans le programme « Famille »,
avec des règles plus strictes et un examen plus long, surtout avec le micro et la caméra.
« 13 ans et plus » n'empêche personne de l'installer.

### Sécurité des données

- *Votre application collecte-t-elle ou partage-t-elle des données utilisateur des types requis ?*
  → **Non**.
- Pourquoi c'est exact : Google ne compte pas comme « collectées » les données traitées
  **uniquement sur l'appareil** sans être envoyées. Morse Pro n'a pas l'accès Internet ; le son
  du micro et l'image de la caméra sont analysés en direct sur le téléphone puis oubliés ; les
  options restent dans l'appareil.
- Les questions suivantes (chiffrement, suppression des données) disparaissent avec cette réponse.

### Permissions sensibles

Micro et caméra ne demandent **aucune déclaration spéciale** (ce n'est pas le cas des SMS, du
journal d'appels ou de la localisation en arrière-plan). La fiche explique leur rôle, et
l'appli ne les demande qu'au premier usage de la réception.

## 7. Tester, puis publier

- **Compte personnel créé après le 13 novembre 2023** : Google exige d'abord un **test fermé**
  avec au moins **12 testeurs** inscrits **pendant 14 jours d'affilée**, avant de pouvoir
  demander l'accès à la production. Vérifiez dans *Tableau de bord* si cette étape s'affiche
  pour votre compte. Le même compte que pour Solune peut servir aux deux applis.
- *Tester et publier → Tests → Test fermé* (ou *Production* si l'accès est ouvert) :
  créer une version, envoyer `app-release.aab`, coller les notes de `changelogs/1.txt`.
- Pays : tous, ou au moins les pays francophones (l'appli est en français).
- Envoyer pour examen : compter de quelques heures à quelques jours.

## 8. Après la publication

- Vérifier que la page de confidentialité WordPress est bien en ligne à l'adresse donnée.
- Ajouter le lien Google Play sur la page WordPress Morse Pro.
