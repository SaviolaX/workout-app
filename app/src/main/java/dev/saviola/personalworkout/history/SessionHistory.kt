package dev.saviola.personalworkout.history

import android.database.sqlite.SQLiteException
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.domain.*
import dev.saviola.personalworkout.exercises.catalog
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun SessionHistory(log: suspend () -> List<SessionDetails>, load: suspend (String) -> SessionRecord?,
    loadProgress: suspend () -> WorkoutProgress) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var date by rememberSaveable { mutableStateOf<String?>(null) }
    var program by rememberSaveable { mutableStateOf<String?>(null) }
    var status by rememberSaveable { mutableStateOf<SessionStatus?>(null) }
    val historyList = rememberLazyListState()
    var progress by rememberSaveable { mutableStateOf(true) }
    var exercise by rememberSaveable { mutableStateOf<String?>(null) }
    var day by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var retry by remember { mutableIntStateOf(0) }
    var rows by remember { mutableStateOf<List<SessionDetails>?>(null) }
    var totals by remember { mutableStateOf<WorkoutProgress?>(null) }
    var record by remember(selected) { mutableStateOf<SessionRecord?>(null) }
    var failed by remember(selected, retry) { mutableStateOf(false) }
    val id = selected
    BackHandler(id != null || !progress || exercise != null) {
        when {
            id != null -> selected = null
            progress && exercise != null -> exercise = null
            else -> progress = true
        }
    }
    LaunchedEffect(id, retry, progress) {
        try {
            if (id == null) {
                totals = loadProgress()
                rows = log()
            }
            else { record = load(id); failed = record == null }
        } catch (_: SQLiteException) { failed = true }
    }
    val locale = LocalConfiguration.current.locales[0]
    val dates = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val times = remember(locale) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale) }
    fun timestamp(row: SessionDetails): String {
        val time = Instant.ofEpochMilli(row.startedAtMillis).atZone(ZoneId.of(row.zoneId))
        return "${dates.format(LocalDate.parse(row.localDate))} · ${times.format(time)}"
    }
    val sessions = rows
    if (id != null) TextButton(onClick = { selected = null }) { Text(stringResource(R.string.back_history)) }
    when {
        failed -> {
            Text(stringResource(R.string.session_storage_error))
            Button(onClick = { retry++ }) { Text(stringResource(R.string.retry)) }
        }
        id != null -> record?.let { SessionView(it, timestamp(it.details)) } ?: CircularProgressIndicator()
        sessions == null || totals == null -> CircularProgressIndicator()
        progress -> ProgressView(requireNotNull(totals), exercise, { exercise = it }, sessions, { progress = false }, ::timestamp) { selected = it }
        else -> {
            val programs = remember(sessions) { sessions.distinctBy { it.programId }.associate { it.programId to it.programName } }
            val days = remember(sessions) { sessions.map { it.localDate }.distinct().sortedDescending() }
            val matches = remember(sessions, program, date, status) { sessions.filter {
                (program == null || program == it.programId) && (date == null || date == it.localDate) &&
                    (status == null || status == it.status)
            } }
            LazyColumn(state = historyList, verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                item {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        itemVerticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(stringResource(R.string.workout_calendar), style = MaterialTheme.typography.titleLarge)
                        OutlinedButton(onClick = { progress = true }) { Text(stringResource(R.string.workout_progress)) }
                    }
                }
                item {
                    SessionCalendar(sessions, LocalDate.parse(day), date?.let(LocalDate::parse)) {
                        day = it.toString()
                        date = day
                    }
                }
                item { Text(stringResource(R.string.recorded_sessions), style = MaterialTheme.typography.titleLarge) }
                if (sessions.isEmpty()) {
                    item { Text(stringResource(R.string.no_history)) }
                    return@LazyColumn
                }
                item {
                    HistoryFilter(R.string.history_dates, days, date, { dates.format(LocalDate.parse(it)) }) {
                        date = it
                        if (it != null) day = it
                    }
                    HistoryFilter(R.string.history_programs, programs.keys.toList(), program, { programs.getValue(it) }) { program = it }
                    HistoryFilter(R.string.history_statuses, SessionStatus.entries, status, { stringResource(it.label()) }) { status = it }
                }
                if (matches.isEmpty()) item {
                    Text(stringResource(if (date != null && date !in days) R.string.empty_day else R.string.no_filtered_history))
                }
                items(matches, key = { it.id }) { row ->
                    HistoryRow(row, timestamp(row), totals?.fulfillment?.get(row.id)) { selected = row.id }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(row: SessionDetails, timestamp: String, fulfillment: SetFulfillment?, open: () -> Unit) {
    OutlinedCard(onClick = open, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(WorkoutSpacing.screen), verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
            Text(row.programName, style = MaterialTheme.typography.titleMedium)
            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(stringResource(row.status.label(fulfillment)), Modifier.padding(horizontal = WorkoutSpacing.optionGap),
                    style = MaterialTheme.typography.labelLarge)
            }
            Text(timestamp, style = MaterialTheme.typography.bodySmall)
            fulfillment?.let { FulfillmentText(it) }
            Text(sessionDuration(row), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun sessionDuration(details: SessionDetails): String {
    val elapsed = (details.endedAtMillis - details.startedAtMillis).coerceAtLeast(0L)
    return stringResource(R.string.summary_duration, DateUtils.formatElapsedTime(elapsed / 1000))
}

private fun SessionStatus.label(result: SetFulfillment? = null) = when (this) {
    SessionStatus.Completed -> when {
        result?.full == true -> R.string.player_complete
        result != null && result.performed > 0 -> R.string.workout_partial
        else -> R.string.session_ended
    }
    SessionStatus.Cancelled -> R.string.player_cancelled
    SessionStatus.Interrupted -> R.string.player_interrupted
}

@Composable
private fun FulfillmentText(result: SetFulfillment) {
    val percent = result.percent
    if (percent == null) Text(stringResource(R.string.progress_sets, result.performed))
    else Text(stringResource(R.string.history_fulfillment, result.performed, requireNotNull(result.planned),
        NumberFormat.getPercentInstance(LocalConfiguration.current.locales[0]).format(percent / 100.0)))
}

@Composable
private fun <T : Any> HistoryFilter(all: Int, choices: List<T>, selected: T?,
    label: @Composable (T) -> String, select: (T?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text(selected?.let { label(it) } ?: stringResource(all)) }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(all)) }, onClick = { select(null); open = false })
            choices.forEach { value ->
                DropdownMenuItem(text = { Text(label(value)) }, onClick = { select(value); open = false })
            }
        }
    }
}

@Composable
private fun SessionView(session: SessionRecord, timestamp: String) {
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) { NumberFormat.getNumberInstance(locale) }
    val result = remember(session) { session.fulfillment() }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
        item {
            Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(WorkoutSpacing.screen)) {
                    Text(session.details.programName, style = MaterialTheme.typography.titleLarge)
                    Text(timestamp, style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(session.details.status.label(result)), style = MaterialTheme.typography.titleMedium)
                    Text(sessionDuration(session.details))
                    FulfillmentText(result)
                    Text(stringResource(R.string.history_counts, result.performed, session.steps.count { it.status == StepStatus.Skipped }))
                }
            }
        }
        items(session.steps) { step ->
            val builtin = catalog.find { it.id == step.exerciseId && it.key == step.exerciseName }
            dev.saviola.personalworkout.designsystem.WorkoutFormCard {
                Text(builtin?.let { stringResource(it.name) } ?: step.exerciseName, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.history_position, step.round, step.setNumber))
                Text(stringResource(when {
                    step.countsAsPerformed -> R.string.set_completed
                    step.status == StepStatus.Skipped -> R.string.set_skipped
                    else -> R.string.set_without_result
                }),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                HorizontalDivider()
                Text(stringResource(if (step.mode == WorkMode.Timed) R.string.history_target_seconds else R.string.history_target_reps, step.target))
                Text(stringResource(R.string.history_work, number.format(step.elapsedMillis / 1000.0)))
                Text(step.restElapsedMillis?.let { stringResource(R.string.history_rest, number.format(it / 1000.0)) }
                    ?: stringResource(R.string.rest_not_recorded))
                step.actualReps?.let { Text(stringResource(R.string.history_reps, it)) }
                step.actualWeightKg?.let { Text(stringResource(R.string.history_weight, number.format(it))) }
            }
        }
    }
}
