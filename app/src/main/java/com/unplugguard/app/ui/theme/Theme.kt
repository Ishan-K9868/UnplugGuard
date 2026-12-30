package com.unplugguard.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unplugguard.app.data.ThemeMode

/**
 * Poppy semantic tokens inspired by pocket-synth hardware + Material 3 Expressive.
 * Light ("Daylight Arcade") and Dark ("Midnight Express") are balanced independently
 * so neither feels muddy, flat, or sterile.
 */
@Immutable
data class GuardPoppyColors(
    val canvas: Color,
    val cardElevated: Color,
    val cardStroke: Color,
    val inkPrimary: Color,
    val inkMuted: Color,
    val violetPop: Color,
    val violetContainer: Color,
    val onVioletContainer: Color,
    val armedMint: Color,
    val armedGlow: Color,
    val onArmed: Color,
    val armedContainer: Color,
    val graceAmber: Color,
    val graceGlow: Color,
    val onGrace: Color,
    val graceContainer: Color,
    val alarmCoral: Color,
    val alarmGlow: Color,
    val onAlarm: Color,
    val alarmContainer: Color,
    val stickerYellow: Color,
    val onStickerYellow: Color,
    val electricCyan: Color,
    val cyanContainer: Color,
    val onCyanContainer: Color,
    val watermarkInk: Color,
    val unpluggedOrb: Color,
    val onUnpluggedOrb: Color
)

private val DaylightArcadeColors = GuardPoppyColors(
    canvas = Color(0xFFF6F1FF),
    cardElevated = Color(0xFFFFFFFF),
    cardStroke = Color(0xFFE1D5FF),
    inkPrimary = Color(0xFF17112B),
    inkMuted = Color(0xFF5D527C),
    violetPop = Color(0xFF6B38FB),
    violetContainer = Color(0xFFECE4FF),
    onVioletContainer = Color(0xFF2D0A93),
    armedMint = Color(0xFF00C258),
    armedGlow = Color(0xFF00E676),
    onArmed = Color(0xFF042612),
    armedContainer = Color(0xFFD5FCE5),
    graceAmber = Color(0xFFFF7A00),
    graceGlow = Color(0xFFFFB703),
    onGrace = Color(0xFF2B1200),
    graceContainer = Color(0xFFFFE7CE),
    alarmCoral = Color(0xFFFF2458),
    alarmGlow = Color(0xFFFF5C8A),
    onAlarm = Color(0xFFFFFFFF),
    alarmContainer = Color(0xFFFFDCE5),
    stickerYellow = Color(0xFFFFDE3B),
    onStickerYellow = Color(0xFF241A00),
    electricCyan = Color(0xFF00A8E8),
    cyanContainer = Color(0xFFD6F3FF),
    onCyanContainer = Color(0xFF003B56),
    watermarkInk = Color(0xFF6B38FB).copy(alpha = 0.08f),
    unpluggedOrb = Color(0xFFE6DDFB),
    onUnpluggedOrb = Color(0xFF544775)
)

private val MidnightExpressColors = GuardPoppyColors(
    canvas = Color(0xFF0E091E),
    cardElevated = Color(0xFF191233),
    cardStroke = Color(0xFF33265F),
    inkPrimary = Color(0xFFF8F4FF),
    inkMuted = Color(0xFFB3A6D9),
    violetPop = Color(0xFF9B72FF),
    violetContainer = Color(0xFF2A1D56),
    onVioletContainer = Color(0xFFE9DDFF),
    armedMint = Color(0xFF00E676),
    armedGlow = Color(0xFF69F0AE),
    onArmed = Color(0xFF032110),
    armedContainer = Color(0xFF0B3A24),
    graceAmber = Color(0xFFFFB703),
    graceGlow = Color(0xFFFFD166),
    onGrace = Color(0xFF281A00),
    graceContainer = Color(0xFF3F2B04),
    alarmCoral = Color(0xFFFF3864),
    alarmGlow = Color(0xFFFF758F),
    onAlarm = Color(0xFFFFFFFF),
    alarmContainer = Color(0xFF4B0D20),
    stickerYellow = Color(0xFFFFE44D),
    onStickerYellow = Color(0xFF1F1800),
    electricCyan = Color(0xFF2EE6FF),
    cyanContainer = Color(0xFF093647),
    onCyanContainer = Color(0xFFB9F5FF),
    watermarkInk = Color(0xFF9B72FF).copy(alpha = 0.11f),
    unpluggedOrb = Color(0xFF241B44),
    onUnpluggedOrb = Color(0xFF9F92C7)
)

val LocalPoppyColors = staticCompositionLocalOf { DaylightArcadeColors }

private val PoppyLightColorScheme = lightColorScheme(
    primary = Color(0xFF6B38FB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFECE4FF),
    onPrimaryContainer = Color(0xFF2D0A93),
    secondary = Color(0xFF00A8E8),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD6F3FF),
    onSecondaryContainer = Color(0xFF003B56),
    tertiary = Color(0xFFFFDE3B),
    onTertiary = Color(0xFF241A00),
    tertiaryContainer = Color(0xFFFFF4B8),
    onTertiaryContainer = Color(0xFF3D3000),
    error = Color(0xFFFF2458),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDCE5),
    onErrorContainer = Color(0xFF630019),
    background = Color(0xFFF6F1FF),
    onBackground = Color(0xFF17112B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF17112B),
    surfaceVariant = Color(0xFFECE4FF),
    onSurfaceVariant = Color(0xFF5D527C),
    outline = Color(0xFFD2C3F8),
    outlineVariant = Color(0xFFE6DCFF)
)

private val PoppyDarkColorScheme = darkColorScheme(
    primary = Color(0xFF9B72FF),
    onPrimary = Color(0xFF190057),
    primaryContainer = Color(0xFF2A1D56),
    onPrimaryContainer = Color(0xFFE9DDFF),
    secondary = Color(0xFF2EE6FF),
    onSecondary = Color(0xFF002833),
    secondaryContainer = Color(0xFF093647),
    onSecondaryContainer = Color(0xFFB9F5FF),
    tertiary = Color(0xFFFFE44D),
    onTertiary = Color(0xFF1F1800),
    tertiaryContainer = Color(0xFF423600),
    onTertiaryContainer = Color(0xFFFFF0A1),
    error = Color(0xFFFF3864),
    onError = Color(0xFF3B0010),
    errorContainer = Color(0xFF4B0D20),
    onErrorContainer = Color(0xFFFFD6DF),
    background = Color(0xFF0E091E),
    onBackground = Color(0xFFF8F4FF),
    surface = Color(0xFF191233),
    onSurface = Color(0xFFF8F4FF),
    surfaceVariant = Color(0xFF261C49),
    onSurfaceVariant = Color(0xFFB3A6D9),
    outline = Color(0xFF46367A),
    outlineVariant = Color(0xFF2F2359)
)

private val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

/**
 * Dramatic scale contrast, tight negative tracking on display headlines,
 * monospace uppercase labels, and tabular numerals (tnum) on live counters.
 */
private val ExpressiveTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        fontSize = 54.sp,
        lineHeight = 56.sp,
        letterSpacing = (-2.0).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.8).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.4).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.2).sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum"
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 1.1.sp,
        fontFeatureSettings = "tnum"
    )
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UnplugGuardTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val basePoppy = if (isDark) MidnightExpressColors else DaylightArcadeColors

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> PoppyDarkColorScheme
        else -> PoppyLightColorScheme
    }

    CompositionLocalProvider(LocalPoppyColors provides basePoppy) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            shapes = ExpressiveShapes,
            typography = ExpressiveTypography,
            content = content
        )
    }
}

object GuardTheme {
    val poppy: GuardPoppyColors
        @Composable get() = LocalPoppyColors.current
}
