package dev.saviola.personalworkout.domain

val PerformedStep.countsAsPerformed: Boolean
    get() = status == StepStatus.Completed && (mode == WorkMode.Timed || (actualReps ?: 0) > 0)

data class SetFulfillment(val performed: Int, val planned: Int?) {
    val full get() = performed > 0 && performed == planned
    val percent get() = planned?.takeIf { it > 0 }?.let { (100L * performed / it).toInt() }
}

fun SessionRecord.fulfillment() = SetFulfillment(steps.count { it.countsAsPerformed },
    details.plannedSets ?: steps.size.takeIf { it > 0 && details.status == SessionStatus.Completed })

data class ExerciseSessionResult(
    val session: SessionDetails,
    val exerciseName: String,
    val completedSets: Int,
    val workMillis: Long,
    val confirmedReps: Long?,
    val heaviestRecordedKg: Double?,
)

data class WorkoutProgress(
    val completedWorkouts: Int,
    val workMillis: Long,
    val exercises: Map<String, List<ExerciseSessionResult>>,
    val fulfillment: Map<String, SetFulfillment> = emptyMap(),
)

/** Each exercise has one result per recorded session, newest first, including partial sessions. */
fun calculateProgress(records: List<SessionRecord>): WorkoutProgress {
    val exercises = mutableMapOf<String, MutableList<ExerciseSessionResult>>()
    var totalWork = 0L
    val newestFirst = compareByDescending<SessionRecord> { it.details.startedAtMillis }.thenBy { it.details.id }
    for (record in records.sortedWith(newestFirst)) {
        for ((id, steps) in record.steps.groupBy { it.exerciseId }) {
            val completed = steps.filter { it.countsAsPerformed }
            val reps = completed.mapNotNull { it.actualReps }
            val work = steps.sumOf { it.elapsedMillis }
            totalWork += work
            exercises.getOrPut(id) { mutableListOf() }.add(ExerciseSessionResult(
                session = record.details,
                exerciseName = steps.first().exerciseName,
                completedSets = completed.size,
                workMillis = work,
                confirmedReps = if (reps.isEmpty()) null else reps.sumOf { it.toLong() },
                heaviestRecordedKg = completed.mapNotNull { it.actualWeightKg }.maxOrNull(),
            ))
        }
    }
    val fulfillment = records.associate { it.details.id to it.fulfillment() }
    return WorkoutProgress(fulfillment.values.count { it.full }, totalWork, exercises, fulfillment)
}
