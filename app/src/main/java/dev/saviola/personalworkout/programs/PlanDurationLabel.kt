package dev.saviola.personalworkout.programs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.domain.PlannedDuration
import dev.saviola.personalworkout.domain.WorkoutProgram
import dev.saviola.personalworkout.domain.plannedDuration

@Composable
internal fun planDurationLabel(program: WorkoutProgram) = planDurationLabel(remember(program) { program.plannedDuration() })

@Composable
internal fun planDurationLabel(plan: PlannedDuration): String {
    val minutes = plan.seconds / 60
    val seconds = plan.seconds % 60
    val time = when {
        minutes == 0L -> stringResource(R.string.player_seconds, seconds)
        seconds == 0L -> stringResource(R.string.plan_minutes, minutes)
        else -> stringResource(R.string.plan_minutes_seconds, minutes, seconds)
    }
    if (plan.repetitionSets == 0) return time
    val sets = pluralStringResource(R.plurals.plan_rep_sets, plan.repetitionSets, plan.repetitionSets)
    return if (plan.seconds == 0L) sets else stringResource(R.string.plan_time_and_sets, time, sets)
}
