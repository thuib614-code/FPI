# Méthodologie des calculs FPI

Tous les calculs sont **déterministes** et réalisés par le module `engine` (Kotlin pur, testé).
L'assistant (exécuté sur l'appareil) n'effectue aucun calcul : elle interprète des valeurs déjà calculées.
Les mêmes formules sont réappliquées à chaque affichage (les notes sont recalculées depuis les statistiques brutes),
ce qui garantit des comparaisons historiques cohérentes.

## 1. FPI Match Rating (affiché sur 10)

> **Affichage sur 10.** Tous les calculs de ce document se font sur 100 (seuils compris). Dans l'application
> et les PDF, **toutes les notes et tous les indices** (Match Rating, catégories, sous-notes, régularité,
> Progress Index, Readiness) sont affichés sur 10 avec une décimale : 57,3/100 → 5,7/10 ; écarts : +4 → +0,4.
> Les objectifs portant sur une évaluation /10 se saisissent sur 10 (stockés ×10).

**Fichier :** `engine/.../rating/MatchRatingEngine.kt`, indicateurs dans `model/Metric.kt`.

1. **Indicateurs dérivés** des statistiques saisies : ratios (précision des passes, réussite des dribbles, duels,
   tirs cadrés, arrêts…), volumes ramenés à 90 minutes (passes clés, sprints, distance…), auto-évaluations /10.
   - Normalisation /90 avec un plancher de 30 minutes (pas d'extrapolation d'un temps de jeu très court).
   - Un ratio n'est calculé qu'avec un échantillon minimal (ex. dribbles tentés) : sinon « échantillon insuffisant ».
2. **Référentiels par poste** : chaque indicateur a un seuil « faible » et un seuil « excellent » par groupe de poste
   (GB, DC, latéral, MDC, MC, MOC, ailier, avant-centre), ajustés :
   - niveau (facteur 0,6 débutant → 1,3 professionnel) × difficulté (1,05 facile → 0,87 très difficile) ;
   - volumes /90 : seuils multipliés par ce facteur (divisés pour les indicateurs « moins = mieux ») ;
   - ratios : décalage de (facteur − 1) × 15 points ; valeurs absolues : décalage de (niveau − 1) × 10.
3. **Sous-note** = 100 × (valeur − faible) / (excellent − faible), bornée à 0–100.
4. **Note de catégorie** = moyenne des sous-notes disponibles pondérées par leur pertinence pour le poste (0 à 3).
5. **Note générale** = moyenne des catégories disponibles pondérées par poste :

| Poste | Technique | Physique | Tactique | Défensif | Offensif |
|---|---|---|---|---|---|
| Gardien | 25 % | 10 % | 25 % | 40 % | 0 % |
| Défenseur central | 20 % | 15 % | 20 % | 40 % | 5 % |
| Latéral | 20 % | 20 % | 20 % | 25 % | 15 % |
| Milieu défensif | 25 % | 15 % | 25 % | 30 % | 5 % |
| Milieu central | 30 % | 15 % | 25 % | 15 % | 15 % |
| Milieu offensif | 30 % | 10 % | 20 % | 5 % | 35 % |
| Ailier | 30 % | 20 % | 15 % | 5 % | 30 % |
| Avant-centre | 20 % | 15 % | 15 % | 5 % | 45 % |

6. **Données manquantes** : jamais pénalisées ni inventées ; elles sont exclues et font baisser la **fiabilité** :
   fiabilité = (pertinence des indicateurs disponibles / pertinence totale du poste) × facteur minutes
   (1 si ≥ 45 min, 0,85 si ≥ 30, 0,7 en dessous, 0,9 si non renseigné). Élevée ≥ 70 %, moyenne ≥ 40 %.
7. **Régularité** = 100 − 2,5 × écart-type des notes générales (au moins 3 simulations).

**Cohérence des saisies** (`StatsValidator.kt`) : erreurs bloquantes (réussis > tentés, passes longues > passes,
arrêts > tirs subis, haute intensité > distance, valeurs négatives ou hors bornes, distance > 0,2 km/min) et
avertissements (buts > tirs cadrés, passes décisives > passes clés, vitesse > 36 km/h…).

## 2. FPI Progress Index (0–100)

**Fichier :** `progress/ProgressIndexEngine.kt`.

- Niveau lissé par catégorie : moyenne exponentielle des notes (demi-vie 5 simulations), pondérée par la fiabilité.
- Tendance Δ = niveau actuel − niveau 30 jours plus tôt ; composante = niveau + 0,5 × Δ (bornée 0–100).
  Un joueur stable conserve son niveau ; une progression ajoute un bonus, une régression un malus.
- Indice = moyenne pondérée : catégories (pondérations du poste, 80 %), régularité (10 %),
  taux d'atteinte des objectifs (10 % ; 100 % si atteint, linéaire entre 70 % et 100 % de la cible,
  mêmes objectifs évalués à toutes les dates pour qu'ajouter un objectif ne crée pas de chute artificielle).
- Fiabilité = min(1, simulations / 8) × fiabilité moyenne des 8 dernières simulations.
- Compétences en amélioration / stagnation / régression : sous-notes moyennes comparées entre deux périodes
  de même durée (≥ 2 simulations de chaque côté), seuil ± 5 points.

## 3. FPI Physical Readiness (0–100)

**Fichier :** `readiness/ReadinessEngine.kt`. Indicateur **informatif**, non médical.

- Entrées déclaratives : sommeil (durée, qualité), fatigue, douleurs, motivation, récupération, charge et intensité
  récentes, matchs sur 72 h, fatigue inhabituelle. Chaque entrée est convertie en sous-score 0–100 et pondérée ;
  l'indice n'est calculé que si au moins 30 % du poids est renseigné.
- Objectif de sommeil : 9 h pour un joueur mineur, 8 h sinon.
- Règles de sécurité : match dans les 72 h (−4 / −10), fatigue inhabituelle → plafond 49,
  douleur ≥ 7 → plafond 39 et conseil de consultation ; douleur ≥ 5 au moins 3 jours sur 5 → conseil de consultation.
  FPI n'encourage jamais à s'entraîner malgré une douleur.
- Niveaux : ≥ 75 disponibilité élevée, ≥ 55 modérée, ≥ 40 récupération conseillée, sinon alerte.
- Écart à la moyenne personnelle des 14 derniers jours affiché.

## 4. FPI Player Heatmap

**Fichier :** `heatmap/HeatmapEngine.kt`. Cartographie **simulée** à partir de zones saisies.
Grille 60 × 40, diffusion gaussienne de chaque zone selon son intensité, normalisation 0–1.
Analyse : répartition par tiers et couloirs, surfaces, centre de gravité, dispersion (entropie).
Le commentaire de rôle compare au rôle habituel du poste **sans jamais juger un positionnement « mauvais »**.
Comparaison de deux configurations : similarité cosinus et écarts par zone.

## 5. Programmes d'entraînement

**Fichier :** `training/ProgramGenerator.kt`.
Séances plafonnées selon le niveau (3 à 6/semaine ; 3 pour < 14 ans, 4 pour 14–17 ans), durée plafonnée,
répartition homogène dans la semaine, jour de match + récupération le lendemain, jamais deux jours intenses
consécutifs, veille de match légère, séance du jour remplacée par repos/récupération si la readiness est basse.
Chaque exercice ciblé est justifié (« Recommandé car… ») par une lacune calculée.

## 6. Nutrition et allergènes

**Fichiers :** `nutrition/NutritionPlanner.kt`, `nutrition/Allergens.kt`.
Besoins estimés (Mifflin-St Jeor × facteur d'activité), fourchettes protéines/glucides, hydratation ≈ 35 ml/kg/j.
Pas de régime d'affinement pour un mineur, aucun régime extrême.
**La sécurité allergènes est une logique indépendante** (`AllergenGuard`) appliquée à chaque repas avant affichage :
allergène présent → exclu ; traces possibles → exclu si allergie sévère, sinon avertissement ;
composition variable → prudence. FPI ne garantit jamais qu'un produit est « sans allergène ».

## 7. Simulateur de performance

**Fichier :** `simulator/PerformanceSimulator.kt`. Base = moyenne des 3 dernières simulations ; seules les valeurs
modifiées changent ; la note est recalculée avec le moteur du Match Rating (90 min, difficulté équilibrée).
Les hypothèses sont toujours affichées : projection théorique, jamais une prédiction garantie.
