package dev.saviola.personalworkout.training

import android.Manifest
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.designsystem.LocalWorkoutAccents
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.designsystem.WorkoutFormCard
import dev.saviola.personalworkout.designsystem.WorkoutSaveButton
import dev.saviola.personalworkout.domain.*
import dev.saviola.personalworkout.exercises.ExercisePicture
import dev.saviola.personalworkout.exercises.catalog
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext

@Composable
internal fun name(id: String, training: TrainingState): String =
    catalog.find { it.id == id }?.let { stringResource(it.name) } ?: training.fallbackName(id)

@Composable
internal fun WorkoutPlayer(training: TrainingState, onHome: () -> Unit, onStatistics: () -> Unit) {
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
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var replaceIndex by rememberSaveable(state.revision) { mutableStateOf<Int?>(null) }
    var skipAtRevision by rememberSaveable { mutableStateOf<Long?>(null) }
    BackHandler { if (state.finished) onHome() else stopping = true }
    if (state.finished) {
        WorkoutSummary(engine.plan, training, state.phase, onHome, onStatistics)
        return
    }
    fun send(action: PlayerAction) = training.dispatch(engine, state.revision, action)
    val scroll = key(state.phase, state.index) { rememberScrollState() }
    val screenModifier = if (engine.phaseDeadlineMillis != null) Modifier.keepScreenOn() else Modifier
    Column(screenModifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().imePadding()) {
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(WorkoutSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) body@{
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(engine.plan.program.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (!training.recovering) {
                    TextButton(onClick = { stopping = true }) { Text(stringResource(R.string.player_stop)) }
                }
            }
            val phaseLabel = stringResource(when (state.phase) {
                Phase.Preparation -> R.string.player_prepare
                Phase.TimedWork -> R.string.timed
                Phase.RepWork -> R.string.reps
                Phase.Rest -> R.string.player_rest
                else -> error("Expected an active workout phase")
            })
            val activePhase = state.phase == Phase.TimedWork || state.phase == Phase.RepWork || state.phase == Phase.Rest
            if (training.recovering) Text(phaseLabel, style = MaterialTheme.typography.headlineMedium)
            training.confirmedRestStep?.let { step ->
                val weight = step.actualWeightKg
                val reps = checkNotNull(step.actualReps)
                Text(if (weight == null) stringResource(R.string.confirmed_reps_only, reps)
                    else stringResource(R.string.confirmed_reps_weight, reps, weightText(weight)))
                if (!training.recovering) key(training.sessionId, state.index, state.revision) {
                    CorrectSet(reps, weight) { count, kg -> send(PlayerAction.CorrectSet(count, kg)) }
                }
            }
            if (training.recovering) {
                Text(stringResource(R.string.workout_recovery))
                Button(onClick = { send(PlayerAction.Resume) }) { Text(stringResource(R.string.player_resume)) }
                TextButton(onClick = { send(PlayerAction.FinishInterrupted) }) { Text(stringResource(R.string.finish_interrupted)) }
                return@body
            }
            val sets = engine.plan.sets
            val set = sets[state.index]
            val remaining = engine.remainingMillis
            val next = sets.getOrNull(state.index + 1)
            val nextName = next?.let { name(it.entry.exerciseId, training) }
            if (activePhase) {
                Text(stringResource(R.string.player_progress, state.index + 1, sets.size),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LinearProgressIndicator(progress = {
                    (state.index + if (state.phase == Phase.Rest) 1 else 0).toFloat() / sets.size
                }, modifier = Modifier.fillMaxWidth())
            }
            WorkoutFormCard {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap),
                    verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Text(phaseLabel, Modifier.padding(horizontal = 12.dp, vertical = 5.dp), style = MaterialTheme.typography.labelLarge)
                    }
                    if (state.paused) Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.inverseSurface) {
                        Text(stringResource(R.string.player_paused), Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (state.phase == Phase.TimedWork || state.phase == Phase.RepWork) {
                    Text(name(set.entry.exerciseId, training), style = MaterialTheme.typography.headlineMedium)
                    Surface(Modifier.fillMaxWidth().height(112.dp), shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer) {
                        ExercisePicture(training.image(set.entry.exerciseId), set.entry.exerciseId, workoutPaused = state.paused)
                    }
                }
                if (remaining != null) {
                    CountdownRing(remaining, state.elapsedMillis, Modifier.align(Alignment.CenterHorizontally))
                } else {
                    Text(stringResource(R.string.player_target, set.entry.target), style = MaterialTheme.typography.headlineMedium)
                }
                if (state.phase == Phase.Preparation || state.phase == Phase.Rest) {
                    val upcoming = if (state.phase == Phase.Preparation) name(set.entry.exerciseId, training) else nextName
                    if (upcoming != null) Text(stringResource(R.string.player_next, upcoming), style = MaterialTheme.typography.titleMedium)
                }
            }
            if (state.phase == Phase.RepWork) key(training.sessionId, state.index) {
                var reps by rememberSaveable { mutableStateOf(set.entry.target.toString()) }
                var weight by rememberSaveable {
                    mutableStateOf(training.suggestedWeight(set.entry.exerciseId)?.let(::weightText).orEmpty())
                }
                val previous = training.previousWeightedSet(set)
                val record = previous ?: training.latestWeightedSet(set.entry.exerciseId)
                if (record != null) {
                    Text(stringResource(if (previous != null) R.string.previous_set_weight else R.string.latest_set_weight,
                        checkNotNull(record.actualReps), weightText(checkNotNull(record.actualWeightKg))))
                }
                val count = reps.toIntOrNull()?.takeIf { it > 0 }
                StepperField(R.string.decrease_reps, R.string.increase_reps, onStep = { direction ->
                    val current = reps.toIntOrNull()?.toLong() ?: 0L
                    reps = (current + direction).coerceIn(1L, Int.MAX_VALUE.toLong()).toString()
                }) { field ->
                    OutlinedTextField(reps, { reps = it }, field, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text(stringResource(R.string.actual_reps)) }, isError = count == null,
                        supportingText = if (count == null) {{ Text(stringResource(R.string.invalid_actual_reps)) }} else null)
                }
                StepperField(R.string.decrease_weight, R.string.increase_weight, onStep = { direction ->
                    val kg = weight.replace(',', '.').toDoubleOrNull() ?: 0.0
                    if (kg.isFinite()) {
                        val adjusted = java.math.BigDecimal.valueOf(kg) + java.math.BigDecimal.valueOf(direction * 5L, 1)
                        weight = adjusted.max(java.math.BigDecimal.ZERO).stripTrailingZeros().toPlainString()
                    }
                }) { field ->
                    OutlinedTextField(weight, { weight = it }, field, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        label = { Text(stringResource(R.string.actual_weight)) })
                }
                val kg = weight.replace(',', '.').toDoubleOrNull()
                Button(enabled = !state.paused && count != null &&
                    (weight.isBlank() || (kg != null && kg.isFinite() && kg >= 0)),
                    onClick = { count?.let { send(PlayerAction.Confirm(it, kg)) } }) { Text(stringResource(R.string.confirm_set)) }
            }
            if (state.phase == Phase.Rest) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                    OutlinedButton(enabled = !state.paused, onClick = { send(PlayerAction.ShortenRest) }) {
                        Text(stringResource(R.string.player_shorten_rest))
                    }
                    OutlinedButton(enabled = !state.paused, onClick = { send(PlayerAction.ExtendRest) }) {
                        Text(stringResource(R.string.player_extend_rest))
                    }
                }
            }
            TextButton(onClick = { showQueue = true }) { Text(stringResource(R.string.workout_queue)) }
            if (activePhase) {
                WorkoutFormCard {
                    Text(stringResource(R.string.player_position, set.round, engine.plan.program.rounds, set.number, set.entry.sets),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (state.phase != Phase.Rest && nextName != null) {
                        Text(stringResource(R.string.player_next, nextName), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            if (training.voiceUnavailable) Text(stringResource(R.string.voice_unavailable), style = MaterialTheme.typography.bodySmall)
            if (training.backgroundUnavailable) Text(stringResource(R.string.foreground_only))
            if (showDenied) Text(stringResource(R.string.notifications_hidden))
        }
        if (!training.recovering) {
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(WorkoutSpacing.screen),
                horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                WorkoutSaveButton(stringResource(if (state.paused) R.string.player_resume else R.string.player_pause),
                    { send(if (state.paused) PlayerAction.Resume else PlayerAction.Pause) }, Modifier.weight(1f))
                OutlinedButton(onClick = { send(PlayerAction.Skip) }, enabled = !state.paused,
                    modifier = Modifier.weight(1f).heightIn(min = WorkoutSpacing.minimumTarget)) {
                    Text(stringResource(R.string.player_skip))
                }
            }
        }
    }
    if (showQueue) {
        val sets = engine.plan.sets
        AlertDialog(onDismissRequest = { showQueue = false }, title = { Text(stringResource(R.string.workout_queue)) },
            text = {
                Column {
                    LazyColumn(Modifier.weight(1f, fill = false),
                        state = rememberLazyListState(initialFirstVisibleItemIndex = state.index)) {
                        items(sets.size) { index ->
                            val set = sets[index]
                            Column(Modifier.padding(vertical = WorkoutSpacing.optionGap)) {
                                if (index == state.index) Text(stringResource(R.string.queue_current))
                                if (index == state.index + 1) Text(stringResource(R.string.queue_next))
                                Text(name(set.entry.exerciseId, training), style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(R.string.player_position, set.round, engine.plan.program.rounds,
                                    set.number, set.entry.sets))
                                if (engine.canReplace(index)) TextButton(onClick = {
                                    showQueue = false
                                    replaceIndex = index
                                }) { Text(stringResource(R.string.replace_in_round)) }
                            }
                        }
                    }
                    if (state.phase == Phase.TimedWork || state.phase == Phase.RepWork) {
                        TextButton(enabled = !state.paused, onClick = {
                            showQueue = false
                            send(PlayerAction.SkipWithoutRest)
                        }) { Text(stringResource(R.string.skip_without_rest)) }
                        TextButton(enabled = !state.paused, onClick = {
                            showQueue = false
                            skipAtRevision = state.revision
                        }) { Text(stringResource(R.string.skip_exercise)) }
                    }
                }
            }, confirmButton = { TextButton(onClick = { showQueue = false }) { Text(stringResource(R.string.close_queue)) } })
    }
    replaceIndex?.takeIf(engine::canReplace)?.let { index ->
        ReplacementDialog(training, engine.plan.sets[index], index, onClose = { replaceIndex = null }) { exercise ->
            replaceIndex = null
            send(PlayerAction.Replace(index, exercise))
        }
    }
    if (skipAtRevision == state.revision) AlertDialog(onDismissRequest = { skipAtRevision = null },
        title = { Text(stringResource(R.string.skip_exercise)) }, text = { Text(stringResource(R.string.skip_exercise_scope)) },
        confirmButton = { TextButton(onClick = {
            skipAtRevision = null
            send(PlayerAction.SkipExercise)
        }) { Text(stringResource(R.string.skip_exercise)) } },
        dismissButton = { TextButton(onClick = { skipAtRevision = null }) { Text(stringResource(R.string.keep_workout)) } })
    if (stopping) AlertDialog(onDismissRequest = { stopping = false },
        title = { Text(stringResource(R.string.confirm_stop)) },
        confirmButton = { TextButton(onClick = { stopping = false; send(if (training.recovering) PlayerAction.FinishInterrupted else PlayerAction.Cancel) }) { Text(stringResource(R.string.player_stop)) } },
        dismissButton = { TextButton(onClick = { stopping = false }) { Text(stringResource(R.string.keep_workout)) } })
}

@Composable
private fun ReplacementDialog(training: TrainingState, set: WorkSet, index: Int, onClose: () -> Unit,
    onConfirm: (ExerciseDefinition) -> Unit) {
    var selected by rememberSaveable(index) { mutableStateOf<String?>(null) }
    val choices = training.replacementCatalog.filterNot { it.id == set.entry.exerciseId }
    val exercise = choices.find { it.id == selected }
    @Composable fun label(item: ExerciseDefinition) =
        catalog.find { it.id == item.id }?.let { stringResource(it.name) } ?: item.name
    @Composable fun target(mode: WorkMode, count: Int) =
        stringResource(if (mode == WorkMode.Timed) R.string.player_seconds else R.string.player_target, count)
    AlertDialog(onDismissRequest = onClose, title = { Text(stringResource(R.string.replace_in_round)) },
        text = {
            if (exercise == null) LazyColumn {
                if (choices.isEmpty()) item { Text(stringResource(R.string.no_replacements)) }
                items(choices.size) { i ->
                    TextButton(onClick = { selected = choices[i].id }) { Text(label(choices[i])) }
                }
            } else {
                val change = set.entry.replacement(index, exercise)
                Column {
                    Text(stringResource(R.string.replace_scope, set.round, set.entry.sets))
                    Text("${name(set.entry.exerciseId, training)}: ${target(set.entry.mode, set.entry.target)}")
                    Text("${label(exercise)}: ${target(change.mode, change.target)}")
                }
            }
        }, confirmButton = {
            if (exercise != null) TextButton(onClick = { onConfirm(exercise) }) { Text(stringResource(R.string.replace_in_round)) }
        }, dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel_edit)) } })
}

@Composable
private fun CountdownRing(remainingMillis: Long, elapsedMillis: Long, modifier: Modifier = Modifier) {
    Box(modifier.sizeIn(minWidth = 128.dp, minHeight = 128.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(progress = { remainingMillis.toFloat() / (remainingMillis + elapsedMillis).coerceAtLeast(1L) },
            modifier = Modifier.matchParentSize(), strokeWidth = 6.dp, trackColor = LocalWorkoutAccents.current.countdownTrack)
        Text(stringResource(R.string.player_seconds, (remainingMillis + 999) / 1000),
            modifier = Modifier.padding(WorkoutSpacing.screen), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.headlineMedium)
    }
}

private fun weightText(kg: Double): String = java.math.BigDecimal.valueOf(kg).stripTrailingZeros().toPlainString()

@Composable
private fun CorrectSet(originalReps: Int, originalWeight: Double?, save: (Int, Double?) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { editing = true }) { Text(stringResource(R.string.correct_set)) }
    if (!editing) return
    var reps by rememberSaveable { mutableStateOf(originalReps.toString()) }
    var weight by rememberSaveable { mutableStateOf(originalWeight?.let(::weightText).orEmpty()) }
    val count = reps.toIntOrNull()?.takeIf { it > 0 }
    val kg = weight.replace(',', '.').toDoubleOrNull()
    AlertDialog(onDismissRequest = { editing = false }, title = { Text(stringResource(R.string.correct_set)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            OutlinedTextField(reps, { reps = it }, singleLine = true, isError = count == null,
                label = { Text(stringResource(R.string.actual_reps)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(weight, { weight = it }, singleLine = true,
                label = { Text(stringResource(R.string.actual_weight)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        } },
        confirmButton = { TextButton(enabled = count != null && (weight.isBlank() || kg != null && kg.isFinite() && kg >= 0),
            onClick = { editing = false; count?.let { save(it, kg) } }) { Text(stringResource(R.string.save_correction)) } },
        dismissButton = { TextButton(onClick = { editing = false }) { Text(stringResource(R.string.cancel_edit)) } })
}

@Composable
private fun StepperField(decrease: Int, increase: Int, onStep: (Int) -> Unit,
    field: @Composable (Modifier) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton("−", stringResource(decrease)) { onStep(-1) }
        field(Modifier.weight(1f))
        StepButton("+", stringResource(increase)) { onStep(1) }
    }
}

@Composable
private fun StepButton(symbol: String, label: String, click: () -> Unit) {
    IconButton(onClick = click, modifier = Modifier.size(48.dp).semantics { contentDescription = label }) {
        Text(symbol, style = MaterialTheme.typography.titleLarge)
    }
}
