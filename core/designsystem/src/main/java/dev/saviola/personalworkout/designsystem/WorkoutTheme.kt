package dev.saviola.personalworkout.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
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
private val darkShell = Color(0xFF151A15)
private val darkPalette = darkColorScheme(
    primary = Color(0xFFC8F235), onPrimary = Color(0xFF10140A),
    primaryContainer = Color(0xFFC8F235), onPrimaryContainer = Color(0xFF10140A),
    background = darkShell, onBackground = Color(0xFFF3F5EF),
    surface = darkShell, onSurface = Color(0xFFF3F5EF),
    surfaceContainer = Color(0xFF1C221B), onSurfaceVariant = Color(0xFFB7BEB2),
    secondaryContainer = Color(0xFF303B20), onSecondaryContainer = Color(0xFFC8F235),
    outlineVariant = Color(0xFF30382D),
    errorContainer = Color(0xFF322521), onErrorContainer = Color(0xFFFF8179),
)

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
            fontSize = 29.sp, letterSpacing = (-0.8).sp),
        titleMedium = base.titleMedium.copy(fontFamily = body, fontWeight = FontWeight.Bold, fontSize = 18.sp),
        bodyMedium = base.bodyMedium.copy(fontFamily = body),
        labelMedium = base.labelMedium.copy(fontFamily = body),
        labelLarge = base.labelLarge.copy(fontFamily = body),
    )
    MaterialTheme(colorScheme = if (dark) darkPalette else lightPalette, typography = typography) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
    }
}
