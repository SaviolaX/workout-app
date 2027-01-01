package dev.saviola.personalworkout.domain

import java.time.LocalDate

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

data class ActivityDay(val date: LocalDate, val full: Int, val partial: Int)

data class ActivityWeek(val days: List<ActivityDay>, val performedSets: Int, val workMillis: Long)

fun activityWeek(today: LocalDate, calendarWeek: Boolean, sessions: List<SessionDetails>, progress: WorkoutProgress): ActivityWeek {
    val first = today.minusDays(if (calendarWeek) today.dayOfWeek.value - 1L else 6L)
    val last = first.plusDays(6)
    val week = sessions.filter { LocalDate.parse(it.localDate) in first..last }
    val byDay = week.groupBy { it.localDate }
    val days = (0L..6L).map { offset ->
        val date = first.plusDays(offset)
        val results = byDay[date.toString()].orEmpty().mapNotNull { progress.fulfillment[it.id] }
        ActivityDay(date, results.count { it.full }, results.count { !it.full && it.performed > 0 })
    }
    val ids = week.mapTo(mutableSetOf()) { it.id }
    val work = progress.exercises.values.sumOf { rows -> rows.sumOf { if (it.session.id in ids) it.workMillis else 0L } }
    return ActivityWeek(days, week.sumOf { progress.fulfillment[it.id]?.performed ?: 0 }, work)
}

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
