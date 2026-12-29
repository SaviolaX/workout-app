package dev.saviola.personalworkout.updates

import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.saviola.personalworkout.BuildConfig
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.designsystem.WorkoutSpacing

@Composable
internal fun UpdateControls(state: CheckState, onCheck: () -> Unit, configure: (Boolean, Int) -> Unit, activeWorkout: Boolean = false) {
    Text(stringResource(R.string.updates), style = MaterialTheme.typography.titleMedium)
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(stringResource(R.string.installed_version, BuildConfig.VERSION_NAME),
            Modifier.padding(WorkoutSpacing.optionGap), style = MaterialTheme.typography.labelLarge)
    }
    Text(stringResource(R.string.update_confirmation_hint))
    TextButton(onClick = { configure(!state.automatic, state.days) }) {
        Text(stringResource(if (state.automatic) R.string.auto_enabled else R.string.auto_disabled))
    }
    if (state.automatic) {
        TextButton(onClick = { configure(true, if (state.days == 1) 7 else 1) }) {
            Text(stringResource(if (state.days == 1) R.string.check_daily else R.string.check_weekly))
        }
    }
    Button(onClick = onCheck, enabled = state.status != CheckStatus.Checking) {
        Text(stringResource(R.string.check_updates))
    }
    when (state.status) {
        CheckStatus.Idle -> Unit
        CheckStatus.Checking -> Text(stringResource(R.string.checking_updates))
        CheckStatus.Current -> {
            state.release?.let {
                Text(stringResource(R.string.latest_version, it.version))
                if (it.notes.isNotBlank()) Text(it.notes)
            }
            Text(stringResource(R.string.no_update))
        }
        CheckStatus.NetworkError -> Text(stringResource(R.string.update_network_error))
        CheckStatus.Invalid -> Text(stringResource(R.string.update_invalid))
        CheckStatus.Limited -> Text(stringResource(R.string.update_limited))
        CheckStatus.Available -> state.release?.let {
            Text(stringResource(R.string.update_available, it.version))
            Text(it.notes)
            InstallControls(it, activeWorkout)
        }
    }
}
