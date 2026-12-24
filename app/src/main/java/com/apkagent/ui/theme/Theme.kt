package com.apkagent.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.apkagent.data.AgentRole
import com.apkagent.data.AppSettings

val Paper = Color(0xFFF7F6EE)
val Ink = Color(0xFF141414)
val Muted = Color(0xFF7B7B73)
val Green = Color(0xFF0E9F6E)
val GreenSoft = Color(0xFFE3F5EE)
val Line = Color(0xFFE6E5DA)
val CardWhite = Color(0xFFFFFFFF)

val LocalAgentColors = staticCompositionLocalOf {
    AgentRole.entries.associateWith { Color(it.defaultColor) }
}

@Composable
fun agentColor(role: AgentRole): Color = LocalAgentColors.current[role] ?: Color(role.defaultColor)

private val AppTypography = Typography(
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Ink),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Ink),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 21.sp, color = Ink),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Ink),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, color = Ink),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, color = Muted),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Ink),
)

@Composable
fun ApkAgentTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val colors = settings.agentColors.mapValues { (_, long) -> Color(long) }
    androidx.compose.runtime.CompositionLocalProvider(LocalAgentColors provides colors) {
        MaterialTheme(
            colorScheme = androidx.compose.material3.lightColorScheme(
                primary = Green,
                onPrimary = Color.White,
                background = Paper,
                surface = CardWhite,
                onSurface = Ink,
                surfaceVariant = Paper,
                outline = Line,
            ),
            typography = AppTypography,
            content = content,
        )
    }
}
