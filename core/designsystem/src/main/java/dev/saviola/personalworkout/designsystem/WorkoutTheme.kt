package dev.saviola.personalworkout.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object WorkoutSpacing {
    val screen = 16.dp
    val optionGap = 8.dp
    val minimumTarget = 48.dp
}

private val lightPalette = lightColorScheme(
    primary = Color(0xFF486800), onPrimary = Color.White,
    primaryContainer = Color(0xFFB8E42F), onPrimaryContainer = Color(0xFF111609),
    background = Color(0xFFF1F4EE), onBackground = Color(0xFF141A10),
    surface = Color.White, onSurface = Color(0xFF141A10),
    surfaceContainer = Color(0xFFEEF2EA), onSurfaceVariant = Color(0xFF4D5747),
    secondaryContainer = Color(0xFFE1EBCF), onSecondaryContainer = Color(0xFF486800),
    outlineVariant = Color(0xFFD3DCCA),
    errorContainer = Color(0xFFF9EAE8), onErrorContainer = Color(0xFFA22C26),
)
private val amberAccent = Color(0xFFEAB76D)
private val darkPalette = darkColorScheme(
    primary = amberAccent, onPrimary = Color(0xFF123458),
    primaryContainer = amberAccent, onPrimaryContainer = Color(0xFF123458),
    background = Color(0xFF123458), onBackground = Color(0xFFF1F5F6),
    surface = Color(0xFF193C5F), onSurface = Color(0xFFF1F5F6),
    surfaceContainer = Color(0xFF204568), onSurfaceVariant = Color(0xFFC1D1D9),
    surfaceContainerLow = Color(0xFF183B5D), surfaceContainerLowest = Color(0xFF102F50),
    surfaceContainerHigh = Color(0xFF264D6D), surfaceContainerHighest = Color(0xFF2C5474),
    secondaryContainer = amberAccent, onSecondaryContainer = Color(0xFF123458),
    secondary = Color(0xFF9CCAD3), onSecondary = Color(0xFF123458),
    tertiary = Color(0xFFEDF7BD), onTertiary = Color(0xFF123458),
    outline = Color(0xFF72A6B2), outlineVariant = Color(0xFF4E8D9C),
    inverseSurface = Color(0xFFDCE8E9), inverseOnSurface = Color(0xFF123458),
    errorContainer = Color(0xFF322521), onErrorContainer = Color(0xFFFF8179),
)

data class WorkoutAccents(val countdownTrack: Color, val inactiveIcon: Color)

private val lightAccents = WorkoutAccents(lightPalette.surfaceContainer, lightPalette.onSurfaceVariant)
private val darkAccents = WorkoutAccents(darkPalette.outlineVariant, darkPalette.outlineVariant)
val LocalWorkoutAccents = staticCompositionLocalOf { lightAccents }

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun pulseFont(resource: Int, weight: FontWeight) = Font(resource, weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

private val body = FontFamily(pulseFont(R.font.manrope, FontWeight.Normal),
    pulseFont(R.font.manrope, FontWeight.Medium), pulseFont(R.font.manrope, FontWeight.Bold))
private val latinDisplay = FontFamily(pulseFont(R.font.spacegrotesk, FontWeight.Bold))

@Composable
fun WorkoutTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val display = if (LocalConfiguration.current.locales[0].language == "uk") body else latinDisplay
    val base = Typography()
    val typography = base.copy(
        headlineMedium = base.headlineMedium.copy(fontFamily = display, fontWeight = FontWeight.Bold,
            color = if (dark) darkPalette.tertiary else Color.Unspecified,
            fontSize = 29.sp, letterSpacing = (-0.8).sp),
        titleMedium = base.titleMedium.copy(fontFamily = body, fontWeight = FontWeight.Bold, fontSize = 18.sp),
        bodyMedium = base.bodyMedium.copy(fontFamily = body),
        labelMedium = base.labelMedium.copy(fontFamily = body),
        labelLarge = base.labelLarge.copy(fontFamily = body),
    )
    MaterialTheme(colorScheme = if (dark) darkPalette else lightPalette, typography = typography) {
        CompositionLocalProvider(LocalWorkoutAccents provides if (dark) darkAccents else lightAccents) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
        }
    }
}
