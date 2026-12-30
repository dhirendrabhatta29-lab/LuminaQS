package dev.colorcc.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Positive = Color(0xFF34D399)
val Warning = Color(0xFFFFC145)
val AccentCyan = Color(0xFF7DD3FC)
val AccentViolet = Color(0xFFA78BFA)

@Immutable
data class QsPalette(
    val isDark: Boolean, val bg: Color, val text: Color, val textMuted: Color,
    val cardFill: Color, val divider: Color, val accent: Color, val trackOff: Color, val toggleOn: Color
)

private fun makePalette(dark: Boolean, accent: Color) = if (dark) {
    QsPalette(
        isDark = true, bg = Color(0xFF0C0F14), text = Color(0xFFF8FAFC), textMuted = Color(0xB8E2E8F0),
        cardFill = Color.White.copy(alpha = 0.11f), divider = Color.White.copy(alpha = 0.14f),
        accent = accent, trackOff = Color.White.copy(alpha = 0.22f), toggleOn = Color(0xFF34D399)
    )
} else {
    QsPalette(
        isDark = false, bg = Color(0xFFF3F6FB), text = Color(0xFF0B0F17), textMuted = Color(0xA6334155),
        cardFill = Color.White.copy(alpha = 0.56f), divider = Color.Black.copy(alpha = 0.09f),
        accent = accent, trackOff = Color.Black.copy(alpha = 0.14f), toggleOn = Color(0xFF10B981)
    )
}

val LocalQsPalette = staticCompositionLocalOf { makePalette(true, Color(0xFF0A84FF)) }
val BgColor: Color @Composable @ReadOnlyComposable get() = LocalQsPalette.current.bg
val OnInk: Color @Composable @ReadOnlyComposable get() = LocalQsPalette.current.text
val OnInkMuted: Color @Composable @ReadOnlyComposable get() = LocalQsPalette.current.textMuted
val CardFill: Color @Composable @ReadOnlyComposable get() = LocalQsPalette.current.cardFill
val Hairline: Color @Composable @ReadOnlyComposable get() = LocalQsPalette.current.divider
val Accent: Color @Composable @ReadOnlyComposable get() = LocalQsPalette.current.accent

@Composable
@ReadOnlyComposable
fun onTint(tint: Color): Color =
    if (LocalQsPalette.current.isDark) Color.White else lerp(tint, Color.Black, 0.25f)

private val QsTypography = Typography(
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 25.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp)
)

@Composable
fun QsGlassTheme(accentColor: Color = Color(0xFF0A84FF), dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val target = makePalette(dark, accentColor)
    val animatedAccent = animateColorAsState(target.accent, tween(280), label = "accent").value
    val context = LocalContext.current
    val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    CompositionLocalProvider(LocalQsPalette provides target.copy(accent = animatedAccent)) {
        MaterialTheme(colorScheme = scheme, typography = QsTypography, content = content)
    }
}
