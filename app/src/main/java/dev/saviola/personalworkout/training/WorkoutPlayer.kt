package dev.saviola.personalworkout.training

import android.os.SystemClock
import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.domain.*
import dev.saviola.personalworkout.exercises.ExercisePlaceholder
import dev.saviola.personalworkout.exercises.catalog
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import java.util.UUID

internal class TrainingState(private val context: Context) {
    var sessionId: String? = null
        private set
    var cues = CuePreferences()
    var serviceAttached by mutableStateOf(false)
    var backgroundUnavailable by mutableStateOf(false)
    var phaseChanged: ((List<PlayerEffect>) -> Unit)? = null
    var engine by mutableStateOf<WorkoutEngine?>(null)
        private set
    var current by mutableStateOf<PlayerState?>(null)
        private set
    private var definitions = emptyMap<String, ExerciseDefinition>()

    fun start(program: WorkoutProgram, exercises: List<ExerciseDefinition>) {
        if (engine != null || program.entries.isEmpty()) return
        definitions = exercises.associateBy { it.id }
        val session = WorkoutEngine(ExecutionPlan(program), SystemClock::elapsedRealtime)
        engine = session
        current = session.state
        sessionId = UUID.randomUUID().toString()
        backgroundUnavailable = false
        try {
            context.startForegroundService(Intent(context, WorkoutService::class.java))
        } catch (_: IllegalStateException) {
            backgroundUnavailable = true
        } catch (_: SecurityException) {
            backgroundUnavailable = true
        }
    }

    fun fallbackName(id: String) = definitions[id]?.name ?: id

    fun dispatch(session: WorkoutEngine, revision: Long, action: PlayerAction) {
        if (engine !== session) return
        val previous = session.state.revision
        val effects = session.dispatch(action, revision)
        current = session.state
        if (previous != session.state.revision) phaseChanged?.invoke(effects)
    }

    fun close() {
        if (current?.finished != true) return
        engine = null
        current = null
        sessionId = null
        definitions = emptyMap()
    }
}

@Composable
private fun name(id: String, training: TrainingState): String =
    catalog.find { it.id == id }?.let { stringResource(it.name) } ?: training.fallbackName(id)

@Composable
internal fun WorkoutPlayer(training: TrainingState) {
    val engine = training.engine ?: return
    val state = training.current ?: return
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val notifications = context.getSystemService(NotificationManager::class.java)
    fun notificationsDisabled() = !notifications.areNotificationsEnabled() ||
        notifications.getNotificationChannel(WORKOUT_CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE
    var showDenied by remember { mutableStateOf(notificationsDisabled()) }
    DisposableEffect(owner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) showDenied = notificationsDisabled()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    var requested by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> showDenied = !granted }
    LaunchedEffect(engine) {
        if (!requested && Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requested = true
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(engine, owner, state.finished, state.paused, training.serviceAttached) {
        if (!training.serviceAttached && !state.finished && !state.paused) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (!engine.state.finished && !engine.state.paused) {
                training.dispatch(engine, engine.state.revision, PlayerAction.Tick)
                delay(200)
            }
        }
    }
    var stopping by rememberSaveable { mutableStateOf(false) }
    BackHandler { if (state.finished) training.close() else stopping = true }
    fun send(action: PlayerAction) = training.dispatch(engine, state.revision, action)
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(WorkoutSpacing.screen)) {
        Text(engine.plan.program.name, style = MaterialTheme.typography.titleLarge)
        Text(stringResource(when (state.phase) {
            Phase.Preparation -> R.string.player_prepare
            Phase.TimedWork -> R.string.timed
            Phase.RepWork -> R.string.reps
            Phase.Rest -> R.string.player_rest
            Phase.Completed -> R.string.player_complete
            Phase.Cancelled -> R.string.player_cancelled
        }), style = MaterialTheme.typography.headlineMedium)
        if (state.finished) {
            Button(onClick = training::close) { Text(stringResource(R.string.player_done)) }
            return@Column
        }
        if (training.backgroundUnavailable) Text(stringResource(R.string.foreground_only))
        if (showDenied) Text(stringResource(R.string.notifications_hidden))
        val sets = engine.plan.sets
        val set = sets[state.index]
        ExercisePlaceholder()
        Text(name(set.entry.exerciseId, training), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.player_progress, state.index + 1, sets.size))
        Text(stringResource(R.string.player_position, set.round, engine.plan.program.rounds, set.number, set.entry.sets))
        if (state.paused) Text(stringResource(R.string.player_paused))
        val remaining = engine.remainingMillis
        Text(if (remaining == null) stringResource(R.string.player_target, set.entry.target)
            else stringResource(R.string.player_seconds, (remaining + 999) / 1000), style = MaterialTheme.typography.displayMedium)
        val next = sets.getOrNull(if (state.phase == Phase.Preparation) state.index else state.index + 1)
        if (next != null) Text(stringResource(R.string.player_next, name(next.entry.exerciseId, training)))
        if (state.phase == Phase.RepWork) {
            var reps by rememberSaveable(state.index) { mutableStateOf(set.entry.target.toString()) }
            var weight by rememberSaveable(state.index) { mutableStateOf("") }
            OutlinedTextField(reps, { reps = it }, singleLine = true, label = { Text(stringResource(R.string.actual_reps)) })
            OutlinedTextField(weight, { weight = it }, singleLine = true, label = { Text(stringResource(R.string.actual_weight)) })
            val count = reps.toIntOrNull()
            val kg = weight.replace(',', '.').toDoubleOrNull()
            Button(enabled = !state.paused && count != null && count >= 0 &&
                (weight.isBlank() || (kg != null && kg.isFinite() && kg >= 0)),
                onClick = { count?.let { send(PlayerAction.Confirm(it, kg)) } }) { Text(stringResource(R.string.confirm_set)) }
        }
        Row {
            Button(onClick = { send(if (state.paused) PlayerAction.Resume else PlayerAction.Pause) }) {
                Text(stringResource(if (state.paused) R.string.player_resume else R.string.player_pause))
            }
            TextButton(enabled = !state.paused, onClick = { send(PlayerAction.Skip) }) { Text(stringResource(R.string.player_skip)) }
        }
        TextButton(onClick = { stopping = true }) { Text(stringResource(R.string.player_stop)) }
    }
    if (stopping && !state.finished) AlertDialog(onDismissRequest = { stopping = false },
        title = { Text(stringResource(R.string.confirm_stop)) },
        confirmButton = { TextButton(onClick = { stopping = false; send(PlayerAction.Cancel) }) { Text(stringResource(R.string.player_stop)) } },
        dismissButton = { TextButton(onClick = { stopping = false }) { Text(stringResource(R.string.keep_workout)) } })
}
