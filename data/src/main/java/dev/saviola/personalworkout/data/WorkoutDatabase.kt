package dev.saviola.personalworkout.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.saviola.personalworkout.domain.*

@Entity(tableName = "exercises", primaryKeys = ["id"])
internal data class ExerciseRow(@Embedded val exercise: ExerciseDefinition)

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

@Dao
internal interface WorkoutDao {
    @Upsert suspend fun putExercise(row: ExerciseRow)
    @Query("SELECT * FROM exercises ORDER BY id") suspend fun exercises(): List<ExerciseRow>
    @Query("SELECT * FROM exercises WHERE id = :id") suspend fun exercise(id: String): ExerciseRow?
    @Upsert suspend fun putProgram(row: ProgramRow)
    @Insert suspend fun insertEntries(rows: List<EntryRow>)
    @Query("DELETE FROM entries WHERE programId = :id") suspend fun clearEntries(id: String)
    @Query("DELETE FROM programs WHERE id = :id") suspend fun deleteProgram(id: String)
    @Query("SELECT * FROM programs WHERE id = :id") suspend fun program(id: String): ProgramRow?
    @Query("SELECT * FROM programs ORDER BY position, updatedAtMillis DESC, id") suspend fun programs(): List<ProgramRow>
    @Query("SELECT MIN(position) FROM programs") suspend fun firstPosition(): Long?
    @Query("UPDATE programs SET position = :position WHERE id = :id") suspend fun setPosition(id: String, position: Long)
    @Query("SELECT * FROM entries WHERE programId = :id ORDER BY position") suspend fun entries(id: String): List<EntryRow>
    @Insert suspend fun insertSession(row: SessionRow)
    @Insert suspend fun insertSteps(rows: List<StepRow>)
    @Query("SELECT * FROM sessions WHERE id = :id") suspend fun session(id: String): SessionRow?
    @Query("SELECT * FROM performed_steps WHERE sessionId = :id ORDER BY position") suspend fun steps(id: String): List<StepRow>
}

@Database(
    entities = [ExerciseRow::class, ProgramRow::class, EntryRow::class, SessionRow::class, StepRow::class],
    version = 2, exportSchema = true,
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
                }).build()
    }
}
