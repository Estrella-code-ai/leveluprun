package com.leveluprun.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Paleta inspirada en las ventanas del "Sistema" de Solo Leveling. */
object Sys {
    val Bg = Color(0xFF05080F)
    val Panel = Color(0xFF0B1424)
    val PanelAlt = Color(0xFF101C33)
    val Blue = Color(0xFF2EA8FF)
    val Glow = Color(0xFF7AD3FF)
    val Purple = Color(0xFF8B5CF6)
    val Shadow = Color(0xFF3B1E7A)
    val Gold = Color(0xFFFFC94D)
    val Red = Color(0xFFFF4D6D)
    val Green = Color(0xFF3DFFB0)
    val Text = Color(0xFFE6F3FF)
    val Muted = Color(0xFF8AA4C2)

    fun rankColor(letter: String): Color = when (letter) {
        "E" -> Color(0xFF9AA5B1)
        "D" -> Color(0xFF6BD66B)
        "C" -> Blue
        "B" -> Purple
        "A" -> Red
        else -> Gold
    }

    val zoneColors = listOf(
        Color(0xFF8AA4C2), Color(0xFF2EA8FF), Color(0xFF3DFFB0), Color(0xFFFFC94D), Color(0xFFFF4D6D),
    )
}

private val scheme = darkColorScheme(
    primary = Sys.Blue,
    onPrimary = Color.Black,
    secondary = Sys.Purple,
    onSecondary = Color.White,
    tertiary = Sys.Gold,
    background = Sys.Bg,
    onBackground = Sys.Text,
    surface = Sys.Panel,
    onSurface = Sys.Text,
    surfaceVariant = Sys.PanelAlt,
    onSurfaceVariant = Sys.Muted,
    surfaceContainer = Sys.Panel,
    surfaceContainerHigh = Sys.PanelAlt,
    surfaceContainerHighest = Sys.PanelAlt,
    surfaceContainerLow = Sys.Panel,
    error = Sys.Red,
    outline = Sys.Blue.copy(alpha = 0.5f),
)

private val base = Typography()
private val typography = Typography(
    displayLarge = base.displayLarge.copy(fontWeight = FontWeight.Black),
    displayMedium = base.displayMedium.copy(fontWeight = FontWeight.Black),
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Black, letterSpacing = 1.sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Bold),
)

val SysLabel = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, fontSize = 12.sp)

@Composable
fun LevelUpTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
