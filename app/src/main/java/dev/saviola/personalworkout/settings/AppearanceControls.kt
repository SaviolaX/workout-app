package dev.saviola.personalworkout.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.designsystem.WorkoutFormCard
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.domain.Language
import dev.saviola.personalworkout.domain.ThemeMode

@Composable
internal fun AppearanceControls(
    theme: ThemeMode, language: Language, onTheme: (ThemeMode) -> Unit, onLanguage: (Language) -> Unit,
    cueControls: @Composable () -> Unit, backupControls: @Composable () -> Unit, updateControls: @Composable () -> Unit,
) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
        WorkoutFormCard {
            Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleMedium)
            Column(Modifier.selectableGroup()) {
                Choice(R.string.system_theme, theme == ThemeMode.System) { onTheme(ThemeMode.System) }
                Choice(R.string.light, theme == ThemeMode.Light) { onTheme(ThemeMode.Light) }
                Choice(R.string.dark, theme == ThemeMode.Dark) { onTheme(ThemeMode.Dark) }
            }
            HorizontalDivider()
            Text(stringResource(R.string.language), style = MaterialTheme.typography.titleMedium)
            Column(Modifier.selectableGroup()) {
                Choice(R.string.system_language, language == Language.System) { onLanguage(Language.System) }
                Choice(R.string.english, language == Language.English) { onLanguage(Language.English) }
                Choice(R.string.ukrainian, language == Language.Ukrainian) { onLanguage(Language.Ukrainian) }
            }
        }
        WorkoutFormCard {
            Text(stringResource(R.string.workout_signals), style = MaterialTheme.typography.titleMedium)
            cueControls()
        }
        WorkoutFormCard { backupControls() }
        WorkoutFormCard { updateControls() }
    }
}

@Composable
private fun Choice(label: Int, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = WorkoutSpacing.minimumTarget),
        horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick = null)
        Text(stringResource(label))
    }
}

@Composable
internal fun CueOption(label: Int, selected: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(selected, role = Role.Switch, onValueChange = change)
        .heightIn(min = WorkoutSpacing.minimumTarget), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(selected, null)
    }
}
