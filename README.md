# Morse Pro — apprendre le Morse (Android)

Application Kotlin / Jetpack Compose pour smartphone (cible : Samsung Galaxy S23 Ultra, Android 8+),
inspirée de la carte « Morse Pro PCB » (voir `docs/Morse_Pro_PCB4.webp`).

## Écran (de haut en bas)
1. **Rectangle lumineux « Convention »** : rouge = trait (−), vert = point (•).
2. **Carte PCB** : reproduction du modèle ; les LED du chemin de la lettre s'allument
   (rectangle = trait, rouge ; rond = point, vert). Toucher une lettre la fait émettre.
3. **Écran LCD 2 × 18** : texte tapé (ligne 1) et code de la lettre en cours (ligne 2).
   **Appui long** → saisie d'un message, qui est codé et émis en Morse.
4. **Manipulateur** : appui court = point, appui long = trait (LED rouge/verte).
   Pause de 3 unités = fin de lettre, 7 unités = espace entre mots.

Boutons : effacer un caractère, espace, tout effacer, écrire un message, émettre / arrêter, options.

## Options (⚙)
Visuel « Convention » (activé par défaut), sonore (tonalité réglable), lumineux (flash arrière),
vitesse 5–30 mots/min. Elles valent pour le manipulateur comme pour l'émission d'un message.

## Construire
Ouvrir le dossier dans Android Studio, ou :
```
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
# Morse
