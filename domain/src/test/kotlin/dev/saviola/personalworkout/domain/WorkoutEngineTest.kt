package dev.saviola.personalworkout.domain

import org.junit.Assert.*
import org.junit.Test

class WorkoutEngineTest {
    private var time = 100L
    private val timed = ProgramEntry("a", "builtin:squat", WorkMode.Timed, 2, 1, 1)
    private val manual = timed.copy(id = "b", mode = WorkMode.Repetitions, target = 10)
    private fun program(entries: List<ProgramEntry>, prep: Int = 1, rounds: Int = 1) =
        WorkoutProgram(ProgramDetails("p", "Routine", prep, rounds, 0, 0), entries)
    private fun engine(vararg entries: ProgramEntry, prep: Int = 1, rounds: Int = 1) =
        WorkoutEngine(ExecutionPlan(program(entries.toList(), prep, rounds))) { time }
    private fun WorkoutEngine.send(action: PlayerAction = PlayerAction.Tick, delay: Long = 0,
        revision: Long = state.revision): List<PlayerEffect> {
        time += delay
        return dispatch(action, revision)
    }

    @Test fun planCopiesEntriesAndRejectsEmptyOrOversizedPlans() {
        val source = mutableListOf(timed.copy(sets = 2), manual)
        val plan = ExecutionPlan(program(source, rounds = 2))
        source.clear()
        assertEquals(listOf("a", "a", "b", "a", "a", "b"), plan.sets.map { it.entry.id })
        assertEquals(listOf(1, 2, 1, 1, 2, 1), plan.sets.map { it.number })
        assertEquals(listOf(1, 1, 1, 2, 2, 2), plan.sets.map { it.round })
        assertThrows(IllegalArgumentException::class.java) { engine() }
        assertThrows(IllegalArgumentException::class.java) { engine(timed.copy(sets = 100), manual, rounds = 100) }
    }

    @Test fun replaceOnlyUnstartedEntryInSelectedRoundWhilePaused() {
        val session = engine(timed.copy(sets = 2), manual, rounds = 2, prep = 0)
        val exercise = ExerciseDefinition("custom:alternate", "Alternate", "Hold", "", "", true, true, false, null)
        val action = PlayerAction.Replace(2, exercise)
        assertTrue(session.send(action).isEmpty())
        session.send(PlayerAction.Pause)
        assertFalse(session.canReplace(0))
        assertFalse(session.canReplace(1))
        assertFalse(session.canReplace(4))
        assertTrue(session.send(action, revision = session.state.revision - 1).isEmpty())
        assertTrue(session.send(action).single() is PlayerEffect.Replaced)
        assertEquals(exercise.id, session.plan.sets[2].entry.exerciseId)
        assertEquals(30, session.plan.sets[2].entry.target)
        assertEquals(manual, session.plan.sets[5].entry)
    }

    @Test fun halfwayUsesActiveTimeOncePerTimedSet() {
        val entry = timed.copy(target = 9, sets = 2, restSeconds = 4)
        val session = engine(entry, manual, prep = 2)
        fun halfway(action: PlayerAction = PlayerAction.Tick, delay: Long = 0) =
            PlayerEffect.Halfway in session.send(action, delay)
        assertFalse(halfway(delay = 1000)) // Preparation
        assertFalse(halfway(delay = 1000))
        assertFalse(halfway(PlayerAction.Pause, 4499))
        assertFalse(halfway(PlayerAction.Resume, 60_000))
        assertTrue(halfway(delay = 1))
        val restored = engine(entry, manual, prep = 2)
        restored.recover(session.state)
        restored.send(PlayerAction.Resume)
        assertFalse(PlayerEffect.Halfway in restored.send(delay = 100))
        assertFalse(halfway(delay = 4500))
        assertFalse(halfway(delay = 2000)) // Rest
        assertFalse(halfway(delay = 2000))
        assertTrue(halfway(delay = 4720)) // Next set, between scheduler ticks
        assertFalse(halfway(delay = 4280))
        assertFalse(halfway(delay = 4000))
        assertFalse(halfway(delay = 5000)) // Manual repetitions
    }

    @Test fun lateTicksAndLeavingTheSetDoNotAnnounceHalfway() {
        val entry = timed.copy(target = 20)
        for (action in listOf(PlayerAction.Pause, PlayerAction.Skip, PlayerAction.Cancel)) {
            val session = engine(entry, prep = 0)
            assertFalse(PlayerEffect.Halfway in session.send(action, 10_000))
        }
        val session = engine(entry, prep = 0)
        assertFalse(PlayerEffect.Halfway in session.send(delay = 12_000))
    }

    @Test fun extensionsSurviveRecoveryAndApplyOnlyToTheCurrentRest() {
        val entry = timed.copy(sets = 3)
        val session = engine(entry, prep = 0)
        session.send(PlayerAction.ExtendRest)
        assertEquals(2000L, session.remainingMillis)
        session.send(delay = 2000)
        val revision = session.state.revision
        session.send(PlayerAction.ExtendRest, delay = 500)
        session.send(PlayerAction.ExtendRest, revision = revision)
        assertEquals(15_500L, session.remainingMillis)
        session.send(PlayerAction.ExtendRest)
        val restored = engine(entry, prep = 0)
        restored.recover(session.state)
        restored.send(PlayerAction.Resume, delay = 60_000)
        assertEquals(30_500L, restored.remainingMillis)
        val effects = restored.send(PlayerAction.ExtendRest, delay = 30_500)
        assertEquals(PlayerEffect.RestEnded(0, 31_000), effects.filterIsInstance<PlayerEffect.RestEnded>().single())
        assertEquals(Phase.TimedWork, restored.state.phase)
        restored.send(delay = 2000)
        assertEquals(1000L, restored.remainingMillis)
    }

    @Test fun countdownRespectsPauseAndCombinesCoincidentBoundaries() {
        val session = engine(timed.copy(target = 4, restSeconds = 2), manual, prep = 4)
        val signals = CountdownSignals()
        fun sample() = signals.sample(session.state, session.remainingMillis)
        fun tick(ms: Long): WorkoutTone? { session.send(delay = ms); return sample() }
        assertNull(sample())
        assertEquals(WorkoutTone.Short, tick(1000))
        assertNull(tick(300))
        session.send(PlayerAction.Pause)
        assertNull(tick(5000))
        assertTrue(session.send(PlayerAction.Resume).isEmpty())
        assertNull(sample())
        assertEquals(WorkoutTone.Short, tick(700))
        assertEquals(WorkoutTone.Short, tick(1000))
        assertEquals(WorkoutTone.Boundary, tick(1000))
        repeat(3) { assertEquals(WorkoutTone.Short, tick(1000)) }
        assertEquals(WorkoutTone.Boundary, tick(1000)) // Work ends, two-second rest begins.
        assertNull(tick(200))
        assertEquals(WorkoutTone.Short, tick(800))
        assertEquals(WorkoutTone.Boundary, tick(1000))
        assertNull(tick(120000)) // Manual set has no deadline.
        session.send(PlayerAction.Confirm(10, null))
        assertEquals(WorkoutTone.Boundary, sample())
        assertNull(sample())
    }

    @Test fun skipExerciseOnlyAffectsCurrentEntryAndRound() {
        val session = engine(manual.copy(sets = 3), manual.copy(id = "again"), prep = 0, rounds = 2)
        session.send(PlayerAction.Pause)
        assertTrue(session.send(PlayerAction.SkipExercise).isEmpty())
        session.send(PlayerAction.Resume)
        session.send(PlayerAction.SkipWithoutRest, 180)
        val revision = session.state.revision
        val skipped = session.send(PlayerAction.SkipExercise, 90).filterIsInstance<PlayerEffect.Step>()
        assertEquals(listOf(90L, 0L), skipped.map { it.elapsedMillis })
        assertTrue(skipped.all { it.status == StepStatus.Skipped && it.actualReps == null && it.actualWeightKg == null })
        assertTrue(session.send(PlayerAction.SkipExercise, revision = revision).isEmpty())
        assertEquals("again", session.plan.sets[session.state.index].entry.id)
        session.send(PlayerAction.SkipExercise)
        assertEquals(2, session.plan.sets[session.state.index].round)
        session.send(PlayerAction.SkipExercise)
        val last = session.send(PlayerAction.SkipWithoutRest)
        assertEquals(1, last.filterIsInstance<PlayerEffect.Step>().size)
        assertEquals(PlayerEffect.Finished(SessionStatus.Completed), last.last())
        assertTrue(session.send(PlayerAction.SkipWithoutRest).isEmpty())
        val repeated = engine(manual.copy(sets = 3), prep = 0, rounds = 2)
        repeated.send(PlayerAction.SkipExercise)
        assertEquals(3, repeated.state.index)
    }

    @Test fun shortenedRestSurvivesRecoveryAndEndsOnlyOnce() {
        val entry = manual.copy(restSeconds = 36, sets = 2)
        val session = engine(entry, prep = 0)
        session.send(PlayerAction.Skip)
        session.send(PlayerAction.ShortenRest, 1500)
        assertEquals(19_500L, session.remainingMillis)
        val restored = engine(entry, prep = 0)
        restored.recover(session.state)
        assertTrue(restored.send(PlayerAction.ShortenRest, 60_000).isEmpty())
        restored.send(PlayerAction.Resume)
        restored.send(PlayerAction.ShortenRest)
        val revision = restored.state.revision
        val end = restored.send(PlayerAction.ShortenRest, 500)
        assertEquals(listOf(PlayerEffect.RestEnded(0, 2000), PlayerEffect.Cue(Phase.RepWork)), end)
        assertTrue(restored.send(PlayerAction.ShortenRest, revision = revision).isEmpty())
        assertEquals(1, restored.state.index)
    }

    @Test fun correctingAResultDoesNotMoveTheRestDeadlineOrTouchTheFollowingSet() {
        val session = engine(manual.copy(sets = 2), prep = 0)
        session.send(PlayerAction.Confirm(7, 3.0))
        val deadline = session.phaseDeadlineMillis
        val revision = session.state.revision
        val edit = PlayerAction.CorrectSet(9, null)
        assertEquals(listOf(PlayerEffect.SetCorrected(0, 9, null)), session.send(edit, 300))
        assertEquals(deadline, session.phaseDeadlineMillis)
        assertTrue(session.send(edit, revision = revision).isEmpty())
        assertEquals(700L, session.remainingMillis)
        val effects = session.send(edit, 700)
        assertEquals(listOf(PlayerEffect.RestEnded(0, 1000), PlayerEffect.Cue(Phase.RepWork)), effects)
        assertTrue(session.send(edit).isEmpty())
    }

    @Test fun recoveryUsesSavedProgressEvenWithAnUnrelatedClockAnchor() {
        val original = engine(timed, prep = 0)
        original.send(delay = 1250)
        val saved = original.state
        for (newClock in listOf(0L, 86_400_000L)) {
            time = newClock
            val restored = engine(timed, prep = 0)
            restored.recover(saved)
            assertTrue(restored.send(PlayerAction.Resume, revision = saved.revision).isEmpty())
            assertTrue(restored.state.paused)
            restored.send(PlayerAction.Resume, delay = 100000)
            assertEquals(750L, restored.remainingMillis)
            val effects = restored.send(delay = 750)
            assertEquals(2000L, effects.filterIsInstance<PlayerEffect.Step>().single().elapsedMillis)
            assertEquals(PlayerEffect.Finished(SessionStatus.Completed), effects.last())
        }
        val interrupted = engine(timed, prep = 0)
        interrupted.recover(saved)
        assertEquals(listOf(PlayerEffect.Finished(SessionStatus.Interrupted)),
            interrupted.send(PlayerAction.FinishInterrupted, delay = 10000))
    }

    @Test fun exactBoundariesAndStaleSkipDoNotTouchFollowingStep() {
        val engine = engine(timed, manual)
        engine.send(delay = 999)
        assertEquals(1L, engine.remainingMillis)
        engine.send(PlayerAction.Skip, delay = 1)
        assertEquals(Phase.TimedWork, engine.state.phase)
        val steps = engine.send(delay = 2000).filterIsInstance<PlayerEffect.Step>()
        assertEquals(2000L, steps.single().elapsedMillis)
        assertEquals(StepStatus.Completed, steps.single().status)
        assertEquals(Phase.Rest, engine.state.phase)
        engine.send(delay = 1000)
        assertEquals(Phase.RepWork, engine.state.phase)
        assertNull(engine.remainingMillis)
        assertTrue(engine.send(delay = 60000).isEmpty())
        assertTrue(engine.send(PlayerAction.Confirm(-1, null)).isEmpty())
        assertTrue(engine.send(PlayerAction.Confirm(0, null)).isEmpty())
        engine.send(PlayerAction.Pause)
        assertTrue(engine.send(PlayerAction.Confirm(1, 0.0)).isEmpty())
        engine.send(PlayerAction.Resume)
        assertTrue(engine.send(PlayerAction.Confirm(6, Double.NaN)).isEmpty())
        val effects = engine.send(PlayerAction.Confirm(1, 0.0))
        val result = effects.filterIsInstance<PlayerEffect.Step>().single()
        assertEquals(1, result.actualReps)
        assertEquals(0.0, result.actualWeightKg!!, 0.0)
        assertEquals(60000L, result.elapsedMillis)
        assertEquals(PlayerEffect.Finished(SessionStatus.Completed), effects.last())
        assertTrue(engine.send(PlayerAction.Confirm(6, null)).isEmpty())
    }

    @Test fun delayedTickCrossesRoundsWithoutFinalRestOrCueBurst() {
        val engine = engine(timed.copy(sets = 2, restSeconds = 0), manual, prep = 0, rounds = 2)
        val first = engine.send(delay = 9000)
        assertEquals(2, first.filterIsInstance<PlayerEffect.Step>().size)
        assertEquals(listOf(PlayerEffect.Cue(Phase.RepWork)), first.filterIsInstance<PlayerEffect.Cue>())
        assertEquals(5000L, engine.state.elapsedMillis)
        val revision = engine.state.revision
        val skipped = engine.send(PlayerAction.Skip).filterIsInstance<PlayerEffect.Step>().single()
        assertEquals(StepStatus.Skipped, skipped.status)
        assertNull(skipped.actualReps)
        assertNull(skipped.actualWeightKg)
        engine.send(PlayerAction.Skip, revision = revision)
        assertEquals(Phase.Rest, engine.state.phase)
        engine.send(PlayerAction.Skip)
        assertEquals(2, engine.plan.sets[engine.state.index].round)
        engine.send(delay = 8000)
        engine.send(PlayerAction.Skip)
        assertEquals(Phase.Completed, engine.state.phase)
    }

    @Test fun pauseAndResumeExcludeDelayInEveryActivePhase() {
        val engine = engine(timed, manual)
        for (phase in listOf(Phase.Preparation, Phase.TimedWork, Phase.Rest, Phase.RepWork)) {
            assertEquals(phase, engine.state.phase)
            engine.send(PlayerAction.Pause, delay = 150)
            val paused = engine.state
            engine.send(PlayerAction.Pause, delay = 10000)
            engine.send(PlayerAction.Skip)
            engine.send(PlayerAction.Confirm(8, null))
            assertEquals(paused, engine.state)
            engine.send(PlayerAction.Resume, delay = 9000)
            assertEquals(150L, engine.state.elapsedMillis)
            assertFalse(engine.state.paused)
            val steps = engine.send(PlayerAction.Skip, delay = 50).filterIsInstance<PlayerEffect.Step>()
            if (phase == Phase.TimedWork || phase == Phase.RepWork) assertEquals(200L, steps.single().elapsedMillis)
        }
    }

    @Test fun cancellationAndLongTimedSessionFinalizeOnce() {
        val paused = engine(manual)
        paused.send(PlayerAction.Pause)
        assertEquals(listOf(PlayerEffect.Finished(SessionStatus.Cancelled)), paused.send(PlayerAction.Cancel))
        assertTrue(paused.send(PlayerAction.Resume).isEmpty())
        val engine = engine(timed.copy(sets = 100, target = 86400), rounds = 100)
        val effects = engine.send(delay = 1_000_000_000_000)
        assertEquals(10000, effects.filterIsInstance<PlayerEffect.Step>().size)
        val rests = effects.filterIsInstance<PlayerEffect.RestEnded>()
        assertEquals((0 until 9999).toList(), rests.map { it.setIndex })
        assertTrue(rests.all { it.elapsedMillis == 1000L })
        assertEquals(PlayerEffect.Finished(SessionStatus.Completed), effects.last())
        assertTrue(effects.none { it is PlayerEffect.Cue })
        assertTrue(engine.send(PlayerAction.Cancel).isEmpty())
    }

    @Test fun finishedSkippedAndInterruptedRestsUseObservedUnpausedTime() {
        for (action in listOf(PlayerAction.Skip, PlayerAction.Cancel, PlayerAction.FinishInterrupted)) {
            val session = engine(timed, manual, prep = 0)
            session.send(delay = 2300)
            session.send(PlayerAction.Pause)
            if (action == PlayerAction.FinishInterrupted) session.recover(session.state)
            else session.send(PlayerAction.Resume, delay = 90_000)
            val effects = session.send(action)
            assertEquals(PlayerEffect.RestEnded(0, 300), effects.filterIsInstance<PlayerEffect.RestEnded>().single())
        }
    }
}
