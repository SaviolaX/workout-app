package dev.saviola.personalworkout.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.saviola.personalworkout.domain.*

@Entity(tableName = "exercises", primaryKeys = ["id"])
internal data class ExerciseRow(@Embedded val exercise: ExerciseDefinition)

@Entity(tableName = "artwork_overrides", primaryKeys = ["exerciseId"])
internal data class ArtworkOverride(val exerciseId: String, val fileKey: String, val mimeType: String)

@Entity(tableName = "programs", primaryKeys = ["id"])
internal data class ProgramRow(@Embedded val details: ProgramDetails, @ColumnInfo(defaultValue = "0") val position: Long)

@Entity(
    tableName = "entries", primaryKeys = ["id"],
    foreignKeys = [
        ForeignKey(ProgramRow::class, ["id"], ["programId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ExerciseRow::class, ["id"], ["exerciseId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("programId", "position", unique = true), Index("exerciseId")],
)
internal data class EntryRow(val programId: String, val position: Int, @Embedded val entry: ProgramEntry)

@Entity(tableName = "sessions", primaryKeys = ["id"], indices = [Index("localDate")])
internal data class SessionRow(@Embedded val details: SessionDetails)

@Entity(
    tableName = "performed_steps", primaryKeys = ["sessionId", "position"],
    foreignKeys = [ForeignKey(SessionRow::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sessionId", "entryId", "round", "setNumber", unique = true)],
)
internal data class StepRow(val sessionId: String, val position: Int, @Embedded val step: PerformedStep)

@Entity(tableName = "active_session", primaryKeys = ["slot"])
internal data class CheckpointRow(val slot: Int = 1, val sessionId: String, val started: Long, val zone: String,
    @Embedded(prefix = "program_") val program: ProgramDetails, @Embedded val state: PlayerState)

@Entity(tableName = "active_entries", primaryKeys = ["position"])
internal data class SnapshotEntry(val position: Int, val name: String, @Embedded val entry: ProgramEntry)

@Entity(tableName = "active_replacements", primaryKeys = ["firstIndex"])
internal data class ReplacementRow(@Embedded val change: RoundReplacement, val name: String)

@Entity(tableName = "active_steps", primaryKeys = ["position"])
internal data class PendingStep(val position: Int, @Embedded val step: PerformedStep)

@Entity(tableName = "installed_programs", primaryKeys = ["id"])
internal data class InstalledProgram(val id: String)

@Dao
internal interface WorkoutDao {
    @Upsert suspend fun putArtwork(row: ArtworkOverride)
    @Query("SELECT fileKey FROM artwork_overrides WHERE exerciseId = :id")
    suspend fun artworkKey(id: String): String?
    @Query("SELECT * FROM artwork_overrides ORDER BY exerciseId") suspend fun artwork(): List<ArtworkOverride>
    @Query("SELECT * FROM artwork_overrides ORDER BY exerciseId")
    fun observeArtwork(): kotlinx.coroutines.flow.Flow<List<ArtworkOverride>>
    @Query("DELETE FROM artwork_overrides") suspend fun clearArtwork()
    @Query("DELETE FROM artwork_overrides WHERE exerciseId = :id AND fileKey = :expected")
    suspend fun resetArtwork(id: String, expected: String): Int
    @Query("SELECT EXISTS(SELECT 1 FROM exercises WHERE media = :key UNION ALL SELECT 1 FROM artwork_overrides WHERE fileKey = :key)")
    suspend fun isArtworkReferenced(key: String): Boolean
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun markInstalled(row: InstalledProgram): Long
    @Insert suspend fun start(row: CheckpointRow)
    @Update suspend fun advance(row: CheckpointRow)
    @Insert suspend fun snapshot(rows: List<SnapshotEntry>)
    @Upsert suspend fun replace(row: ReplacementRow)
    @Query("SELECT * FROM active_replacements") suspend fun replacements(): List<ReplacementRow>
    @Query("DELETE FROM active_replacements") suspend fun clearReplacements()
    @Insert suspend fun append(rows: List<PendingStep>)
    @Query("UPDATE active_steps SET restElapsedMillis = :elapsed WHERE position = :position")
    suspend fun recordRest(position: Int, elapsed: Long): Int
    @Query("""
        UPDATE active_steps SET actualReps = :reps, actualWeightKg = :kg
        WHERE position = :position AND mode = 'Repetitions' AND status = 'Completed' AND actualReps > 0
    """)
    suspend fun correctSet(position: Int, reps: Int, kg: Double?): Int
    @Query("SELECT * FROM active_session WHERE slot = 1") suspend fun checkpoint(): CheckpointRow?
    @Query("SELECT * FROM active_entries ORDER BY position") suspend fun snapshot(): List<SnapshotEntry>
    @Query("SELECT * FROM active_steps ORDER BY position") suspend fun pending(): List<PendingStep>
    @Query("SELECT COUNT(*) FROM active_steps") suspend fun stepCount(): Int
    @Query("DELETE FROM active_session") suspend fun clearCheckpoint()
    @Query("DELETE FROM active_entries") suspend fun clearSnapshot()
    @Query("DELETE FROM active_steps") suspend fun clearPending()
    @Upsert suspend fun putExercise(row: ExerciseRow)
    @Query("SELECT DISTINCT mode FROM entries WHERE exerciseId = :id")
    suspend fun usedModes(id: String): List<WorkMode>
    @Query("SELECT * FROM exercises ORDER BY id") suspend fun exercises(): List<ExerciseRow>
    @Query("SELECT * FROM exercises WHERE id = :id") suspend fun exercise(id: String): ExerciseRow?
    @Upsert suspend fun putProgram(row: ProgramRow)
    @Insert suspend fun insertEntries(rows: List<EntryRow>)
    @Query("DELETE FROM entries WHERE programId = :id") suspend fun clearEntries(id: String)
    @Query("DELETE FROM programs WHERE id = :id") suspend fun deleteProgram(id: String)
    @Query("SELECT * FROM programs WHERE id = :id") suspend fun program(id: String): ProgramRow?
    @Query("SELECT * FROM programs ORDER BY position, updatedAtMillis DESC, id") suspend fun programs(): List<ProgramRow>
    @Query("SELECT MAX(position) FROM programs") suspend fun lastPosition(): Long?
    @Query("UPDATE programs SET position = :position WHERE id = :id") suspend fun setPosition(id: String, position: Long)
    @Query("SELECT * FROM entries ORDER BY programId, position") suspend fun orderedEntries(): List<EntryRow>
    @Query("SELECT * FROM entries WHERE programId = :id ORDER BY position") suspend fun entries(id: String): List<EntryRow>
    @Insert suspend fun insertSession(row: SessionRow)
    @Insert suspend fun insertSteps(rows: List<StepRow>)
    @Query("SELECT * FROM sessions WHERE id = :id") suspend fun session(id: String): SessionRow?
    @Query("SELECT * FROM sessions ORDER BY startedAtMillis DESC, id") suspend fun log(): List<SessionRow>
    @Query("SELECT * FROM performed_steps WHERE sessionId = :id ORDER BY position") suspend fun steps(id: String): List<StepRow>
    @Query("""
        SELECT step.* FROM (SELECT DISTINCT exerciseId FROM active_entries WHERE mode = 'Repetitions') AS exercisesInPlan
        JOIN performed_steps AS step ON step.rowid = (
            SELECT p.rowid FROM performed_steps p JOIN sessions s ON s.id = p.sessionId
            WHERE p.exerciseId = exercisesInPlan.exerciseId AND p.mode = 'Repetitions' AND p.status = 'Completed'
                AND p.actualReps > 0 AND p.actualWeightKg IS NOT NULL
            ORDER BY s.startedAtMillis DESC, s.id, p.position DESC LIMIT 1
        )
    """)
    suspend fun latestWeightedSets(): List<StepRow>
    @Query("""
        SELECT * FROM performed_steps WHERE sessionId = (
            SELECT id FROM sessions WHERE programId = :programId ORDER BY startedAtMillis DESC, id LIMIT 1
        ) AND mode = 'Repetitions' AND status = 'Completed' AND actualReps > 0 AND actualWeightKg IS NOT NULL
    """)
    suspend fun previousWeightedSets(programId: String): List<StepRow>
    @Query("SELECT * FROM performed_steps ORDER BY sessionId, position") suspend fun allSteps(): List<StepRow>
    @Query("DELETE FROM programs") suspend fun clearPrograms()
    @Query("DELETE FROM sessions") suspend fun clearHistory()
    @Query("DELETE FROM exercises WHERE id LIKE 'custom:%'") suspend fun clearCustomExercises()
}

@Database(
    entities = [ExerciseRow::class, ProgramRow::class, EntryRow::class, SessionRow::class, StepRow::class,
        CheckpointRow::class, SnapshotEntry::class, PendingStep::class, InstalledProgram::class, ArtworkOverride::class,
        ReplacementRow::class],
    version = 9, autoMigrations = [AutoMigration(from = 8, to = 9), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6)], exportSchema = true,
)
internal abstract class WorkoutDatabase : RoomDatabase() {
    abstract fun workouts(): WorkoutDao

    companion object {
        fun open(context: Context): WorkoutDatabase =
            Room.databaseBuilder(context.applicationContext, WorkoutDatabase::class.java, "workouts.db")
                .addMigrations(object : Migration(1, 2) {
                    override fun migrate(db: SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE programs ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
                        db.query("SELECT id FROM programs ORDER BY updatedAtMillis DESC, id").use { rows ->
                            val ids = buildList { while (rows.moveToNext()) add(rows.getString(0)) }
                            ids.forEachIndexed { index, id ->
                                db.execSQL("UPDATE programs SET position = ? WHERE id = ?", arrayOf(index, id))
                            }
                        }
                    }
                }, retirePrototypeCatalog, object : Migration(7, 8) {
                    override fun migrate(db: SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE sessions ADD COLUMN plannedSets INTEGER")
                        db.execSQL("CREATE TABLE artwork_overrides (exerciseId TEXT NOT NULL PRIMARY KEY, " +
                            "fileKey TEXT NOT NULL, mimeType TEXT NOT NULL)")
                    }
                }).build()
    }
}

/** Remove only pre-submission movements and their obsolete programs. History uses independent snapshots. */
private val retirePrototypeCatalog = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val keys = """
            squat lunge calf wall_sit plank side_plank bridge bird_dog dead_bug push_up jumping_jack
            high_knees mountain_climber curl press raise wall_push_up shoulder_tap march_in_place side_leg_raise
            knee_push_up sumo_squat crunch butt_kicks goblet_squat floor_press bent_over_row romanian_deadlift
            single_leg_stand tandem_stand bear_hover bridge_hold reverse_lunge lateral_lunge split_squat
            single_leg_calf_raise step_jack step_touch heel_dig standing_cross_crunch clamshell side_lying_leg_lift
            quadruped_hip_extension quadruped_hip_abduction
        """.trim().split(Regex("\\s+")).map { "builtin:$it" }.toTypedArray()
        val parameters = keys.joinToString { "?" }
        // Room can run upgrades before enabling foreign keys; explicitly remove all entries of each retired program.
        val retiredPrograms = db.query("SELECT DISTINCT programId FROM entries WHERE exerciseId IN ($parameters)", keys).use { rows ->
            buildList { while (rows.moveToNext()) add(rows.getString(0)) }
        }
        for (id in retiredPrograms) {
            db.execSQL("DELETE FROM entries WHERE programId = ?", arrayOf(id))
            db.execSQL("DELETE FROM programs WHERE id = ?", arrayOf(id))
        }
        db.execSQL("DELETE FROM exercises WHERE id IN ($parameters)", keys)
    }
}
