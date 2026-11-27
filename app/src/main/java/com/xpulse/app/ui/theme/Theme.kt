package com.xpulse.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object XP {
    val Bg = Color(0xFF0B0B0D)
    val Surface = Color(0xFF151518)
    val SurfaceHi = Color(0xFF1E1E23)
    val Line = Color(0xFF2A2A30)
    val Red = Color(0xFFE5303A)
    val RedDim = Color(0xFF7A1A20)
    val Text = Color(0xFFEDEDF0)
    val TextDim = Color(0xFF9A9AA3)
    val Ok = Color(0xFF3DDC84)
    val Warn = Color(0xFFFFB020)
    val Crit = Color(0xFFFF4D4D)
}

private val scheme = darkColorScheme(
    primary = XP.Red,
    onPrimary = Color.White,
    secondary = XP.RedDim,
    background = XP.Bg,
    onBackground = XP.Text,
    surface = XP.Surface,
    onSurface = XP.Text,
    surfaceVariant = XP.SurfaceHi,
    onSurfaceVariant = XP.TextDim,
    outline = XP.Line,
    error = XP.Crit
)

private val type = Typography(
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = 0.4.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 13.sp, lineHeight = 18.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 11.sp, lineHeight = 15.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 13.sp)
)

@Composable
fun XPulseTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}
