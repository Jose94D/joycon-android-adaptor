package cl.jose94d.joyconlateral

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val NeonBlue = Color(0xFF0AB9E6)
val NeonRed = Color(0xFFFF4B3A)
val ButtonBlack = Color(0xFF20242A)
/** Texto sobre [NeonBlue] o [NeonRed]. */
val OnNeon = Color(0xFF15181C)

private val Light = lightColorScheme(
    primary = Color(0xFF20242A),
    onPrimary = Color.White,
    secondaryContainer = Color(0xFF20242A),
    onSecondaryContainer = Color.White,
    background = Color(0xFFF1F2F4),
    onBackground = Color(0xFF20242A),
    surface = Color(0xFFF1F2F4),
    onSurface = Color(0xFF20242A),
    surfaceContainer = Color.White,
    onSurfaceVariant = Color(0xFF565D66),
    outline = Color(0xFF8A919A),
    outlineVariant = Color(0xFFDFE2E6),
    error = Color(0xFFB3261E),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFF1F2F4),
    onPrimary = Color(0xFF191C20),
    secondaryContainer = Color(0xFFF1F2F4),
    onSecondaryContainer = Color(0xFF191C20),
    background = Color(0xFF191C20),
    onBackground = Color(0xFFF1F2F4),
    surface = Color(0xFF191C20),
    onSurface = Color(0xFFF1F2F4),
    surfaceContainer = Color(0xFF262A30),
    onSurfaceVariant = Color(0xFFB4BAC2),
    outline = Color(0xFF757C86),
    outlineVariant = Color(0xFF3A4048),
    error = Color(0xFFFFB4AB),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
