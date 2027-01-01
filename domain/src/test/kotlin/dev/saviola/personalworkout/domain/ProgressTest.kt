package dev.saviola.personalworkout.domain

import org.junit.Assert.*
import org.junit.Test

class ProgressTest {
    private val session = SessionDetails("first", "p", "Plan", 100, 5000, "2026-01-01", "UTC", SessionStatus.Completed)
    private val set = PerformedStep("entry", "custom:a", "Original", 1, 1, WorkMode.Repetitions,
        100, StepStatus.Completed, 500, 4, 2.5, 250)

    @Test fun groupsByIdentityAndSessionUsingOnlyMeasuredResults() {
        val stopped = session.copy(id = "second", startedAtMillis = 200, status = SessionStatus.Cancelled)
        val skipped = set.copy(setNumber = 2, status = StepStatus.Skipped, elapsedMillis = 10, actualReps = null)
        val timed = set.copy(exerciseId = "custom:b", mode = WorkMode.Timed, actualReps = null, actualWeightKg = null)
        val result = calculateProgress(listOf(
            SessionRecord(session, listOf(set, skipped, timed, set.copy(setNumber = 3, actualReps = 1, actualWeightKg = 3.5))),
            SessionRecord(stopped, listOf(set.copy(exerciseName = "Renamed", actualReps = 0, actualWeightKg = null))),
            SessionRecord(session.copy(id = "empty", status = SessionStatus.Interrupted), emptyList()),
        ))
        assertEquals(0, result.completedWorkouts)
        assertEquals(2010L, result.workMillis)
        assertEquals(listOf(
            ExerciseSessionResult(stopped, "Renamed", 0, 500, null, null),
            ExerciseSessionResult(session, "Original", 2, 1010, 5, 3.5),
        ), result.exercises.getValue("custom:a"))
        assertEquals(ExerciseSessionResult(session, "Original", 1, 500, null, null),
            result.exercises.getValue("custom:b").single())
    }

    @Test fun emptyAndSkippedWorkDoNotInventConfirmedResults() {
        assertEquals(WorkoutProgress(0, 0, emptyMap()), calculateProgress(emptyList()))
        val skipped = set.copy(status = StepStatus.Skipped, actualReps = null)
        val result = calculateProgress(listOf(SessionRecord(session, listOf(skipped))))
        assertEquals(ExerciseSessionResult(session, "Original", 0, 500, null, null),
            result.exercises.getValue(set.exerciseId).single())
    }

    @Test fun calendarWeekRollsOverOnMondayWithoutLosingPartialWork() {
        val sunday = java.time.LocalDate.of(2027, 1, 3)
        val records = listOf(SessionRecord(session.copy(localDate = sunday.toString()), listOf(set)),
            SessionRecord(session.copy(id = "mon", localDate = sunday.plusDays(1).toString(), plannedSets = 2),
                listOf(set, set.copy(status = StepStatus.Skipped, actualReps = null, elapsedMillis = 25))))
        val progress = calculateProgress(records)
        fun week(date: java.time.LocalDate) = activityWeek(date, true, records.map { it.details }, progress)
        assertEquals(ActivityDay(sunday, 1, 0), week(sunday).days.last())
        val next = week(sunday.plusDays(1))
        assertEquals(ActivityDay(sunday.plusDays(1), 0, 1), next.days.first())
        assertEquals(1, next.performedSets)
        assertEquals(525L, next.workMillis)
    }

    @Test fun fulfillmentUsesOnlyEvidenceFromTheRecordedSession() {
        val skipped = set.copy(status = StepStatus.Skipped, actualReps = null)
        fun result(steps: List<PerformedStep>, status: SessionStatus = SessionStatus.Completed) =
            SessionRecord(session.copy(status = status), steps).fulfillment()
        assertTrue(result(List(10) { set }).full)
        assertEquals(10, result(listOf(set) + List(9) { skipped }).percent)
        assertEquals(0, result(List(10) { skipped }).percent)
        assertEquals(66, result(listOf(set, set, skipped)).percent)
        assertEquals(SetFulfillment(2, null), result(listOf(set, set), SessionStatus.Cancelled))
        assertNull(result(listOf(set), SessionStatus.Interrupted).percent)
        assertFalse(result(emptyList()).full)
    }
}
