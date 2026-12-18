# Architecture de FPI

## Vue d'ensemble

```
┌──────────────────────── app (Android) ────────────────────────┐
│  UI Compose (Material 3)  ──►  ViewModels (MVVM, StateFlow)   │
│        │                              │                       │
│        ▼                              ▼                       │
│  PdfExporter / PitchRenderer     FpiRepository (Flow)         │
│  Reminders (WorkManager)          │          │                │
│                                   ▼          ▼                │
│                            Room (SQLite)  DataStore            │
│                                   │                            │
│              Assistant (local) ───┤   aucun accès réseau       │
└───────────────────────────────────┼────────────────────────────┘
                                    ▼
                  engine (Kotlin pur, sans dépendance Android)
     rating · progress · readiness · heatmap · training · nutrition
              simulator · analysis · assistant
```

- **`engine`** : toute la logique métier et les formules, testables sur JVM (55 tests).
  Aucune dépendance Android ⇒ réutilisable et vérifiable.
- **`app`** : persistance, écrans, exports, notifications. Injection manuelle via `AppContainer` (`FpiApp.kt`).
  Un `Snapshot` combiné (profil, historique noté, readiness, heatmaps, rapport de progression, dernière analyse)
  alimente le tableau de bord et les écrans d'indices.
- **Tout est local** : aucun serveur, aucune connexion. L'assistant est un moteur déterministe sur l'appareil
  qui interprète uniquement les valeurs calculées (statistiques / interprétation / hypothèses séparées).

## Choix techniques

| Besoin | Choix | Raison |
|---|---|---|
| UI | Jetpack Compose + Material 3 | Spécification ; thème FPI (#123D2B, #16834A, #35A85B, #C9F0D5…) |
| Architecture | MVVM, Coroutines/Flow | Spécification ; état réactif |
| Base locale | Room 2.6 (schéma exporté dans `app/schemas`) | Hors connexion complet |
| Préférences | DataStore | Paramètres, notifications |
| Assistant | Moteur déterministe Kotlin (`engine/assistant`) | Hors connexion, aucun chiffre inventé, aucune clé d'API |
| PDF | `android.graphics.pdf.PdfDocument` | Natif, aucun service tiers ; partage via FileProvider |
| Graphiques / terrain | Canvas (Compose et `android.graphics`) | Rendu identique écran / PDF |
| Notifications | WorkManager, 1 passage/jour | Au plus une notification par jour, par catégorie activée |

## Données (Room)

`profile` (1 ligne) · `matches` (statistiques encodées `CLE=valeur;…` : seules les valeurs saisies existent) ·
`goals` · `readiness` (1 par jour) · `heatmaps` · `allergies` · `favorites` · `exercise_log` ·
`program_days` / `program_items` · `scenarios` (simulateur) · `chat_messages`.

## Sécurité, RGPD, mineurs

- Données uniquement sur l'appareil ; `allowBackup=false` et règles d'extraction excluant tout.
- Export JSON complet et suppression totale (compte + données) dans Paramètres.
- Aucune permission Internet : l'application ne communique avec aucun serveur.
- Seule permission : `POST_NOTIFICATIONS`. Aucune localisation, caméra ou capteur.
- Aucune clé d'API, aucun service tiers.
- Aucune transmission automatique à un club ou un entraîneur : le partage de PDF est toujours à l'initiative du joueur.
- Mineurs : volumes d'entraînement et durées plafonnés, objectif de sommeil 9 h, pas de régime d'affinement.

## Statut des fonctionnalités

Toutes les fonctionnalités du cahier des charges sont opérationnelles en local, à l'exception de :
- **Compte FPI Cloud / synchronisation multi-appareils** : affiché « non encore développé » (la v1 fonctionne avec un profil local).
## Préparation Google Play

1. Créer une clé de signature (*Build → Generate Signed Bundle*) et la conserver hors du dépôt.
2. `.\gradlew.bat :app:bundleRelease` (R8 activé : minification + réduction des ressources).
3. Fiche : catégorie Sport ; déclaration « Sécurité des données » : aucune donnée collectée ni partagée
   (l'application n'a pas d'accès Internet).
4. Public cible incluant des mineurs : respecter les règles Familles (pas de publicité, pas de collecte d'identité).
5. Politique de confidentialité à publier (stockage local uniquement, export, suppression).
6. Mentions dans la fiche : données simulées, indicateurs non médicaux.
