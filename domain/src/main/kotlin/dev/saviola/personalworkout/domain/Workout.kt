package dev.saviola.personalworkout.domain

enum class WorkMode { Timed, Repetitions }

data class ExerciseDefinition(
    val id: String,
    val name: String,
    val instructions: String,
    val category: String,
    val equipment: String,
    val isStatic: Boolean,
    val supportsTime: Boolean,
    val supportsReps: Boolean,
    val media: String?,
    val archived: Boolean = false,
) {
    init {
        require(id.substringBefore(':') in setOf("builtin", "custom") && id.substringAfter(':', "").isNotBlank())
        require(name.isNotBlank() && instructions.isNotBlank() && (supportsTime || supportsReps))
    }
}

data class ProgramDetails(
    val id: String,
    val name: String,
    val preparationSeconds: Int,
    val rounds: Int,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
) {
    init {
        require(id.isNotBlank() && name.isNotBlank())
        require(preparationSeconds in 0..3600 && rounds in 1..100)
        require(updatedAtMillis >= createdAtMillis)
    }
}

data class ProgramEntry(
    val id: String,
    val exerciseId: String,
    val mode: WorkMode,
    val target: Int,
    val sets: Int,
    val restSeconds: Int,
    val weightKg: Double? = null,
    val note: String? = null,
) {
    init {
        require(id.isNotBlank() && exerciseId.isNotBlank())
        require(target in 1..86400 && sets in 1..100 && restSeconds in 0..3600)
        require(weightKg == null || (weightKg.isFinite() && weightKg >= 0))
    }
}

data class WorkoutProgram(val details: ProgramDetails, val entries: List<ProgramEntry>) {
    init {
        require(entries.map { it.id }.distinct().size == entries.size)
        require(entries.sumOf { it.sets.toLong() } * details.rounds <= 10000)
    }
}

data class PlannedDuration(val seconds: Long, val repetitionSets: Int)

fun WorkoutProgram.plannedDuration(): PlannedDuration {
    if (entries.isEmpty()) return PlannedDuration(0, 0)
    val sets = ExecutionPlan(this).sets
    var seconds = details.preparationSeconds.toLong()
    var repetitionSets = 0
    sets.forEachIndexed { index, set ->
        if (set.entry.mode == WorkMode.Timed) seconds += set.entry.target else repetitionSets++
        if (index < sets.lastIndex) seconds += set.entry.restSeconds
    }
    return PlannedDuration(seconds, repetitionSets)
}

enum class SessionStatus { Completed, Cancelled, Interrupted }
enum class StepStatus { Completed, Skipped }

data class SessionDetails(
    val id: String,
    val programId: String,
    val programName: String,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val localDate: String,
    val zoneId: String,
    val status: SessionStatus,
    val recordVersion: Int = 1,
    val plannedSets: Int? = null,
) {
    init {
        require(id.isNotBlank() && programId.isNotBlank() && programName.isNotBlank() && recordVersion == 1)
        require(plannedSets == null || plannedSets in 1..10000)
        java.time.LocalDate.parse(localDate)
        java.time.ZoneId.of(zoneId)
    }
}

data class PerformedStep(
    val entryId: String,
    val exerciseId: String,
    val exerciseName: String,
    val round: Int,
    val setNumber: Int,
    val mode: WorkMode,
    val target: Int,
    val status: StepStatus,
    val elapsedMillis: Long,
    val actualReps: Int?,
    val actualWeightKg: Double?,
    val restElapsedMillis: Long? = null,
) {
    init {
        require(entryId.isNotBlank() && exerciseId.isNotBlank() && exerciseName.isNotBlank())
        require(round > 0 && setNumber > 0 && target > 0 && elapsedMillis >= 0)
        require(restElapsedMillis == null || restElapsedMillis >= 0)
        require(actualReps == null || (actualReps >= 0 && mode == WorkMode.Repetitions && status == StepStatus.Completed))
        require(actualWeightKg == null || (actualWeightKg.isFinite() && actualWeightKg >= 0))
    }
}

data class SessionRecord(val details: SessionDetails, val steps: List<PerformedStep>)

interface ExerciseRepository {
    suspend fun saveExercise(exercise: ExerciseDefinition)
    suspend fun exercises(): List<ExerciseDefinition>
}

interface ProgramRepository {
    suspend fun saveProgram(program: WorkoutProgram)
    suspend fun program(id: String): WorkoutProgram?
    suspend fun programs(): List<ProgramDetails>
    suspend fun orderedPrograms(): List<WorkoutProgram>
    suspend fun moveProgram(id: String, offset: Int)
    suspend fun deleteProgram(id: String)
}

interface SessionRepository {
    suspend fun recordSession(session: SessionRecord)
    suspend fun session(id: String): SessionRecord?
}
