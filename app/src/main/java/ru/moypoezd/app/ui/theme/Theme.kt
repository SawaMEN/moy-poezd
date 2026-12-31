package ru.moypoezd.app.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object C {
    val Bg1 = Color(0xFF070B1A)
    val Bg2 = Color(0xFF111B3D)
    val Card = Color(0xFF151E3C)
    val Card2 = Color(0xFF1D2850)
    val Line = Color(0xFF2C3A6B)
    val Yellow = Color(0xFFFFD23F)
    val Orange = Color(0xFFFF8A3D)
    val Teal = Color(0xFF3DDCB4)
    val Red = Color(0xFFFF6B6B)
    val Text = Color(0xFFF2F4FF)
    val Sub = Color(0xFF98A2C8)
    val OnAccent = Color(0xFF1A1400)
}

val BgBrush = Brush.verticalGradient(listOf(C.Bg1, C.Bg2))
val AccentBrush = Brush.linearGradient(listOf(C.Yellow, C.Orange))
val HeroBrush = Brush.linearGradient(listOf(Color(0xFF26346A), Color(0xFF162047), Color(0xFF0F1735)))

private val scheme = darkColorScheme(
    primary = C.Yellow,
    onPrimary = C.OnAccent,
    secondary = C.Teal,
    onSecondary = C.OnAccent,
    background = C.Bg1,
    onBackground = C.Text,
    surface = C.Card,
    onSurface = C.Text,
    surfaceVariant = C.Card2,
    onSurfaceVariant = C.Sub,
    surfaceContainerHigh = C.Card,
    surfaceContainerHighest = C.Card2,
    outline = C.Line,
    error = C.Red,
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = Typography()) {
        CompositionLocalProvider(LocalContentColor provides C.Text, content = content)
    }
}
