package dev.saviola.personalworkout.domain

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
)

/** Each exercise has one result per recorded session, newest first, including partial sessions. */
fun calculateProgress(records: List<SessionRecord>): WorkoutProgress {
    val exercises = mutableMapOf<String, MutableList<ExerciseSessionResult>>()
    var totalWork = 0L
    val newestFirst = compareByDescending<SessionRecord> { it.details.startedAtMillis }.thenBy { it.details.id }
    for (record in records.sortedWith(newestFirst)) {
        for ((id, steps) in record.steps.groupBy { it.exerciseId }) {
            val completed = steps.filter { it.status == StepStatus.Completed }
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
    return WorkoutProgress(records.count { it.details.status == SessionStatus.Completed }, totalWork, exercises)
}
