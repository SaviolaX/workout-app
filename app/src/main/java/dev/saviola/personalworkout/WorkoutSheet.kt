package dev.saviola.personalworkout

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import dev.saviola.personalworkout.designsystem.WorkoutSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkoutSheet(title: Int, closeLabel: Int, dismiss: () -> Unit, height: Float = .9f,
    content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = dismiss, dragHandle = null,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxHeight(height).padding(horizontal = WorkoutSpacing.screen)) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { BottomSheetDefaults.DragHandle() }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = dismiss) {
                    Icon(painterResource(R.drawable.clear_query), stringResource(closeLabel))
                }
            }
            content()
        }
    }
}
