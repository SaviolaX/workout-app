package dev.saviola.personalworkout.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object WorkoutSpacing {
    val screen = 16.dp
    val optionGap = 8.dp
    val minimumTarget = 48.dp
}

private val lightPalette = lightColorScheme(primary = Color(0xFF006B61), onPrimary = Color.White)
private val darkPalette = darkColorScheme(primary = Color(0xFF7BD8C9), onPrimary = Color(0xFF003731))

@Composable
fun WorkoutTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) darkPalette else lightPalette, content = content)
}
