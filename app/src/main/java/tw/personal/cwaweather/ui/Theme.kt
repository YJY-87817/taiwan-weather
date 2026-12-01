package tw.personal.cwaweather.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF33618D),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD0E4FF),
    onPrimaryContainer = Color(0xFF001D35),
    secondaryContainer = Color(0xFFD6E3F7),
    onSecondaryContainer = Color(0xFF0F1D2A),
    background = Color(0xFFF8F9FF),
    onBackground = Color(0xFF191C20),
    surface = Color(0xFFF8F9FF),
    onSurface = Color(0xFF191C20),
    onSurfaceVariant = Color(0xFF43474E),
    surfaceContainerLow = Color(0xFFF2F3FA),
    surfaceContainer = Color(0xFFECEEF4),
    surfaceContainerHigh = Color(0xFFE6E8EE),
    surfaceContainerHighest = Color(0xFFE1E2E8),
    outline = Color(0xFF73777F),
    outlineVariant = Color(0xFFC3C6CF),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9FCAFF),
    onPrimary = Color(0xFF003258),
    primaryContainer = Color(0xFF1A4975),
    onPrimaryContainer = Color(0xFFD0E4FF),
    secondaryContainer = Color(0xFF3B4858),
    onSecondaryContainer = Color(0xFFD6E3F7),
    background = Color(0xFF111418),
    onBackground = Color(0xFFE1E2E8),
    surface = Color(0xFF111418),
    onSurface = Color(0xFFE1E2E8),
    onSurfaceVariant = Color(0xFFC3C6CF),
    surfaceContainerLow = Color(0xFF191C20),
    surfaceContainer = Color(0xFF1D2024),
    surfaceContainerHigh = Color(0xFF272A2F),
    surfaceContainerHighest = Color(0xFF32353A),
    outline = Color(0xFF8D9199),
    outlineVariant = Color(0xFF43474E),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

/** Colors the Material scheme has no role for. */
@Immutable
data class WeatherColors(
    /** Highs and sunshine. */
    val warm: Color,
    /** Rain chances, a stronger blue than primary for small text. */
    val rain: Color,
    /** The empty part of a temperature range bar and the rules between days. */
    val track: Color,
    /** The status chip on an alert card. */
    val alertChip: Color,
)

private val LightWeatherColors = WeatherColors(
    warm = Color(0xFF9A4600),
    rain = Color(0xFF1A4975),
    track = Color(0xFFDDE3EA),
    alertChip = Color(0xFFFFB4AB),
)

private val DarkWeatherColors = WeatherColors(
    warm = Color(0xFFFFB689),
    rain = Color(0xFFB6D4FF),
    track = Color(0xFF32353A),
    alertChip = Color(0xFF690005),
)

val LocalWeatherColors = staticCompositionLocalOf { LightWeatherColors }

/** Window background before Compose draws, so switching theme does not flash the other one. */
fun windowBackground(dark: Boolean): Int = (if (dark) 0xFF111418 else 0xFFF8F9FF).toInt()

@Composable
fun TaiwanWeatherTheme(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalWeatherColors provides if (dark) DarkWeatherColors else LightWeatherColors) {
        MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
    }
}
