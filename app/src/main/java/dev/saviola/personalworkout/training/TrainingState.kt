package dev.saviola.personalworkout.training

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteException
import android.os.SystemClock
import androidx.compose.runtime.*
import dev.saviola.personalworkout.data.ActiveWorkout
import dev.saviola.personalworkout.data.LocalWorkouts
import dev.saviola.personalworkout.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId
import java.util.UUID

internal class TrainingState(private val context: Context, private val workouts: LocalWorkouts) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Mutex()
    private var names = emptyMap<String, String>()
    var replacementCatalog = emptyList<ExerciseDefinition>()
        private set
    private var images = emptyMap<String, String?>()
    private var savedElapsed = 0L
    private val sessionWeights = mutableMapOf<String, Double>()
    private var latestWeights = emptyMap<String, PerformedStep>()
    private var previousSets = emptyMap<Triple<String, Int, Int>, PerformedStep>()

    private var lastRecordedStep by mutableStateOf<PerformedStep?>(null)
    val confirmedRestStep: PerformedStep? get() = lastRecordedStep?.takeIf {
        current?.phase == Phase.Rest && it.status == StepStatus.Completed && (it.actualReps ?: 0) > 0
    }

    private suspend fun loadSetMemory(program: WorkoutProgram) {
        val memory = workouts.weightMemory(program.details.id)
        latestWeights = memory.latest.associateBy { it.exerciseId }
        previousSets = memory.previousProgram.associateBy { Triple(it.entryId, it.round, it.setNumber) }
        restoreActiveResults(memory.active)
    }

    private fun restoreActiveResults(steps: List<PerformedStep>) {
        sessionWeights.clear()
        rememberWeights(steps)
        lastRecordedStep = steps.lastOrNull()
    }

    private fun rememberWeights(steps: List<PerformedStep>) {
        for (step in steps) {
            val kg = step.actualWeightKg ?: continue
            if (step.status == StepStatus.Completed && (step.actualReps ?: 0) > 0) sessionWeights[step.exerciseId] = kg
        }
    }

    fun suggestedWeight(id: String) = sessionWeights[id] ?: latestWeights[id]?.actualWeightKg
    fun latestWeightedSet(id: String) = latestWeights[id]
    fun previousWeightedSet(set: WorkSet) = previousSets[Triple(set.entry.id, set.round, set.number)]
        ?.takeIf { it.exerciseId == set.entry.exerciseId }
    var startedAtMillis = 0L
        private set
    var finishedAtMillis = 0L
        private set
    var ready by mutableStateOf(false)
        private set
    var storageError by mutableStateOf(false)
        private set
    var recovering by mutableStateOf(false)
        private set
    var sessionId: String? = null
        private set
    var cues = CuePreferences()
    private var voice: WorkoutVoice? = null
    private var countdown = CountdownSignals()
    private val signals by lazy { PhaseSignals(context) }
    var voiceUnavailable by mutableStateOf(false)
        private set
    var serviceAttached by mutableStateOf(false)
    var backgroundUnavailable by mutableStateOf(false)
    var phaseChanged: (() -> Unit)? = null
    var engine by mutableStateOf<WorkoutEngine?>(null)
        private set
    var current by mutableStateOf<PlayerState?>(null)
        private set
    var finalSteps by mutableStateOf(emptyList<PerformedStep>())
        private set

    init { restore() }

    private fun serialized(block: suspend () -> Unit) {
        scope.launch {
            lock.withLock {
                if (storageError) return@withLock
                try {
                    block()
                } catch (_: SQLiteException) {
                    storageError = true
                    ready = false
                    engine = null
                    current = null
                    context.stopService(Intent(context, WorkoutService::class.java))
                }
            }
        }
    }

    fun restore() {
        storageError = false
        serialized {
            val active = workouts.activeWorkout()
            if (active != null) {
                loadSetMemory(active.program)
                val session = WorkoutEngine(ExecutionPlan(active.program, active.replacements), SystemClock::elapsedRealtime)
                session.recover(active.state)
                countdown = CountdownSignals().apply { sample(session.state, session.remainingMillis) }
                names = active.names
                val exercises = workouts.exercises()
                replacementCatalog = exercises.filterNot { it.archived }
                images = exercises.associate { it.id to it.media }
                sessionId = active.id
                startedAtMillis = active.startedAtMillis
                engine = session
                current = session.state
                savedElapsed = session.state.elapsedMillis
            }
            recovering = active != null
            ready = true
        }
    }

    fun start(program: WorkoutProgram, exercises: List<ExerciseDefinition>) {
        serialized {
            if (!ready || engine != null || program.entries.isEmpty()) return@serialized
            names = exercises.associate { it.id to it.name }
            replacementCatalog = exercises.filterNot { it.archived }
            images = exercises.associate { it.id to it.media }
            val id = UUID.randomUUID().toString()
            val plan = ExecutionPlan(program)
            val initial = WorkoutEngine(plan, SystemClock::elapsedRealtime).state
            startedAtMillis = System.currentTimeMillis()
            workouts.startWorkout(ActiveWorkout(id, program, names, initial, startedAtMillis), ZoneId.systemDefault())
            loadSetMemory(program)
            val session = WorkoutEngine(plan, SystemClock::elapsedRealtime)
            engine = session
            current = session.state
            sessionId = id
            savedElapsed = 0
            startService()
            countdown = CountdownSignals()
            signal(session, vibrate = true)
            announce(session, starting = true)
        }
    }

    private fun speechDeadline(end: Long) = if (cues.sound) end - 3000L else end

    private fun announce(session: WorkoutEngine, starting: Boolean = false) {
        if (starting) {
            signals.cancelPendingSpeech()
            voice?.close()
            voice = null
            voiceUnavailable = false
        }
        if (!cues.voice) return
        val speaker = voice ?: WorkoutVoice(context) { voiceUnavailable = true }.also { voice = it }
        val state = session.state
        val id = session.plan.sets[state.index].entry.exerciseId
        val deadline = session.phaseDeadlineMillis?.let(::speechDeadline)
        signals.afterTone {
            if (cues.voice) speaker.announce(state.phase, id, fallbackName(id), state.finished, deadline)
        }
    }

    private fun signal(session: WorkoutEngine, vibrate: Boolean) {
        val tone = countdown.sample(session.state, session.remainingMillis)
        if (tone != null || vibrate) signals.play(cues, tone, vibrate) { voice?.pause() }
    }

    private fun startService() {
        backgroundUnavailable = false
        try {
            context.startForegroundService(Intent(context, WorkoutService::class.java))
        } catch (_: IllegalStateException) {
            backgroundUnavailable = true
        } catch (_: SecurityException) {
            backgroundUnavailable = true
        }
    }

    fun fallbackName(id: String) = names[id] ?: id
    fun image(id: String) = images[id]

    fun dispatch(session: WorkoutEngine, revision: Long, action: PlayerAction) {
        if (action == PlayerAction.Tick && lock.isLocked) return
        serialized {
            if (engine !== session) return@serialized
            if (action is PlayerAction.CorrectSet && (confirmedRestStep == null || recovering)) return@serialized
            val previous = session.state.revision
            val effects = session.dispatch(action, revision)
            val state = session.state
            val changed = state.revision != previous
            val halfway = PlayerEffect.Halfway in effects && cues.voice
            if (changed || halfway || state.elapsedMillis - savedElapsed >= 5000) {
                val steps = effects.filterIsInstance<PlayerEffect.Step>().map {
                    val entry = it.set.entry
                    PerformedStep(entry.id, entry.exerciseId, fallbackName(entry.exerciseId), it.set.round,
                        it.set.number, entry.mode, entry.target, it.status, it.elapsedMillis, it.actualReps, it.actualWeightKg,
                        restElapsedMillis = 0L)
                }
                val observedAt = System.currentTimeMillis()
                val correction = effects.filterIsInstance<PlayerEffect.SetCorrected>().singleOrNull()
                val replacement = effects.filterIsInstance<PlayerEffect.Replaced>().singleOrNull()
                val recorded = workouts.checkpoint(checkNotNull(sessionId), state, steps,
                    effects.filterIsInstance<PlayerEffect.Finished>().singleOrNull()?.status, observedAt,
                    effects.filterIsInstance<PlayerEffect.RestEnded>(), correction, replacement)
                if (replacement != null) names = names + (replacement.change.exerciseId to replacement.name)
                if (correction != null) restoreActiveResults(workouts.pendingResults())
                if (recorded != null) finalSteps = recorded
                rememberWeights(steps)
                if (steps.isNotEmpty()) lastRecordedStep = steps.last()
                if (state.finished) finishedAtMillis = observedAt
                savedElapsed = state.elapsedMillis
            }
            current = state
            signal(session, vibrate = effects.any { it is PlayerEffect.Cue || it == PlayerEffect.Finished(SessionStatus.Completed) })
            if (halfway && cues.voice) {
                val end = checkNotNull(session.phaseDeadlineMillis)
                val midpoint = end - session.plan.sets[state.index].entry.target * 500L
                voice?.announceHalfway(speechDeadline(end), midpoint + 1000L)
            }
            if (changed) {
                if (state.finished || effects.any { it is PlayerEffect.Cue }) announce(session)
                else if (state.paused) {
                    signals.cancelPendingSpeech()
                    voice?.pause()
                }
                phaseChanged?.invoke()
                if (recovering && !state.paused) {
                    recovering = false
                    if (!state.finished) startService()
                }
            }
        }
    }

    fun close() {
        if (current?.finished != true) return
        engine = null
        current = null
        sessionId = null
        names = emptyMap()
        finalSteps = emptyList()
    }
}
