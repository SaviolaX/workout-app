package dev.saviola.personalworkout.domain

import java.util.Collections

data class WorkSet(val entry: ProgramEntry, val round: Int, val number: Int)

data class RoundReplacement(val firstIndex: Int, val exerciseId: String, val mode: WorkMode, val target: Int)

fun ProgramEntry.replacement(index: Int, exercise: ExerciseDefinition): RoundReplacement {
    val newMode = when {
        !exercise.supportsTime -> WorkMode.Repetitions
        !exercise.supportsReps -> WorkMode.Timed
        else -> mode
    }
    val newTarget = if (newMode == mode) target else if (newMode == WorkMode.Timed) 30 else 10
    return RoundReplacement(index, exercise.id, newMode, newTarget)
}

class ExecutionPlan(program: WorkoutProgram, replacements: List<RoundReplacement> = emptyList()) {
    val program = program.details
    private val expanded = mutableListOf<WorkSet>()
    val sets: List<WorkSet> = Collections.unmodifiableList(expanded)

    init {
        val entries = program.entries.toList()
        require(entries.isNotEmpty())
        WorkoutProgram(program.details, entries) // Revalidate the snapshot before expansion.
        expanded.apply {
            for (round in 1..program.details.rounds) {
                for (entry in entries) {
                    for (number in 1..entry.sets) add(WorkSet(entry, round, number))
                }
            }
        }
        replacements.forEach(::replace)
    }

    internal fun replace(change: RoundReplacement) {
        val first = sets[change.firstIndex]
        require(first.number == 1)
        val entry = first.entry.copy(exerciseId = change.exerciseId, mode = change.mode, target = change.target)
        for (i in change.firstIndex until change.firstIndex + entry.sets) expanded[i] = sets[i].copy(entry = entry)
    }
}

enum class Phase { Preparation, TimedWork, RepWork, Rest, Completed, Cancelled, Interrupted }

data class PlayerState(
    val phase: Phase,
    val index: Int = 0,
    val elapsedMillis: Long = 0,
    val paused: Boolean = false,
    val revision: Long = 0,
    val extendedRestMillis: Long? = null,
) {
    val finished get() = phase == Phase.Completed || phase == Phase.Cancelled || phase == Phase.Interrupted
}

sealed interface PlayerAction {
    data object Tick : PlayerAction
    data object Pause : PlayerAction
    data object Resume : PlayerAction
    data object Skip : PlayerAction
    data object SkipWithoutRest : PlayerAction
    data object SkipExercise : PlayerAction
    data object ExtendRest : PlayerAction
    data object ShortenRest : PlayerAction
    data object Cancel : PlayerAction
    data object FinishInterrupted : PlayerAction
    data class Confirm(val reps: Int, val weightKg: Double?) : PlayerAction
    data class CorrectSet(val reps: Int, val weightKg: Double?) : PlayerAction
    data class Replace(val firstIndex: Int, val exercise: ExerciseDefinition) : PlayerAction
}

sealed interface PlayerEffect {
    data object Halfway : PlayerEffect
    data class Step(val set: WorkSet, val status: StepStatus, val elapsedMillis: Long,
        val actualReps: Int?, val actualWeightKg: Double?) : PlayerEffect
    data class Finished(val status: SessionStatus) : PlayerEffect
    data class RestEnded(val setIndex: Int, val elapsedMillis: Long) : PlayerEffect
    data class SetCorrected(val setIndex: Int, val reps: Int, val weightKg: Double?) : PlayerEffect
    data class Replaced(val change: RoundReplacement, val name: String) : PlayerEffect
    data class Cue(val phase: Phase) : PlayerEffect
}

/** One instance per session; its coordinator serializes UI, notification and clock inputs. */
class WorkoutEngine(val plan: ExecutionPlan, private val monotonicMillis: () -> Long) {
    private var lastTime = monotonicMillis()
    var state = PlayerState(if (plan.program.preparationSeconds > 0) Phase.Preparation else workPhase(0))
        private set

    val remainingMillis: Long? get() = durationMillis()?.minus(state.elapsedMillis)
    val phaseDeadlineMillis: Long? get() = if (state.paused) null else remainingMillis?.plus(lastTime)

    fun canReplace(index: Int) = state.paused && !state.finished && plan.sets.getOrNull(index)?.number == 1 &&
        (index > state.index || (index == state.index && state.phase == Phase.Preparation))

    fun recover(checkpoint: PlayerState) {
        require(!checkpoint.finished && checkpoint.index in plan.sets.indices)
        state = checkpoint.copy(paused = true, revision = checkpoint.revision + 1)
        lastTime = monotonicMillis()
    }

    private fun workPhase(index: Int) =
        if (plan.sets[index].entry.mode == WorkMode.Timed) Phase.TimedWork else Phase.RepWork

    private fun durationMillis(): Long? = when (state.phase) {
        Phase.Preparation -> plan.program.preparationSeconds * 1000L
        Phase.TimedWork -> plan.sets[state.index].entry.target * 1000L
        Phase.Rest -> state.extendedRestMillis ?: (plan.sets[state.index].entry.restSeconds * 1000L)
        else -> null
    }

    fun dispatch(action: PlayerAction, revision: Long): List<PlayerEffect> {
        if (state.finished) return emptyList()
        val now = monotonicMillis()
        require(now >= lastTime) { "Monotonic clock moved backwards" }
        val delta = Math.subtractExact(now, lastTime)
        lastTime = now
        val before = state
        return buildList {
            if (!state.paused) advance(delta, this)
            if (revision == state.revision && !state.finished) {
                when (action) {
                    PlayerAction.Cancel -> finish(SessionStatus.Cancelled, this)
                    PlayerAction.FinishInterrupted -> if (state.paused) finish(SessionStatus.Interrupted, this)
                    PlayerAction.Pause -> if (!state.paused) setPaused(true)
                    PlayerAction.Resume -> if (state.paused) setPaused(false)
                    PlayerAction.Skip -> if (!state.paused) next(StepStatus.Skipped, null, this)
                    PlayerAction.SkipWithoutRest, PlayerAction.SkipExercise -> if (!state.paused &&
                        (state.phase == Phase.RepWork || state.phase == Phase.TimedWork)) {
                        val first = plan.sets[state.index]
                        do {
                            next(StepStatus.Skipped, null, this, takeRest = false)
                        } while (action == PlayerAction.SkipExercise && !state.finished &&
                            plan.sets[state.index].let { it.round == first.round && it.entry.id == first.entry.id })
                    }
                    PlayerAction.ShortenRest -> if (state.phase == Phase.Rest && !state.paused) {
                        if (checkNotNull(remainingMillis) <= 15_000L) next(StepStatus.Completed, null, this)
                        else state = state.copy(extendedRestMillis = checkNotNull(durationMillis()) - 15_000L,
                            revision = state.revision + 1)
                    }
                    PlayerAction.ExtendRest -> if (state.phase == Phase.Rest && !state.paused) {
                        state = state.copy(extendedRestMillis = checkNotNull(durationMillis()) + 15_000L,
                            revision = state.revision + 1)
                    }
                    is PlayerAction.CorrectSet -> if (state.phase == Phase.Rest &&
                        plan.sets[state.index].entry.mode == WorkMode.Repetitions && validResult(action.reps, action.weightKg)) {
                        add(PlayerEffect.SetCorrected(state.index, action.reps, action.weightKg))
                        state = state.copy(revision = state.revision + 1)
                    }
                    is PlayerAction.Confirm -> if (!state.paused && state.phase == Phase.RepWork &&
                        validResult(action.reps, action.weightKg)) {
                        next(StepStatus.Completed, action, this)
                    }
                    PlayerAction.Tick -> Unit
                    is PlayerAction.Replace -> if (canReplace(action.firstIndex) && !action.exercise.archived) {
                        val entry = plan.sets[action.firstIndex].entry
                        if (entry.exerciseId != action.exercise.id) {
                            val change = entry.replacement(action.firstIndex, action.exercise)
                            plan.replace(change)
                            add(PlayerEffect.Replaced(change, action.exercise.name))
                            state = state.copy(revision = state.revision + 1)
                        }
                    }
                }
            }
            if ((state.phase != before.phase || state.index != before.index) && !state.finished) {
                add(PlayerEffect.Cue(state.phase))
            } else if (state.phase == Phase.TimedWork && !state.paused && state.revision == before.revision) {
                val halfway = plan.sets[state.index].entry.target * 500L
                if (before.elapsedMillis < halfway && state.elapsedMillis in halfway until halfway + 1000L) {
                    add(PlayerEffect.Halfway)
                }
            }
        }
    }

    private fun advance(delta: Long, effects: MutableList<PlayerEffect>) {
        var left = delta
        while (!state.finished) {
            val remaining = remainingMillis
            if (remaining == null || left < remaining) {
                state = state.copy(elapsedMillis = Math.addExact(state.elapsedMillis, left))
                return
            }
            left -= remaining
            state = state.copy(elapsedMillis = state.elapsedMillis + remaining)
            next(StepStatus.Completed, null, effects)
        }
    }

    private fun setPaused(paused: Boolean) {
        state = state.copy(paused = paused, revision = state.revision + 1)
    }

    private fun validResult(reps: Int, kg: Double?) = reps > 0 && (kg == null || (kg.isFinite() && kg >= 0))

    private fun enter(phase: Phase, index: Int = state.index) {
        state = PlayerState(phase, index, revision = state.revision + 1)
    }

    private fun next(status: StepStatus, actual: PlayerAction.Confirm?, effects: MutableList<PlayerEffect>,
        takeRest: Boolean = true) {
        val index = state.index
        when (state.phase) {
            Phase.Preparation -> enter(workPhase(index))
            Phase.Rest -> {
                effects.add(PlayerEffect.RestEnded(index, state.elapsedMillis))
                enter(workPhase(index + 1), index + 1)
            }
            Phase.TimedWork, Phase.RepWork -> {
                val set = plan.sets[index]
                effects.add(PlayerEffect.Step(set, status, state.elapsedMillis, actual?.reps, actual?.weightKg))
                when {
                    index == plan.sets.lastIndex -> finish(SessionStatus.Completed, effects)
                    takeRest && set.entry.restSeconds > 0 -> enter(Phase.Rest)
                    else -> enter(workPhase(index + 1), index + 1)
                }
            }
            else -> Unit
        }
    }

    private fun finish(status: SessionStatus, effects: MutableList<PlayerEffect>) {
        if (state.phase == Phase.Rest) effects.add(PlayerEffect.RestEnded(state.index, state.elapsedMillis))
        enter(when (status) {
            SessionStatus.Completed -> Phase.Completed
            SessionStatus.Cancelled -> Phase.Cancelled
            SessionStatus.Interrupted -> Phase.Interrupted
        })
        effects.add(PlayerEffect.Finished(status))
    }
}
