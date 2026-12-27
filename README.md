# Neon Bounce — Jeu Mix

Prototype de jeu mobile Android natif, avec une mécanique originale mélangeant rebonds automatiques, orientation tactile et obstacles mobiles.

## Concept

- Le personnage rebondit automatiquement sur les plateformes.
- Le joueur fait glisser son doigt horizontalement pour diriger les sauts.
- Le monde défile vers le bas lorsque le personnage monte.
- Les plateformes rétrécissent et se mettent à bouger avec la difficulté.
- Des obstacles apparaissent après les premiers écrans de progression.
- Une chute ou une collision termine la partie.

## Contrôles

- **Touchez** l’écran pour commencer, reprendre ou rejouer.
- **Glissez** le doigt vers la gauche ou la droite pour diriger le personnage.
- **Relâchez** pour laisser le personnage conserver son élan horizontal.

## Fonctionnalités

- Rendu 2D néon avec `Canvas`, sans moteur de jeu externe.
- Score basé sur la hauteur et record local persistant.
- Difficulté progressive, plateformes mobiles et obstacles.
- Retour haptique lors des rebonds et des collisions.
- Pause automatique lorsque l’application passe en arrière-plan.
- Interface adaptable aux différentes tailles et orientations d’écran.

## Stack technique

- Kotlin 1.9.24
- Android Gradle Plugin 8.5.2
- Gradle 8.7
- `minSdk 24`, `targetSdk 34`, compilation avec Android SDK 34
- Moteur de jeu en Kotlin pur, isolé du rendu Android et couvert par des tests JUnit

## Compilation et tests

Prérequis : JDK 17 et Android SDK 34.

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

L’APK debug est généré dans `app/build/outputs/apk/debug/app-debug.apk`. Les fichiers de build et `local.properties` ne sont pas versionnés.

## Structure

- `app/src/main/java/com/thristannn/jeumix/MainActivity.kt` : activité plein écran et cycle de vie.
- `app/src/main/java/com/thristannn/jeumix/game/GameEngine.kt` : physique, collisions, score et génération du monde.
- `app/src/main/java/com/thristannn/jeumix/game/GameView.kt` : rendu, contrôles tactiles et écrans de jeu.
- `app/src/test/java/com/thristannn/jeumix/game/GameEngineTest.kt` : tests unitaires et simulation étendue.
