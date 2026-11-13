package com.finora.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Finora {
    val Background = Color(0xFF050F0C)
    val BackgroundTop = Color(0xFF0B2019)
    val Surface = Color(0xFF0F241D)
    val SurfaceRaised = Color(0xFF14302A)
    val Border = Color(0xFF1E3A31)
    val Mint = Color(0xFF3DE0B5)
    val MintSoft = Color(0xFFA6F5DE)
    val Deep = Color(0xFF12876A)
    val Text = Color(0xFFF2F7F5)
    val Muted = Color(0xFF8AA39A)
    val Negative = Color(0xFFFF7A7A)
    val Warning = Color(0xFFFFC870)

    val screenBrush = Brush.verticalGradient(listOf(BackgroundTop, Background, Background))
    val heroBrush = Brush.linearGradient(listOf(Color(0xFF1B6B55), Color(0xFF0F3A2E), Color(0xFF0B271F)))
    val barBrush = Brush.verticalGradient(listOf(Color(0xFF2FB38F), Color(0xFF0F4A3B)))
    val barSelectedBrush = Brush.verticalGradient(listOf(MintSoft, Mint, Deep))

    val CardShape = RoundedCornerShape(28.dp)
    val RowShape = RoundedCornerShape(20.dp)
    val PillShape = RoundedCornerShape(50)
}

private val colors = darkColorScheme(
    primary = Finora.Mint,
    onPrimary = Finora.Background,
    primaryContainer = Finora.Deep,
    onPrimaryContainer = Finora.Text,
    secondary = Finora.MintSoft,
    background = Finora.Background,
    onBackground = Finora.Text,
    surface = Finora.Surface,
    onSurface = Finora.Text,
    surfaceVariant = Finora.SurfaceRaised,
    onSurfaceVariant = Finora.Muted,
    surfaceContainer = Finora.Surface,
    surfaceContainerHigh = Finora.SurfaceRaised,
    surfaceContainerHighest = Finora.SurfaceRaised,
    outline = Finora.Border,
    outlineVariant = Finora.Border,
    error = Finora.Negative,
    onError = Finora.Background,
)

private val sans = FontFamily.SansSerif

private val typography = Typography(
    displaySmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 36.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 24.sp),
    titleLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    titleSmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.Medium, fontSize = 14.sp),
    bodyLarge = TextStyle(fontFamily = sans, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = sans, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = sans, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    labelMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.Medium, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.Medium, fontSize = 11.sp),
)

private val shapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
)

@Composable
fun FinoraTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, shapes = shapes, content = content)
}
