package dev.saviola.personalworkout.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import dev.saviola.personalworkout.designsystem.WorkoutFormCard
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.domain.SessionDetails
import dev.saviola.personalworkout.domain.WorkoutProgress
import dev.saviola.personalworkout.domain.activityWeek
import dev.saviola.personalworkout.exercises.catalog
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.TextStyle

@Composable
internal fun ProgressView(progress: WorkoutProgress, exercise: String?, select: (String?) -> Unit,
    sessions: List<SessionDetails>, close: () -> Unit, timestamp: (SessionDetails) -> String, openSession: (String) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.workout_progress), style = MaterialTheme.typography.titleLarge)
        OutlinedButton(onClick = { if (exercise == null) close() else select(null) }) {
            Text(stringResource(if (exercise == null) R.string.history else R.string.back_progress))
        }
    }
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) { NumberFormat.getNumberInstance(locale) }
    val history = progress.exercises[exercise]
    LazyColumn(verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
        if (history == null || exercise == null) {
            item {
                WorkoutFormCard {
                    Text(stringResource(R.string.progress_all_time), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.progress_workouts, progress.completedWorkouts),
                        style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.progress_work, number.format(progress.workMillis / 1000.0)))
                }
            }
            item { WeeklyActivity(sessions, progress) }
            if (progress.exercises.isEmpty()) item { Text(stringResource(R.string.no_exercise_progress)) }
            else item { Text(stringResource(R.string.exercises), style = MaterialTheme.typography.titleMedium) }
            items(progress.exercises.keys.toList(), key = { it }) { id ->
                OutlinedCard(onClick = { select(id) }, modifier = Modifier.fillMaxWidth()) {
                    Text(exerciseLabel(id, progress.exercises.getValue(id).first().exerciseName),
                        Modifier.padding(WorkoutSpacing.screen), style = MaterialTheme.typography.titleMedium)
                }
            }
        } else {
            val maxSets = history.maxOf { it.completedSets }.coerceAtLeast(1)
            item {
                WorkoutFormCard {
                    Text(exerciseLabel(exercise, history.first().exerciseName), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.progress_trend), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(history, key = { it.session.id }) { row ->
                WorkoutFormCard {
                    TextButton(onClick = { openSession(row.session.id) }) {
                        Text(stringResource(R.string.progress_session, timestamp(row.session), row.session.programName))
                    }
                    LinearProgressIndicator(progress = { row.completedSets.toFloat() / maxSets }, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.progress_sets, row.completedSets))
                    Text(stringResource(R.string.history_work, number.format(row.workMillis / 1000.0)))
                    row.confirmedReps?.let { Text(stringResource(R.string.history_reps, it)) }
                    row.heaviestRecordedKg?.let { Text(stringResource(R.string.progress_weight, number.format(it))) }
                }
            }
        }
    }
}

@Composable
internal fun WeeklyActivity(sessions: List<SessionDetails>, progress: WorkoutProgress, today: LocalDate = LocalDate.now(),
    calendarWeek: Boolean = false) {
    val locale = LocalConfiguration.current.locales[0]
    val week = remember(today, calendarWeek, sessions, progress) { activityWeek(today, calendarWeek, sessions, progress) }
    val peak = week.days.maxOf { it.full }.coerceAtLeast(1)
    WorkoutFormCard {
        Text(stringResource(if (calendarWeek) R.string.home_week else R.string.weekly_completed), style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            week.days.forEach { (date, count, partial) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(NumberFormat.getIntegerInstance(locale).format(count), style = MaterialTheme.typography.labelMedium)
                    if (calendarWeek) {
                        Text(stringResource(R.string.partial_count, partial), style = MaterialTheme.typography.labelSmall)
                    }
                    Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.BottomCenter) {
                        Spacer(Modifier.fillMaxWidth(0.65f).height((2 + 54f * count / peak).dp)
                            .background(if (count == 0) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.primary,
                                RoundedCornerShape(6.dp)))
                    }
                    Surface(shape = MaterialTheme.shapes.small, color = if (date == today)
                        MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface) {
                        Text(date.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, locale),
                            Modifier.padding(horizontal = 2.dp), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        if (calendarWeek) {
            Text(stringResource(R.string.progress_workouts, week.days.sumOf { it.full }))
            Text(stringResource(R.string.progress_work, NumberFormat.getNumberInstance(locale).format(week.workMillis / 1000.0)))
            Text(stringResource(R.string.progress_sets, week.performedSets))
        }
    }
}

@Composable
private fun exerciseLabel(id: String, snapshot: String): String {
    val builtin = catalog.find { it.id == id && it.key == snapshot }
    return builtin?.let { stringResource(it.name) } ?: snapshot
}
