package dev.saviola.personalworkout.training

import android.Manifest
import android.app.NotificationManager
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.domain.*
import dev.saviola.personalworkout.exercises.ExercisePicture
import dev.saviola.personalworkout.exercises.catalog
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext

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
    val scroll = key(state.phase, state.index) { rememberScrollState() }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(scroll).padding(WorkoutSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
        Text(engine.plan.program.name, style = MaterialTheme.typography.titleLarge)
        val phaseLabel = stringResource(when (state.phase) {
            Phase.Preparation -> R.string.player_prepare
            Phase.TimedWork -> R.string.timed
            Phase.RepWork -> R.string.reps
            Phase.Rest -> R.string.player_rest
            Phase.Completed -> R.string.player_complete
            Phase.Cancelled -> R.string.player_cancelled
            Phase.Interrupted -> R.string.player_interrupted
        })
        val activePhase = state.phase == Phase.TimedWork || state.phase == Phase.RepWork || state.phase == Phase.Rest
        if (!activePhase || training.recovering) Text(phaseLabel, style = MaterialTheme.typography.headlineMedium)
        if (training.voiceUnavailable) Text(stringResource(R.string.voice_unavailable), style = MaterialTheme.typography.bodySmall)
        if (state.finished) {
            val steps = training.finalSteps
            val total = engine.plan.sets.size
            val completed = remember(steps) { steps.count { it.status == StepStatus.Completed } }
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(WorkoutSpacing.screen),
                    verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                    Text(stringResource(R.string.summary_sets, completed, total), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.summary_skipped, steps.size - completed))
                    Text(stringResource(R.string.summary_unrecorded, total - steps.size))
                }
            }
            Button(onClick = training::close) { Text(stringResource(R.string.player_done)) }
            return@Column
        }
        if (training.recovering) {
            Text(stringResource(R.string.workout_recovery))
            Button(onClick = { send(PlayerAction.Resume) }) { Text(stringResource(R.string.player_resume)) }
            TextButton(onClick = { send(PlayerAction.FinishInterrupted) }) { Text(stringResource(R.string.finish_interrupted)) }
            return@Column
        }
        if (training.backgroundUnavailable) Text(stringResource(R.string.foreground_only))
        if (showDenied) Text(stringResource(R.string.notifications_hidden))
        val sets = engine.plan.sets
        val set = sets[state.index]
        val remaining = engine.remainingMillis
        val next = sets.getOrNull(state.index + 1)
        val nextName = next?.let { name(it.entry.exerciseId, training) }
        if (state.phase == Phase.Preparation && remaining != null) {
            PreparationCountdown(remaining, engine.plan.program.preparationSeconds, name(set.entry.exerciseId, training))
        } else {
            val resting = state.phase == Phase.Rest
            Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                color = if (resting) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(WorkoutSpacing.screen), verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                    Text(phaseLabel, style = MaterialTheme.typography.labelLarge)
                    if (!resting) Text(name(set.entry.exerciseId, training), style = MaterialTheme.typography.headlineSmall)
                    Text(if (remaining == null) stringResource(R.string.player_target, set.entry.target)
                        else stringResource(R.string.player_seconds, (remaining + 999) / 1000),
                        style = MaterialTheme.typography.displayMedium)
                    if (resting && nextName != null) Text(stringResource(R.string.player_next, nextName),
                        style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        if (state.paused) Text(stringResource(R.string.player_paused), style = MaterialTheme.typography.titleMedium)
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
        FlowRow(horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
            if (state.phase == Phase.Rest) {
                OutlinedButton(enabled = !state.paused, onClick = { send(PlayerAction.ExtendRest) }) {
                    Text(stringResource(R.string.player_extend_rest))
                }
            }
            Button(onClick = { send(if (state.paused) PlayerAction.Resume else PlayerAction.Pause) }) {
                Text(stringResource(if (state.paused) R.string.player_resume else R.string.player_pause))
            }
            TextButton(enabled = !state.paused, onClick = { send(PlayerAction.Skip) }) { Text(stringResource(R.string.player_skip)) }
            TextButton(onClick = { stopping = true }) { Text(stringResource(R.string.player_stop)) }
        }
        if (activePhase) {
            HorizontalDivider()
            Text(stringResource(R.string.player_progress, state.index + 1, sets.size))
            Text(stringResource(R.string.player_position, set.round, engine.plan.program.rounds, set.number, set.entry.sets))
            if (state.phase != Phase.Rest) {
                ExercisePicture(training.image(set.entry.exerciseId), set.entry.exerciseId)
                if (nextName != null) Text(stringResource(R.string.player_next, nextName), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
    if (stopping && !state.finished) AlertDialog(onDismissRequest = { stopping = false },
        title = { Text(stringResource(R.string.confirm_stop)) },
        confirmButton = { TextButton(onClick = { stopping = false; send(if (training.recovering) PlayerAction.FinishInterrupted else PlayerAction.Cancel) }) { Text(stringResource(R.string.player_stop)) } },
        dismissButton = { TextButton(onClick = { stopping = false }) { Text(stringResource(R.string.keep_workout)) } })
}

@Composable
private fun PreparationCountdown(remainingMillis: Long, durationSeconds: Int, firstExercise: String) {
    Surface(modifier = Modifier.fillMaxWidth().padding(vertical = WorkoutSpacing.optionGap),
        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(WorkoutSpacing.screen), verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.screen)) {
                CircularProgressIndicator(progress = { remainingMillis / (durationSeconds * 1000f) })
                Text(stringResource(R.string.player_seconds, (remainingMillis + 999) / 1000),
                    style = MaterialTheme.typography.displayMedium)
            }
            Text(stringResource(R.string.player_next, firstExercise), style = MaterialTheme.typography.titleMedium)
        }
    }
}
