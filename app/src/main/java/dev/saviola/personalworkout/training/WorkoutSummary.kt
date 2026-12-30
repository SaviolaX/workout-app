package dev.saviola.personalworkout.training

import android.text.format.DateUtils
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.designsystem.*
import dev.saviola.personalworkout.domain.*
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

@Composable
internal fun WorkoutSummary(plan: ExecutionPlan, training: TrainingState, phase: Phase,
    onHome: () -> Unit, onStatistics: () -> Unit) {
    val steps = training.finalSteps
    val total = plan.sets.size
    val completed = steps.count { it.countsAsPerformed }
    val fulfillment = SetFulfillment(completed, total)
    val fraction = completed.toDouble() / total
    val locale = LocalConfiguration.current.locales[0]
    val duration = (training.finishedAtMillis - training.startedAtMillis).coerceAtLeast(0)
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(WorkoutSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
            item {
                WorkoutFormCard {
                    Text(stringResource(when (phase) {
                        Phase.Cancelled -> R.string.player_cancelled
                        Phase.Interrupted -> R.string.player_interrupted
                        else -> if (fulfillment.full) R.string.player_complete else if (completed > 0)
                            R.string.workout_partial else R.string.session_ended
                    }), style = MaterialTheme.typography.headlineMedium)
                    Text(plan.program.name, style = MaterialTheme.typography.titleMedium)
                    Text(DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(training.finishedAtMillis)))
                    Text(stringResource(R.string.summary_duration, DateUtils.formatElapsedTime(duration / 1000)))
                    HorizontalDivider()
                    Text(stringResource(R.string.summary_sets, completed, total), style = MaterialTheme.typography.titleMedium)
                    Text(NumberFormat.getPercentInstance(locale).format(requireNotNull(fulfillment.percent) / 100.0))
                    LinearProgressIndicator(progress = { fraction.toFloat() }, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.summary_skipped, steps.count { it.status == StepStatus.Skipped }))
                    Text(stringResource(R.string.summary_unrecorded, total - steps.size))
                    if (completed == 0) Text(stringResource(R.string.session_not_recorded))
                }
            }
            // Finalized steps are the ordered prefix of the expanded workout, including explicit skips.
            itemsIndexed(plan.sets) { index, set ->
                WorkoutFormCard {
                    Text(name(set.entry.exerciseId, training), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.history_position, set.round, set.number))
                    val step = steps.getOrNull(index)
                    Text(stringResource(when {
                        step?.countsAsPerformed == true -> R.string.set_completed
                        step?.status == StepStatus.Skipped -> R.string.set_skipped
                        else -> R.string.set_without_result
                    }), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(WorkoutSpacing.screen),
            horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
            WorkoutSaveButton(stringResource(R.string.player_done), onHome, Modifier.weight(1f))
            if (completed > 0) OutlinedButton(onClick = onStatistics, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.statistics))
            }
        }
    }
}
