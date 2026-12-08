# Morse Pro — apprendre le Morse (Android)

Application Android en Kotlin / Jetpack Compose pour apprendre le code Morse, conçue pour le
Samsung Galaxy S23 Ultra (fonctionne dès Android 8). Elle reproduit la carte « Morse Code »
du modèle **Morse Pro PCB** (voir `docs/Morse_Pro_PCB4.webp`) : un arbre de LED où chaque lettre
s'allume au bout du chemin de ses points et de ses traits.

## L'écran, de haut en bas

1. **Rectangle lumineux « Convention »** : rouge pour un trait (−), vert pour un point (•).
2. **Carte Morse Code** : l'antenne en haut, la branche des traits à gauche (T, M, O…), celle des
   points à droite (E, I, S, H…). Les LED du chemin de la lettre s'allument : rectangle = trait
   (rouge), rond = point (vert). Toucher une lettre de la carte la fait émettre.
3. **Écran couleur**
   - lignes 1 à 3 : le message, avec retour à la ligne automatique comme un SMS ; pendant
     l'émission, le caractère en cours est surligné en jaune ;
   - ligne 4 : ce que l'on tape (● vert, ▬ rouge), la lettre reconnue et un compteur de caractères ;
   - **appui long** : saisie d'un message libre, codé puis émis en Morse (accents retirés).
4. **Icônes de contrôle** : effacer un caractère, espace, tout effacer, écrire un message,
   émettre / arrêter, mode exercice 🎓, options ⚙.
5. **Manipulateur** : appui court = point, appui long = trait, avec ses LED rouge et verte.
   Une pause de 3 unités termine la lettre, une pause de 7 unités ajoute un espace.

## Mode exercice 🎓

L'application émet une lettre au hasard sans la révéler (la carte reste éteinte). On répond en la
tapant au manipulateur ou en la touchant sur la carte.

- Bonne réponse : « ✔ Bravo ! » et le chemin s'allume sur la carte.
- Erreur : « ✘ C'était A = •− (vous : E) », puis la bonne lettre est rejouée avec son chemin.
- L'écran affiche le niveau, le score et l'historique des réponses (vert/rouge).
- ↻ réécoute la lettre, 🗑 remet le score à zéro.
- Une lettre ratée revient plus souvent ; jamais deux fois la même lettre d'affilée.

| Niveau | Lettres |
|---|---|
| 1 | E T I A N M (1 à 2 signes) |
| 2 | + S U R W D K G O (jusqu'à 3 signes) |
| 3 | toutes les lettres |
| 4 | lettres et chiffres |

## Options ⚙

- **Visuel « Convention »** (rectangle lumineux) : activé par défaut.
- **Sonore** : tonalité de 400 à 1000 Hz.
- **Lumineux** : le flash arrière s'allume à chaque signal.
- **Vitesse** : 5 à 30 mots/min (méthode PARIS : 1 unité = 1200 / vitesse ms).
- **Niveau d'exercice** : 1 à 4.

Ces options valent pour le manipulateur, l'émission d'un message et le mode exercice. Le son et
le flash se coupent quand l'application passe en arrière-plan.

## Structure du code

```
app/src/main/java/com/morsepro/app/
├── MainActivity.kt          activité unique, plein écran
├── MorseViewModel.kt        manipulateur, émission, mode exercice
├── Settings.kt              options enregistrées
├── morse/
│   ├── MorseCode.kt         table Morse, normalisation du texte, durées
│   ├── PcbLayout.kt         position des LED et des pistes de la carte
│   └── Exercise.kt          niveaux, tirage des lettres, score
├── output/
│   ├── TonePlayer.kt        tonalité sinusoïdale en flux continu (sans clic)
│   └── TorchController.kt   flash arrière
└── ui/                      écran, carte, écran couleur, manipulateur, dialogues
```

Le logo (`res/drawable/ic_launcher_*.xml`) est un gros plan sur l'antenne entre T et E, généré à
partir des coordonnées de la carte : `python3 tools/gen_icon.py`.

## Construire

Ouvrir le dossier dans Android Studio, ou :

```
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
