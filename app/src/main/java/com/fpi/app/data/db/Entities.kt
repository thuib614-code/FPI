package com.fpi.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Profil unique du joueur (id = 1). Les champs facultatifs restent null s'ils ne sont pas renseignés. */
@Entity(tableName = "profile")
data class ProfileEntity(
    @PrimaryKey val id: Int = 1,
    val displayName: String,
    val photoPath: String? = null,
    val birthDateEpochDay: Long? = null,
    val heightCm: Int? = null,
    val weightKg: Double? = null,
    val club: String? = null,
    val country: String? = null,
    val mainPosition: String,
    val secondaryPosition: String? = null,
    val foot: String = "RIGHT",
    val level: String = "AMATEUR",
    val yearsExperience: Int? = null,
    val trainingsPerWeek: Int = 2,
    val matchesPerWeek: Int = 1,
    val objectives: String? = null,
    val sex: String = "UNSPECIFIED",
    val nutritionGoal: String = "MAINTAIN",
    val diets: String = "",
    val dislikes: String = "",
    val sessionIntensity: Int = 6,
    val equipment: String = "",
    val availableDays: String = "",
    val matchDay: String? = "SATURDAY",
    val createdAtEpochDay: Long,
)

@Entity(tableName = "matches", indices = [Index("dateEpochDay")])
data class MatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val dateEpochDay: Long,
    val opponent: String? = null,
    val position: String,
    val minutes: Int?,
    val difficulty: String = "BALANCED",
    val tacticalContext: String? = null,
    val comment: String? = null,
    /** Statistiques encodées « CLE=valeur;… » : seules les valeurs saisies sont présentes. */
    val stats: String,
    val heatmapId: Long? = null,
    val createdAtMillis: Long,
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val metric: String,
    val target: Double,
    val createdOnEpochDay: Long,
    val deadlineEpochDay: Long? = null,
)

@Entity(tableName = "readiness")
data class ReadinessEntity(
    @PrimaryKey val dateEpochDay: Long,
    val sleepHours: Double? = null,
    val sleepQuality: Int? = null,
    val fatigue: Int? = null,
    val soreness: Int? = null,
    val motivation: Int? = null,
    val recovery: Int? = null,
    val recentLoad: Int? = null,
    val recentIntensity: Int? = null,
    val matches72h: Int? = null,
    val unusualFatigue: Boolean? = null,
)

@Entity(tableName = "heatmaps")
data class HeatmapEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val position: String,
    val situation: String,
    val phase: String,
    /** Zones encodées « x,y,intensité,rayon;… ». */
    val zones: String,
    val createdAtMillis: Long,
)

@Entity(tableName = "allergies")
data class AllergyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val allergen: String? = null,
    val customName: String? = null,
    val type: String,
    val severity: String,
    val comment: String? = null,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(@PrimaryKey val exerciseId: String)

@Entity(tableName = "exercise_log", indices = [Index("dateEpochDay")])
data class ExerciseLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val exerciseId: String,
    val dateEpochDay: Long,
    /** Auto-évaluation 1-10 (facultative). */
    val feeling: Int? = null,
    val note: String? = null,
)

@Entity(tableName = "program_days")
data class ProgramDayEntity(@PrimaryKey val day: String, val type: String)

@Entity(tableName = "program_items")
data class ProgramItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: String,
    val exerciseId: String,
    val why: String,
    val orderIndex: Int,
)

@Entity(tableName = "scenarios")
data class ScenarioEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Cibles encodées « METRIQUE=valeur;… ». */
    val targets: String,
    val createdAtMillis: Long,
)

@Entity(tableName = "chat")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fromUser: Boolean,
    val text: String,
    val source: String,
    val createdAtMillis: Long,
)
