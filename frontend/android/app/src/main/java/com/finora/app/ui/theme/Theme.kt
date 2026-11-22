package com.finora.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One set of colours per system theme. Green is the only accent; surfaces stay neutral. */
data class FinoraPalette(
    val dark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val input: Color,
    val border: Color,
    val accent: Color,
    val accentSoft: Color,
    val mint: Color,
    val text: Color,
    val muted: Color,
    val negative: Color,
    val warning: Color,
    /** Raised surfaces cast [shadowDark] down-right and [shadowLight] up-left. */
    val shadowDark: Color,
    val shadowLight: Color,
)

val LightPalette = FinoraPalette(
    dark = false,
    background = Color(0xFFE8EBE9),
    surface = Color(0xFFF1F3F2),
    surfaceRaised = Color(0xFFF8F9F8),
    input = Color(0xFFE1E5E2),
    border = Color(0x1714281E),
    accent = Color(0xFF3DB52F),
    accentSoft = Color(0xFF2F9A24),
    mint = Color(0xFF2E9E22),
    text = Color(0xFF1C201E),
    muted = Color(0xFF6C7570),
    negative = Color(0xFFD2463A),
    warning = Color(0xFFB7791F),
    shadowDark = Color(0x2E1E2D23),
    shadowLight = Color(0xF2FFFFFF),
)

val DarkPalette = FinoraPalette(
    dark = true,
    background = Color(0xFF141615),
    surface = Color(0xFF1C1F1D),
    surfaceRaised = Color(0xFF252927),
    input = Color(0xFF171918),
    border = Color(0x14FFFFFF),
    accent = Color(0xFF45C236),
    accentSoft = Color(0xFF7BE06D),
    mint = Color(0xFF5AD84A),
    text = Color(0xFFEDF1EE),
    muted = Color(0xFF8E9791),
    negative = Color(0xFFFF7A6E),
    warning = Color(0xFFFFC870),
    shadowDark = Color(0x99000000),
    shadowLight = Color(0x08FFFFFF),
)

/** Light or dark surfaces; SYSTEM follows the phone's setting. */
enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/** Accent colours the user can pick, each tuned for light and dark surfaces. Good news stays green whatever the accent. */
enum class AccentChoice(
    val label: String,
    val light: Color,
    val lightSoft: Color,
    val dark: Color,
    val darkSoft: Color,
) {
    GREEN("Green", Color(0xFF3DB52F), Color(0xFF2F9A24), Color(0xFF45C236), Color(0xFF7BE06D)),
    BLUE("Blue", Color(0xFF2F6BFF), Color(0xFF2456D6), Color(0xFF4C82FF), Color(0xFF8FB0FF)),
    PINK("Pink", Color(0xFFE8479A), Color(0xFFC42F7D), Color(0xFFFF5FAE), Color(0xFFFF9FCF)),
    VIOLET("Violet", Color(0xFF7B5CFF), Color(0xFF5E3FE0), Color(0xFF9B82FF), Color(0xFFC3B4FF)),
    ORANGE("Orange", Color(0xFFF07A1A), Color(0xFFC25E0B), Color(0xFFFF8A33), Color(0xFFFFB57A)),
    TEAL("Teal", Color(0xFF12A59A), Color(0xFF0B8077), Color(0xFF2CC7B9), Color(0xFF7EE3D9));

    fun accent(dark: Boolean) = if (dark) this.dark else light

    companion object {
        fun from(name: String?) = entries.firstOrNull { it.name == name } ?: GREEN
    }
}

object Finora {
    /** Set by [FinoraTheme]. Observable, so a theme or accent change redraws every screen in place. */
    var palette: FinoraPalette by mutableStateOf(DarkPalette)
        internal set

    val Background get() = palette.background
    val Surface get() = palette.surface
    val SurfaceRaised get() = palette.surfaceRaised
    val Input get() = palette.input
    val Border get() = palette.border
    /** Green: buttons, highlights and active states; pair fills with white text. */
    val Accent get() = palette.accent
    /** Green that reads as text on the background. */
    val AccentSoft get() = palette.accentSoft
    val OnAccent = Color.White
    /** Tax saved, successful filing and other good news only. */
    val Mint get() = palette.mint
    val Text get() = palette.text
    val Muted get() = palette.muted
    val Negative get() = palette.negative
    val Warning get() = palette.warning

    val barBrush: Brush get() = SolidColor(palette.input)
    val barSelectedBrush: Brush get() = SolidColor(palette.accent)

    val CardShape = RoundedCornerShape(24.dp)
    val RowShape = RoundedCornerShape(18.dp)
    val PillShape = RoundedCornerShape(50)
}

/**
 * Soft shadow under a raised surface: dark down-right and light up-left, or an even green halo when [glow] is set.
 * Put it before `clip` so the shadow is not cut off; [corner] is clamped to a circle for round shapes.
 */
fun Modifier.softShadow(corner: Dp, elevation: Dp = 6.dp, glow: Boolean = false): Modifier = drawBehind {
    val p = Finora.palette
    val r = corner.toPx().coerceAtMost(size.minDimension / 2)
    val e = elevation.toPx()
    drawIntoCanvas { canvas ->
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = p.surface.toArgb() }
        fun layer(dx: Float, dy: Float, color: Color, blur: Float) {
            paint.setShadowLayer(blur, dx, dy, color.toArgb())
            canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, r, r, paint)
        }
        if (glow) {
            layer(0f, 0f, p.accent.copy(alpha = if (p.dark) 0.55f else 0.45f), e * 2.6f)
        } else {
            layer(e * 0.6f, e * 0.6f, p.shadowDark, e * 1.6f)
            layer(-e * 0.5f, -e * 0.5f, p.shadowLight, e * 1.4f)
        }
    }
}

private val sans = FontFamily.SansSerif

private val typography = Typography(
    displaySmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 23.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    titleSmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.Medium, fontSize = 14.sp),
    bodyLarge = TextStyle(fontFamily = sans, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = sans, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = sans, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    labelMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.Medium, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 0.6.sp),
)

private val shapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
)

private fun colorsFor(p: FinoraPalette) = if (p.dark) {
    darkColorScheme(
        primary = p.accent, onPrimary = Finora.OnAccent, primaryContainer = p.accent, onPrimaryContainer = Finora.OnAccent,
        secondary = p.mint, background = p.background, onBackground = p.text, surface = p.surface, onSurface = p.text,
        surfaceVariant = p.surfaceRaised, onSurfaceVariant = p.muted, surfaceContainer = p.surface,
        surfaceContainerHigh = p.surfaceRaised, surfaceContainerHighest = p.surfaceRaised,
        outline = p.border, outlineVariant = p.border, error = p.negative, onError = p.background,
    )
} else {
    lightColorScheme(
        primary = p.accent, onPrimary = Finora.OnAccent, primaryContainer = p.accent, onPrimaryContainer = Finora.OnAccent,
        secondary = p.mint, background = p.background, onBackground = p.text, surface = p.surface, onSurface = p.text,
        surfaceVariant = p.surfaceRaised, onSurfaceVariant = p.muted, surfaceContainer = p.surface,
        surfaceContainerHigh = p.surfaceRaised, surfaceContainerHighest = p.surfaceRaised,
        outline = p.border, outlineVariant = p.border, error = p.negative, onError = Color.White,
    )
}

fun ThemeMode.isDark(systemDark: Boolean) = when (this) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

private val fade = tween<Color>(durationMillis = 450)

@Composable
private fun animated(target: Color, label: String) = animateColorAsState(target, fade, label = label).value

/** Every colour cross-fades when the mode or accent changes, so switching never flashes. */
@Composable
fun FinoraTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    accent: AccentChoice = AccentChoice.GREEN,
    content: @Composable () -> Unit,
) {
    val dark = mode.isDark(isSystemInDarkTheme())
    val base = if (dark) DarkPalette else LightPalette
    val target = base.copy(accent = accent.accent(dark), accentSoft = if (dark) accent.darkSoft else accent.lightSoft)
    val palette = FinoraPalette(
        dark = dark,
        background = animated(target.background, "background"),
        surface = animated(target.surface, "surface"),
        surfaceRaised = animated(target.surfaceRaised, "surfaceRaised"),
        input = animated(target.input, "input"),
        border = animated(target.border, "border"),
        accent = animated(target.accent, "accent"),
        accentSoft = animated(target.accentSoft, "accentSoft"),
        mint = animated(target.mint, "mint"),
        text = animated(target.text, "text"),
        muted = animated(target.muted, "muted"),
        negative = animated(target.negative, "negative"),
        warning = animated(target.warning, "warning"),
        shadowDark = animated(target.shadowDark, "shadowDark"),
        shadowLight = animated(target.shadowLight, "shadowLight"),
    )
    Finora.palette = palette
    MaterialTheme(colorScheme = colorsFor(palette), typography = typography, shapes = shapes, content = content)
}
