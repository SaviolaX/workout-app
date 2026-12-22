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
        assertEquals(1, result.completedWorkouts)
        assertEquals(2010L, result.workMillis)
        assertEquals(listOf(
            ExerciseSessionResult(stopped, "Renamed", 1, 500, 0, null),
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
}
