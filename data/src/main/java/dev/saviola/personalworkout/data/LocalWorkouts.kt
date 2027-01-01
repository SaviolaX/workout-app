package dev.saviola.personalworkout.data

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.flow.map
import dev.saviola.personalworkout.domain.*
import java.time.Instant
import java.time.ZoneId

data class ActiveWorkout(val id: String, val program: WorkoutProgram, val names: Map<String, String>,
    val state: PlayerState, val startedAtMillis: Long, val replacements: List<RoundReplacement> = emptyList())

class ExerciseChangedException : IllegalStateException()

data class WorkoutWeightMemory(val latest: List<PerformedStep>, val previousProgram: List<PerformedStep>,
    val active: List<PerformedStep>)

class LocalWorkouts internal constructor(private val db: WorkoutDatabase) :
    ExerciseRepository, ProgramRepository, SessionRepository {
    constructor(context: Context) : this(WorkoutDatabase.open(context))
    private val dao = db.workouts()
    val artworkOverrides = dao.observeArtwork().map { rows -> rows.associate { it.exerciseId to it.fileKey } }

    suspend fun replaceArtwork(id: String, expected: String?, draft: String, images: ExerciseImages) =
        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
            val file = images.copyDraft(draft)
            var committed = false
            try {
                val removePrevious = db.withTransaction {
                    if (dao.exercise(id) == null || dao.artworkKey(id) != expected) throw ExerciseChangedException()
                    dao.putArtwork(ArtworkOverride(id, file, ExerciseImages.mimeType(file)))
                    WorkoutBackups.checkArtworkBudget(backupRecords(), images)
                    expected != null && !dao.isArtworkReferenced(expected)
                }
                committed = true
                if (expected != null && removePrevious) images.remove(expected)
                images.discardDraft(draft)
            } finally {
                if (!committed) images.remove(file)
            }
        }

    suspend fun resetArtwork(id: String, expected: String, images: ExerciseImages) =
        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
            val unused = db.withTransaction {
                if (dao.resetArtwork(id, expected) != 1) throw ExerciseChangedException()
                !dao.isArtworkReferenced(expected)
            }
            if (unused) images.remove(expected)
            Unit
        }

    override suspend fun saveExercise(exercise: ExerciseDefinition) = db.withTransaction {
        val used = dao.usedModes(exercise.id)
        require((exercise.supportsTime || WorkMode.Timed !in used) &&
            (exercise.supportsReps || WorkMode.Repetitions !in used))
        dao.putExercise(ExerciseRow(exercise))
    }

    suspend fun saveCustomExercise(original: ExerciseDefinition?, updated: ExerciseDefinition) = db.withTransaction {
        require(updated.id.startsWith("custom:"))
        if (dao.exercise(updated.id)?.exercise != original) throw ExerciseChangedException()
        saveExercise(updated)
    }
    suspend fun loadBundledCatalog(definitions: List<ExerciseDefinition>, templates: List<WorkoutProgram> = emptyList()): List<ExerciseDefinition> = db.withTransaction {
        definitions.forEach { definition ->
            require(definition.id.startsWith("builtin:"))
            if (dao.exercise(definition.id)?.exercise != definition) dao.putExercise(ExerciseRow(definition))
        }
        for (template in templates) {
            val id = template.details.id
            val firstInstall = dao.markInstalled(InstalledProgram(id)) != -1L
            val saved = dao.program(id)?.details
            if (saved == null) {
                if (firstInstall) saveProgram(template)
            } else if (saved.createdAtMillis == 0L && saved.updatedAtMillis == 0L) {
                // Bundled copies have zero timestamps until the first user save.
                val localized = saved.copy(name = template.details.name)
                if (localized != saved || dao.entries(id).map { it.entry } != template.entries) {
                    saveProgram(template.copy(details = localized))
                }
            }
        }
        exercises()
    }
    override suspend fun exercises() = dao.exercises().map { it.exercise }
    override suspend fun programs() = dao.programs().map { it.details }
    override suspend fun orderedPrograms(): List<WorkoutProgram> = db.withTransaction {
        val entries = dao.orderedEntries().groupBy({ it.programId }, { it.entry })
        dao.programs().map { WorkoutProgram(it.details, entries[it.details.id].orEmpty()) }
    }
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
        val position = dao.program(id)?.position ?: ((dao.lastPosition() ?: -1L) + 1L)
        val previous = dao.entries(id).associate { it.entry.id to it.entry.exerciseId }
        dao.putProgram(ProgramRow(program.details, position))
        dao.clearEntries(id)
        for ((exerciseId, entries) in program.entries.groupBy { it.exerciseId }) {
            val exercise = requireNotNull(dao.exercise(exerciseId)).exercise
            require(!exercise.archived || entries.all { previous[it.id] == exerciseId })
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

    suspend fun sessionLog() = dao.log().map { it.details }
    suspend fun pendingResults() = dao.pending().map { it.step }

    suspend fun weightMemory(programId: String) = db.withTransaction {
        WorkoutWeightMemory(dao.latestWeightedSets().map { it.step }, dao.previousWeightedSets(programId).map { it.step },
            pendingResults())
    }

    internal suspend fun backupRecords() = db.withTransaction {
        BackupRecords(exercises().filter { it.id.startsWith("custom:") },
            orderedPrograms(), historicalRecords(), dao.artwork())
    }

    internal suspend fun replaceRecords(records: BackupRecords, bundled: List<ExerciseDefinition>): List<String> =
        db.withTransaction {
            require(dao.checkpoint() == null) { "Workout in progress" }
            val previousMedia = exercises().filter { it.id.startsWith("custom:") }.mapNotNull { it.media } +
                dao.artwork().map { it.fileKey }
            dao.clearArtwork()
            dao.clearPrograms()
            dao.clearHistory()
            dao.clearCustomExercises()
            for (exercise in bundled + records.exercises) dao.putExercise(ExerciseRow(exercise))
            for (override in records.overrides) dao.putArtwork(override)
            records.programs.forEachIndexed { index, program ->
                dao.putProgram(ProgramRow(program.details, index.toLong()))
                dao.insertEntries(program.entries.mapIndexed { position, entry -> EntryRow(program.details.id, position, entry) })
            }
            for (session in records.sessions) recordSession(session)
            previousMedia
        }

    private suspend fun historicalRecords(): List<SessionRecord> {
        val steps = dao.allSteps().groupBy({ it.sessionId }, { it.step })
        return dao.log().map { SessionRecord(it.details, steps[it.details.id].orEmpty()) }
    }

    suspend fun progress(): WorkoutProgress {
        val records = db.withTransaction { historicalRecords() }
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { calculateProgress(records) }
    }

    suspend fun startWorkout(active: ActiveWorkout, zone: ZoneId) = db.withTransaction {
        dao.start(CheckpointRow(sessionId = active.id, started = active.startedAtMillis, zone = zone.id,
            program = active.program.details, state = active.state))
        dao.snapshot(active.program.entries.mapIndexed { i, entry ->
            SnapshotEntry(i, active.names[entry.exerciseId] ?: entry.exerciseId, entry)
        })
    }

    suspend fun activeWorkout(): ActiveWorkout? = db.withTransaction {
        dao.checkpoint()?.let { row ->
            val entries = dao.snapshot()
            val replacements = dao.replacements()
            ActiveWorkout(row.sessionId, WorkoutProgram(row.program, entries.map { it.entry }),
                entries.associate { it.entry.exerciseId to it.name } + replacements.associate { it.change.exerciseId to it.name },
                row.state, row.started, replacements.map { it.change })
        }
    }

    suspend fun checkpoint(id: String, state: PlayerState, steps: List<PerformedStep>,
        outcome: SessionStatus?, observedAt: Long, rests: List<PlayerEffect.RestEnded> = emptyList(),
        correction: PlayerEffect.SetCorrected? = null, replacement: PlayerEffect.Replaced? = null): List<PerformedStep>? = db.withTransaction {
        val row = dao.checkpoint()
        if (row?.sessionId != id) {
            check(outcome != null)
            // A terminal retry after an unrecorded workout has nothing left to commit.
            val existing = dao.session(id) ?: return@withTransaction null
            check(existing.details.status == outcome)
            return@withTransaction dao.steps(id).map { it.step }
        }
        if (row.state == state) return@withTransaction null
        check(state.revision >= row.state.revision && state.finished == (outcome != null))
        if (correction != null) {
            check(row.state.phase == Phase.Rest && state.phase == Phase.Rest && state.index == row.state.index &&
                state.index == correction.setIndex && state.revision > row.state.revision && steps.isEmpty())
            require(correction.reps > 0 && correction.weightKg.let { it == null || (it.isFinite() && it >= 0) })
            check(dao.correctSet(state.index, correction.reps, correction.weightKg) == 1)
        }
        if (steps.isNotEmpty()) {
            val first = dao.stepCount()
            dao.append(steps.mapIndexed { i, step -> PendingStep(first + i, step) })
        }
        if (replacement != null) {
            check(state.paused && state.revision > row.state.revision && state.index == row.state.index)
            dao.replace(ReplacementRow(replacement.change, replacement.name))
        }
        for (rest in rests) check(dao.recordRest(rest.setIndex, rest.elapsedMillis) == 1)
        if (outcome == null) {
            dao.advance(row.copy(state = state))
            null
        } else {
            val recorded = dao.pending()
            if (recorded.any { it.step.countsAsPerformed }) {
                val date = Instant.ofEpochMilli(row.started).atZone(ZoneId.of(row.zone)).toLocalDate()
                val details = SessionDetails(id, row.program.id, row.program.name, row.started, observedAt,
                    date.toString(), row.zone, outcome, plannedSets = dao.snapshot().sumOf { it.entry.sets } * row.program.rounds)
                dao.insertSession(SessionRow(details))
                dao.insertSteps(recorded.map { StepRow(id, it.position, it.step) })
            }
            dao.clearPending()
            dao.clearSnapshot()
            dao.clearReplacements()
            dao.clearCheckpoint()
            recorded.map { it.step }
        }
    }
}
