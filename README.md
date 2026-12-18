# FPI – Football Performance Intelligence

Application Android (Kotlin, Jetpack Compose, Material 3) d'analyse de performance footballistique
**fondée exclusivement sur la saisie manuelle et la simulation**. Aucune fonctionnalité de GPS, géolocalisation,
tracking, vidéo, caméra, capteur ou montre connectée n'est utilisée ni prévue.
L'application fonctionne **100 % hors connexion** : aucun serveur, aucune permission Internet, aucune donnée ne quitte l'appareil
(sauf partage volontaire d'un PDF par le joueur).

## Ouvrir le projet dans Android Studio

1. *File → Open…* puis choisir le dossier `FPI` (celui qui contient `settings.gradle.kts`).
2. Laisser Gradle se synchroniser (JDK 17 ou plus ; Android Studio embarque le sien).
3. Choisir la configuration `app` et un appareil (émulateur API 26+), puis *Run*.

En ligne de commande (Windows) :

```powershell
.\gradlew.bat :engine:test               # 55 tests du moteur de calcul
.\gradlew.bat :app:testDebugUnitTest     # tests unitaires de l'app
.\gradlew.bat :app:assembleDebug         # APK : app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat :app:connectedDebugAndroidTest   # tests instrumentés (émulateur démarré)
```

En build *debug*, *Profil → Paramètres → Développement* propose « Charger un jeu de démonstration »
(12 simulations fictives, readiness, heatmaps) pour explorer tous les écrans. Ce bouton n'existe pas en release.

## Structure

| Dossier | Contenu |
|---|---|
| `engine/` | Moteur de calcul Kotlin pur, déterministe et testé : notes de match, indices FPI, readiness, heatmap, programmes, nutrition/allergènes, simulateur, assistant local |
| `app/` | Application Android : Room, DataStore, écrans Compose, PDF, notifications |
| `docs/` | Architecture, méthodologie des calculs, préparation Google Play |

Voir `docs/ARCHITECTURE.md` et `docs/METHODOLOGIE.md`.
