package dev.saviola.personalworkout.data

import android.content.Context
import androidx.room.withTransaction
import dev.saviola.personalworkout.domain.*

class LocalWorkouts internal constructor(private val db: WorkoutDatabase) :
    ExerciseRepository, ProgramRepository, SessionRepository {
    constructor(context: Context) : this(WorkoutDatabase.open(context))
    private val dao = db.workouts()

    override suspend fun saveExercise(exercise: ExerciseDefinition) = dao.putExercise(ExerciseRow(exercise))
    suspend fun loadBundledCatalog(definitions: List<ExerciseDefinition>): List<ExerciseDefinition> = db.withTransaction {
        definitions.forEach { definition ->
            require(definition.id.startsWith("builtin:"))
            if (dao.exercise(definition.id)?.exercise != definition) dao.putExercise(ExerciseRow(definition))
        }
        exercises().filterNot { it.archived }
    }
    override suspend fun exercises() = dao.exercises().map { it.exercise }
    override suspend fun programs() = dao.programs().map { it.details }
    override suspend fun deleteProgram(id: String) = dao.deleteProgram(id)

    override suspend fun moveProgram(id: String, offset: Int) = db.withTransaction {
        require(offset == -1 || offset == 1)
        val rows = dao.programs()
        val index = rows.indexOfFirst { it.details.id == id }
        if (index < 0) return@withTransaction
        val other = rows.getOrNull(index + offset) ?: return@withTransaction
        dao.setPosition(id, other.position)
        dao.setPosition(other.details.id, rows[index].position)
    }

    override suspend fun saveProgram(program: WorkoutProgram) = db.withTransaction {
        val id = program.details.id
        val position = dao.program(id)?.position ?: ((dao.firstPosition() ?: 0L) - 1L)
        dao.putProgram(ProgramRow(program.details, position))
        dao.clearEntries(id)
        for ((exerciseId, entries) in program.entries.groupBy { it.exerciseId }) {
            val exercise = requireNotNull(dao.exercise(exerciseId)).exercise
            require(entries.all { if (it.mode == WorkMode.Timed) exercise.supportsTime else exercise.supportsReps })
        }
        dao.insertEntries(program.entries.mapIndexed { position, entry -> EntryRow(id, position, entry) })
    }

    override suspend fun program(id: String) = db.withTransaction {
        dao.program(id)?.let { WorkoutProgram(it.details, dao.entries(id).map { row -> row.entry }) }
    }

    override suspend fun recordSession(session: SessionRecord) = db.withTransaction {
        dao.insertSession(SessionRow(session.details))
        dao.insertSteps(session.steps.mapIndexed { position, step -> StepRow(session.details.id, position, step) })
    }

    override suspend fun session(id: String) = db.withTransaction {
        dao.session(id)?.let { SessionRecord(it.details, dao.steps(id).map { row -> row.step }) }
    }
}
