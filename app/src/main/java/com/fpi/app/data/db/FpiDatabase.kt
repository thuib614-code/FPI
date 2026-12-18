package com.fpi.app.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profile WHERE id = 1") fun observe(): Flow<ProfileEntity?>
    @Query("SELECT * FROM profile WHERE id = 1") suspend fun get(): ProfileEntity?
    @Upsert suspend fun upsert(p: ProfileEntity)
}

@Dao
interface MatchDao {
    @Query("SELECT * FROM matches ORDER BY dateEpochDay DESC, id DESC") fun observeAll(): Flow<List<MatchEntity>>
    @Query("SELECT * FROM matches WHERE id = :id") suspend fun get(id: Long): MatchEntity?
    @Insert suspend fun insert(m: MatchEntity): Long
    @Upsert suspend fun upsert(m: MatchEntity)
    @Query("DELETE FROM matches WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals ORDER BY id") fun observeAll(): Flow<List<GoalEntity>>
    @Insert suspend fun insert(g: GoalEntity): Long
    @Query("DELETE FROM goals WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface ReadinessDao {
    @Query("SELECT * FROM readiness ORDER BY dateEpochDay") fun observeAll(): Flow<List<ReadinessEntity>>
    @Query("SELECT * FROM readiness WHERE dateEpochDay = :day") suspend fun get(day: Long): ReadinessEntity?
    @Upsert suspend fun upsert(r: ReadinessEntity)
}

@Dao
interface HeatmapDao {
    @Query("SELECT * FROM heatmaps ORDER BY createdAtMillis DESC") fun observeAll(): Flow<List<HeatmapEntity>>
    @Query("SELECT * FROM heatmaps WHERE id = :id") suspend fun get(id: Long): HeatmapEntity?
    @Insert suspend fun insert(h: HeatmapEntity): Long
    @Upsert suspend fun upsert(h: HeatmapEntity)
    @Query("DELETE FROM heatmaps WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface AllergyDao {
    @Query("SELECT * FROM allergies ORDER BY id") fun observeAll(): Flow<List<AllergyEntity>>
    @Query("SELECT * FROM allergies") suspend fun getAll(): List<AllergyEntity>
    @Insert suspend fun insert(a: AllergyEntity): Long
    @Delete suspend fun delete(a: AllergyEntity)
}

@Dao
interface TrainingDao {
    @Query("SELECT * FROM favorites") fun observeFavorites(): Flow<List<FavoriteEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addFavorite(f: FavoriteEntity)
    @Delete suspend fun removeFavorite(f: FavoriteEntity)

    @Query("SELECT * FROM exercise_log ORDER BY dateEpochDay DESC, id DESC") fun observeLog(): Flow<List<ExerciseLogEntity>>
    @Insert suspend fun log(e: ExerciseLogEntity): Long

    @Query("SELECT * FROM program_days") fun observeDays(): Flow<List<ProgramDayEntity>>
    @Query("SELECT * FROM program_items ORDER BY day, orderIndex") fun observeItems(): Flow<List<ProgramItemEntity>>
    @Query("SELECT * FROM program_items WHERE day = :day ORDER BY orderIndex") suspend fun itemsOf(day: String): List<ProgramItemEntity>
    @Upsert suspend fun upsertDay(d: ProgramDayEntity)
    @Insert suspend fun insertItems(items: List<ProgramItemEntity>)
    @Insert suspend fun insertItem(item: ProgramItemEntity): Long
    @Query("DELETE FROM program_items WHERE id = :id") suspend fun deleteItem(id: Long)
    @Query("DELETE FROM program_items") suspend fun clearItems()
    @Query("DELETE FROM program_days") suspend fun clearDays()
    @Query("DELETE FROM program_days WHERE day = :day") suspend fun deleteDayRow(day: String)
    @Query("SELECT * FROM program_days WHERE day = :day") suspend fun dayOf(day: String): ProgramDayEntity?
    @Query("DELETE FROM program_items WHERE day = :day") suspend fun deleteItemsOf(day: String)

    /** Supprime un jour du planning avec tous ses exercices. */
    @Transaction
    suspend fun deleteDay(day: String) { deleteItemsOf(day); deleteDayRow(day) }

    @Transaction
    suspend fun replaceProgram(days: List<ProgramDayEntity>, items: List<ProgramItemEntity>) {
        clearItems(); clearDays()
        days.forEach { upsertDay(it) }
        insertItems(items)
    }
}

@Dao
interface ScenarioDao {
    @Query("SELECT * FROM scenarios ORDER BY createdAtMillis DESC") fun observeAll(): Flow<List<ScenarioEntity>>
    @Insert suspend fun insert(s: ScenarioEntity): Long
    @Query("DELETE FROM scenarios WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat ORDER BY id") fun observeAll(): Flow<List<ChatMessageEntity>>
    @Insert suspend fun insert(m: ChatMessageEntity): Long
    @Query("DELETE FROM chat") suspend fun clear()
}

@Database(
    entities = [
        ProfileEntity::class, MatchEntity::class, GoalEntity::class, ReadinessEntity::class, HeatmapEntity::class,
        AllergyEntity::class, FavoriteEntity::class, ExerciseLogEntity::class, ProgramDayEntity::class,
        ProgramItemEntity::class, ScenarioEntity::class, ChatMessageEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class FpiDatabase : RoomDatabase() {
    abstract fun profile(): ProfileDao
    abstract fun matches(): MatchDao
    abstract fun goals(): GoalDao
    abstract fun readiness(): ReadinessDao
    abstract fun heatmaps(): HeatmapDao
    abstract fun allergies(): AllergyDao
    abstract fun training(): TrainingDao
    abstract fun scenarios(): ScenarioDao
    abstract fun chat(): ChatDao

    companion object {
        fun build(context: Context): FpiDatabase =
            Room.databaseBuilder(context, FpiDatabase::class.java, "fpi.db").build()
    }
}
