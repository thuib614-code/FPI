package com.fpi.app.data

import android.content.Context
import com.fpi.app.data.db.*
import com.fpi.engine.heatmap.HeatPhase
import com.fpi.engine.heatmap.HeatmapConfig
import com.fpi.engine.heatmap.TacticalSituation
import com.fpi.engine.model.*
import com.fpi.engine.nutrition.*
import com.fpi.engine.progress.RatedMatch
import com.fpi.engine.rating.MatchRatingEngine
import com.fpi.engine.readiness.ReadinessEngine
import com.fpi.engine.readiness.ReadinessInput
import com.fpi.engine.readiness.ReadinessResult
import com.fpi.engine.training.Equipment
import com.fpi.engine.training.TrainingProgram
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Period

data class MatchUi(val entity: MatchEntity, val rated: RatedMatch)

data class AllergyUi(val id: Long, val declaration: AllergyDeclaration, val entity: AllergyEntity)

fun ProfileEntity.ageAt(day: LocalDate = LocalDate.now()): Int? =
    birthDateEpochDay?.let { Period.between(LocalDate.ofEpochDay(it), day).years }

fun ProfileEntity.position(): Position = Codec.enumOr(mainPosition, Position.CENTRAL_MID)
fun ProfileEntity.levelEnum(): Level = Codec.enumOr(level, Level.AMATEUR)
fun ProfileEntity.equipmentSet(): Set<Equipment> = Codec.decodeSet<Equipment>(equipment).ifEmpty { Equipment.entries.toSet() }
fun ProfileEntity.daysSet(): Set<DayOfWeek> = Codec.decodeSet<DayOfWeek>(availableDays).ifEmpty { DayOfWeek.entries.toSet() }

fun ProfileEntity.toContext(goals: List<Goal>) = PlayerContext(
    position = position(),
    secondaryPosition = secondaryPosition?.let { Codec.enumOr<Position>(it, Position.CENTRAL_MID) },
    level = levelEnum(),
    ageYears = ageAt(),
    heightCm = heightCm,
    weightKg = weightKg,
    trainingsPerWeek = trainingsPerWeek,
    matchesPerWeek = matchesPerWeek,
    goals = goals,
)

fun MatchEntity.toInput() = MatchInput(
    id, LocalDate.ofEpochDay(dateEpochDay), Codec.enumOr(position, Position.CENTRAL_MID), minutes,
    Codec.enumOr(difficulty, MatchDifficulty.BALANCED), Codec.decodeStats(stats),
)

/**
 * Heatmap des déplacements SIMULÉS pendant ce match (toujours disponible, recalculée à l'identique :
 * la graine dépend du match, la simulation tient compte du poste, de la durée, de la difficulté et des statistiques).
 */
fun MatchEntity.simulatedHeatmap(): HeatmapConfig = toInput().simulatedHeatmap("Déplacements simulés — $name")

fun MatchInput.simulatedHeatmap(name: String = "Déplacements simulés"): HeatmapConfig {
    val sim = com.fpi.engine.heatmap.MovementSimulator.simulate(position, stats, minutes, difficulty, seed = id * 7919 + 17)
    return HeatmapConfig(-id, name, position, TacticalSituation.BALANCED, HeatPhase.FULL, sim.zones)
}

/** Heatmap cumulée des déplacements simulés sur les [n] derniers matchs (poste le plus joué). */
fun List<RatedMatch>.cumulativeMovementHeatmap(n: Int = 5): HeatmapConfig? {
    val last = takeLast(n).ifEmpty { return null }
    val pos = last.groupingBy { it.match.position }.eachCount().maxBy { it.value }.key
    val zones = last.flatMap { it.match.simulatedHeatmap().zones }
    return HeatmapConfig(0, "Déplacements simulés — ${last.size} dernier(s) match(s)", pos, TacticalSituation.BALANCED, HeatPhase.FULL, zones)
}

fun ReadinessEntity.toInput() = ReadinessInput(
    LocalDate.ofEpochDay(dateEpochDay), sleepHours, sleepQuality, fatigue, soreness, motivation, recovery,
    recentLoad, recentIntensity, matches72h, unusualFatigue,
)

fun HeatmapEntity.toConfig() = HeatmapConfig(
    id, name, Codec.enumOr(position, Position.CENTRAL_MID), Codec.enumOr(situation, TacticalSituation.BALANCED),
    Codec.enumOr(phase, HeatPhase.FULL), Codec.decodeZones(zones),
)

fun AllergyEntity.toDeclaration() = AllergyDeclaration(
    allergen?.let { a -> Allergen.entries.firstOrNull { it.name == a } }, customName,
    Codec.enumOr(type, ReactionType.ALLERGY), Codec.enumOr(severity, AllergySeverity.MODERATE), comment,
)

fun ProfileEntity.nutritionProfile(allergies: List<AllergyDeclaration>) = NutritionProfile(
    ageYears = ageAt(), heightCm = heightCm, weightKg = weightKg, sex = Codec.enumOr(sex, Sex.UNSPECIFIED),
    trainingsPerWeek = trainingsPerWeek, matchesPerWeek = matchesPerWeek, sessionIntensity = sessionIntensity,
    goal = Codec.enumOr(nutritionGoal, NutritionGoal.MAINTAIN), diets = Codec.decodeSet<Diet>(diets),
    dislikes = dislikes.split(',').map { it.trim() }.filter { it.length >= 3 }, allergies = allergies,
)

/**
 * Point d'accès unique aux données. Les notes sont toujours recalculées par le moteur à partir des
 * statistiques brutes : tout l'historique est donc évalué avec la même formule (comparaisons cohérentes).
 */
class FpiRepository(private val db: FpiDatabase, private val context: Context) {

    val profile: Flow<ProfileEntity?> = db.profile().observe()

    val goals: Flow<List<Goal>> = db.goals().observeAll().map { list ->
        list.mapNotNull { g ->
            Metric.fromName(g.metric)?.let { Goal(g.id, it, g.target, LocalDate.ofEpochDay(g.createdOnEpochDay), g.deadlineEpochDay?.let(LocalDate::ofEpochDay)) }
        }
    }

    val playerContext: Flow<PlayerContext?> = combine(profile, goals) { p, g -> p?.toContext(g) }

    val matches: Flow<List<MatchUi>> = combine(db.matches().observeAll(), profile) { list, p ->
        val level = p?.levelEnum() ?: Level.AMATEUR
        list.map { e -> val input = e.toInput(); MatchUi(e, RatedMatch(input, MatchRatingEngine.rate(input, level))) }
    }

    val ratedHistory: Flow<List<RatedMatch>> = matches.map { l -> l.map { it.rated }.sortedWith(compareBy({ it.date }, { it.match.id })) }

    val readinessEntries: Flow<List<ReadinessEntity>> = db.readiness().observeAll()

    val readinessResults: Flow<List<ReadinessResult>> = combine(readinessEntries, profile) { list, p ->
        val inputs = list.map { it.toInput() }
        inputs.map { ReadinessEngine.compute(it, p?.ageAt(), inputs) }
    }

    val heatmaps: Flow<List<HeatmapConfig>> = db.heatmaps().observeAll().map { l -> l.map { it.toConfig() } }

    val allergies: Flow<List<AllergyUi>> = db.allergies().observeAll().map { l -> l.map { AllergyUi(it.id, it.toDeclaration(), it) } }

    val favorites: Flow<Set<String>> = db.training().observeFavorites().map { l -> l.map { it.exerciseId }.toSet() }
    val exerciseLog: Flow<List<ExerciseLogEntity>> = db.training().observeLog()
    val programDays: Flow<List<ProgramDayEntity>> = db.training().observeDays()
    val programItems: Flow<List<ProgramItemEntity>> = db.training().observeItems()
    val scenarios: Flow<List<ScenarioEntity>> = db.scenarios().observeAll()
    val chat: Flow<List<ChatMessageEntity>> = db.chat().observeAll()

    // ----- Écritures -----
    suspend fun saveProfile(p: ProfileEntity) = db.profile().upsert(p)
    suspend fun getProfile() = db.profile().get()

    suspend fun saveMatch(m: MatchEntity): Long = if (m.id == 0L) db.matches().insert(m) else { db.matches().upsert(m); m.id }
    suspend fun getMatch(id: Long) = db.matches().get(id)
    suspend fun deleteMatch(id: Long) = db.matches().delete(id)

    suspend fun addGoal(metric: Metric, target: Double, deadline: LocalDate?) =
        db.goals().insert(GoalEntity(metric = metric.name, target = target, createdOnEpochDay = LocalDate.now().toEpochDay(), deadlineEpochDay = deadline?.toEpochDay()))
    suspend fun deleteGoal(id: Long) = db.goals().delete(id)

    suspend fun saveReadiness(r: ReadinessEntity) = db.readiness().upsert(r)
    suspend fun getReadiness(day: LocalDate) = db.readiness().get(day.toEpochDay())

    suspend fun saveHeatmap(h: HeatmapEntity): Long = if (h.id == 0L) db.heatmaps().insert(h) else { db.heatmaps().upsert(h); h.id }
    suspend fun getHeatmap(id: Long) = db.heatmaps().get(id)
    suspend fun deleteHeatmap(id: Long) = db.heatmaps().delete(id)

    suspend fun addAllergy(a: AllergyEntity) = db.allergies().insert(a)
    suspend fun deleteAllergy(a: AllergyEntity) = db.allergies().delete(a)
    suspend fun allergyDeclarations() = db.allergies().getAll().map { it.toDeclaration() }

    suspend fun toggleFavorite(id: String, fav: Boolean) =
        if (fav) db.training().addFavorite(FavoriteEntity(id)) else db.training().removeFavorite(FavoriteEntity(id))
    suspend fun logExercise(id: String, feeling: Int?, note: String?) =
        db.training().log(ExerciseLogEntity(exerciseId = id, dateEpochDay = LocalDate.now().toEpochDay(), feeling = feeling, note = note))

    suspend fun saveProgram(p: TrainingProgram) {
        val days = p.days.map { ProgramDayEntity(it.day.name, it.type.name) }
        val items = p.days.flatMap { d -> d.exercises.mapIndexed { i, e -> ProgramItemEntity(day = d.day.name, exerciseId = e.exerciseId, why = e.why, orderIndex = i) } }
        db.training().replaceProgram(days, items)
    }
    suspend fun setProgramDayType(day: DayOfWeek, type: String) = db.training().upsertDay(ProgramDayEntity(day.name, type))
    suspend fun addToProgram(day: DayOfWeek, exerciseId: String, why: String) {
        // Si le jour avait été supprimé du planning, il est recréé pour que l'exercice reste visible.
        if (db.training().dayOf(day.name) == null) db.training().upsertDay(ProgramDayEntity(day.name, "SPECIFIQUE"))
        val order = db.training().itemsOf(day.name).size
        db.training().insertItem(ProgramItemEntity(day = day.name, exerciseId = exerciseId, why = why, orderIndex = order))
    }
    suspend fun removeProgramItem(id: Long) = db.training().deleteItem(id)
    suspend fun deleteProgramDay(day: DayOfWeek) = db.training().deleteDay(day.name)
    suspend fun clearProgram() = db.training().replaceProgram(emptyList(), emptyList())

    suspend fun saveScenario(name: String, targets: Map<Metric, Double>) =
        db.scenarios().insert(ScenarioEntity(name = name, targets = Codec.encodeTargets(targets), createdAtMillis = System.currentTimeMillis()))
    suspend fun deleteScenario(id: Long) = db.scenarios().delete(id)

    suspend fun addChat(fromUser: Boolean, text: String, source: String) =
        db.chat().insert(ChatMessageEntity(fromUser = fromUser, text = text, source = source, createdAtMillis = System.currentTimeMillis()))
    suspend fun clearChat() = db.chat().clear()

    /** Droit à l'effacement (RGPD) : supprime la base, les préférences, les photos et les rapports générés. */
    suspend fun deleteEverything(settings: SettingsStore) {
        db.clearAllTables()
        settings.clear()
        File(context.filesDir, "profile_photo.jpg").delete()
        File(context.cacheDir, "reports").deleteRecursively()
    }

    /** Droit à la portabilité (RGPD) : export JSON lisible de toutes les données saisies. */
    suspend fun exportJson(): String {
        val root = JSONObject()
        root.put("application", "FPI – Football Performance Intelligence")
        root.put("export_date", LocalDate.now().toString())
        root.put("notice", "Toutes les statistiques sont saisies manuellement ou simulées : aucune mesure réelle.")
        db.profile().get()?.let { p ->
            root.put("profile", JSONObject().apply {
                put("name", p.displayName); put("birth_date", p.birthDateEpochDay?.let { LocalDate.ofEpochDay(it).toString() })
                put("height_cm", p.heightCm); put("weight_kg", p.weightKg); put("club", p.club); put("country", p.country)
                put("main_position", p.mainPosition); put("secondary_position", p.secondaryPosition); put("foot", p.foot)
                put("level", p.level); put("years_experience", p.yearsExperience); put("objectives", p.objectives)
            })
        }
        root.put("matches", JSONArray().apply {
            db.matches().observeAll().first().forEach { m ->
                put(JSONObject().apply {
                    put("name", m.name); put("date", LocalDate.ofEpochDay(m.dateEpochDay).toString()); put("position", m.position)
                    put("minutes", m.minutes); put("difficulty", m.difficulty); put("opponent", m.opponent); put("comment", m.comment)
                    put("stats", JSONObject(Codec.decodeStats(m.stats).mapKeys { it.key.name }))
                })
            }
        })
        root.put("allergies", JSONArray().apply {
            db.allergies().getAll().forEach { a -> put(JSONObject().apply { put("allergen", a.allergen ?: a.customName); put("type", a.type); put("severity", a.severity); put("comment", a.comment) }) }
        })
        root.put("readiness", JSONArray().apply {
            db.readiness().observeAll().first().forEach { r ->
                put(JSONObject().apply {
                    put("date", LocalDate.ofEpochDay(r.dateEpochDay).toString()); put("sleep_hours", r.sleepHours); put("sleep_quality", r.sleepQuality)
                    put("fatigue", r.fatigue); put("soreness", r.soreness); put("motivation", r.motivation); put("recovery", r.recovery)
                })
            }
        })
        return root.toString(2)
    }
}
