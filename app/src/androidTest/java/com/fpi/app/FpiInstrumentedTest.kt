package com.fpi.app

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fpi.app.data.Codec
import com.fpi.app.data.FpiRepository
import com.fpi.app.data.SettingsStore
import com.fpi.app.data.db.*
import com.fpi.app.data.position
import com.fpi.app.pdf.PassportExtras
import com.fpi.app.pdf.PassportSection
import com.fpi.app.pdf.PdfExporter
import com.fpi.engine.analysis.InsightEngine
import com.fpi.engine.heatmap.HeatmapEngine
import com.fpi.engine.model.Metric
import com.fpi.engine.model.Position
import com.fpi.engine.model.StatKey
import com.fpi.engine.nutrition.Allergen
import com.fpi.engine.nutrition.NutritionPlanner
import com.fpi.engine.nutrition.MealType
import com.fpi.engine.progress.Period
import com.fpi.engine.progress.ProgressIndexEngine
import com.fpi.engine.readiness.ReadinessEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class FpiInstrumentedTest {
    private lateinit var ctx: Context
    private lateinit var db: FpiDatabase
    private lateinit var repo: FpiRepository
    private val today = LocalDate.now()

    @Before fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(ctx, FpiDatabase::class.java).build()
        repo = FpiRepository(db, ctx)
    }

    @After fun tearDown() = db.close()

    private suspend fun seed() {
        repo.saveProfile(ProfileEntity(displayName = "Test Joueur", birthDateEpochDay = today.minusYears(20).toEpochDay(), heightCm = 178, weightKg = 70.0,
            mainPosition = Position.LEFT_WINGER.name, level = "CONFIRMED", trainingsPerWeek = 4, createdAtEpochDay = today.toEpochDay()))
        for (i in 0 until 5) {
            val stats = mapOf(StatKey.PASSES_COMPLETED to 26.0 + i * 2, StatKey.PASSES_ATTEMPTED to 40.0, StatKey.DRIBBLES_COMPLETED to 7.0 + i,
                StatKey.DRIBBLES_ATTEMPTED to 20.0, StatKey.HIGH_INTENSITY_KM to 0.35, StatKey.SPRINTS to 5.0, StatKey.BALLS_LOST to 20.0)
            repo.saveMatch(MatchEntity(name = "Simu $i", dateEpochDay = today.minusDays(7L * (4 - i)).toEpochDay(), position = Position.LEFT_WINGER.name,
                minutes = 90, stats = Codec.encodeStats(stats), createdAtMillis = i.toLong()))
        }
        repo.addGoal(Metric.PASS_ACCURACY, 75.0, null)
        repo.addAllergy(AllergyEntity(allergen = Allergen.PEANUTS.name, type = "ALLERGY", severity = "SEVERE"))
        repo.saveReadiness(ReadinessEntity(today.toEpochDay(), 8.0, 4, 3, 2, 8, 8, 4, 4, 0, false))
        val preset = HeatmapEngine.PRESETS.first()
        repo.saveHeatmap(HeatmapEntity(name = preset.title, position = preset.position.name, situation = preset.situation.name, phase = "FULL",
            zones = Codec.encodeZones(preset.zones), createdAtMillis = 1))
    }

    @Test fun persistenceRoundTripAndRatings() = runBlocking {
        seed()
        val matches = repo.matches.first()
        assertEquals(5, matches.size)
        // Les statistiques relues sont identiques aux statistiques saisies (aucune valeur inventée).
        val first = matches.last()
        assertEquals(7, first.rated.match.stats.size)
        assertFalse(StatKey.GOALS in first.rated.match.stats)
        assertNotNull(first.rated.rating.overall)
        assertEquals(1, repo.goals.first().size)
        assertEquals(1, repo.allergies.first().size)
        assertEquals(1, repo.heatmaps.first().size)
        assertEquals(1, repo.readinessResults.first().size)
        assertEquals(Position.LEFT_WINGER, repo.getProfile()!!.position())
    }

    @Test fun nutritionUsesStoredAllergies() = runBlocking {
        seed()
        val decl = repo.allergyDeclarations()
        val profile = com.fpi.engine.nutrition.NutritionProfile(20, 178, 70.0, trainingsPerWeek = 4, matchesPerWeek = 1, allergies = decl)
        MealType.entries.forEach { t -> NutritionPlanner.suggestions(profile, t).forEach { s ->
            assertTrue(s.meal.ingredients.none { Allergen.PEANUTS in it.contains || Allergen.PEANUTS in it.mayContain })
        } }
    }

    @Test fun pdfExportsAreValidDocuments() = runBlocking {
        seed()
        val profile = repo.getProfile()!!
        val ctxP = repo.playerContext.first()!!
        val history = repo.ratedHistory.first()
        val readiness = repo.readinessResults.first()
        val hm = repo.heatmaps.first()
        val snap = Snapshot(profile, ctxP, history, readiness, readiness.lastOrNull(),
            ProgressIndexEngine.report(history, ctxP.position, ctxP.goals, today, Period.MONTH), hm, InsightEngine.analyze(history.last(), history, ctxP))
        val pdf = PdfExporter(ctx)
        val ui = repo.matches.first().first()
        val uri1 = pdf.matchReport(ui, snap.latestAnalysis!!, hm.first(), snap, 80.0)
        val uri2 = pdf.passport(snap, PassportSection.entries.toSet(), hm.first(), PassportExtras(3, 60.0, listOf("Test")), listOf("Profil" to listOf("Ligne")))
        for (u in listOf(uri1, uri2)) {
            val f = File(File(ctx.cacheDir, "reports"), u.lastPathSegment!!)
            assertTrue(f.exists() && f.length() > 5_000)
            PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)).use { r -> assertTrue(r.pageCount >= 1) }
        }
    }

    @Test fun deleteEverythingWipesData() = runBlocking {
        seed()
        repo.deleteEverything(SettingsStore(ctx))
        assertNull(repo.getProfile())
        assertTrue(repo.matches.first().isEmpty())
        assertTrue(repo.allergies.first().isEmpty())
    }

    @Test fun exportJsonContainsUserDataOnly() = runBlocking {
        seed()
        val json = repo.exportJson()
        assertTrue(json.contains("Test Joueur"))
        assertTrue(json.contains("PASSES_COMPLETED"))
        assertTrue(json.contains("aucune mesure réelle"))
    }

    @Test fun readinessComputedFromStoredEntry() = runBlocking {
        seed()
        val r = repo.readinessResults.first().single()
        assertEquals(ReadinessEngine.compute(db.readiness().get(today.toEpochDay())!!.let {
            com.fpi.engine.readiness.ReadinessInput(today, it.sleepHours, it.sleepQuality, it.fatigue, it.soreness, it.motivation, it.recovery, it.recentLoad, it.recentIntensity, it.matches72h, it.unusualFatigue)
        }, 20).score, r.score)
    }
}
