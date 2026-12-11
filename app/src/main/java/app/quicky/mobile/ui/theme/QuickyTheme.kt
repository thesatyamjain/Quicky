package app.quicky.mobile.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

@Immutable
data class QuickyColors(
    val surfaceCanvas: Color,
    val surfaceCard: Color,
    val surfaceElevated: Color,
    val borderSubtle: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accentPrimary: Color,
    val accentActive: Color,
    val accentPaused: Color,
    val accentDanger: Color,
    val accentSecondary: Color,
    val isDark: Boolean
)

object QuickyTokens {
    val DarkColors = QuickyColors(
        surfaceCanvas = Color(0xFF000000),
        surfaceCard = Color(0xFF1C1C1E),
        surfaceElevated = Color(0xFF2C2C2E),
        borderSubtle = Color(0xFF38383A),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFAEAEB2),
        textTertiary = Color(0xFF8E8E93),
        accentPrimary = Color(0xFF0A84FF),
        accentActive = Color(0xFF0A84FF),
        accentPaused = Color(0xFFFF9F0A),
        accentDanger = Color(0xFFFF453A),
        accentSecondary = Color(0xFF64D2FF),
        isDark = true
    )

    val LightColors = QuickyColors(
        surfaceCanvas = Color(0xFFF2F2F7),
        surfaceCard = Color(0xFFFFFFFF),
        surfaceElevated = Color(0xFFE5E5EA),
        borderSubtle = Color(0xFFC6C6C8),
        textPrimary = Color(0xFF000000),
        textSecondary = Color(0xFF48484A),
        textTertiary = Color(0xFF636366),
        accentPrimary = Color(0xFF007AFF),
        accentActive = Color(0xFF007AFF),
        accentPaused = Color(0xFFFF9500),
        accentDanger = Color(0xFFFF3B30),
        accentSecondary = Color(0xFF32ADE6),
        isDark = false
    )

    val DarkColorScheme: ColorScheme = darkColorScheme(
        primary = DarkColors.accentPrimary,
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFF172554),
        onPrimaryContainer = Color(0xFFDBEAFE),
        secondary = DarkColors.accentSecondary,
        onSecondary = Color(0xFF042F2E),
        secondaryContainer = Color(0xFF083344),
        onSecondaryContainer = Color(0xFFCFFAFE),
        tertiary = DarkColors.accentActive,
        onTertiary = Color(0xFF022C22),
        tertiaryContainer = Color(0xFF064E3B),
        onTertiaryContainer = Color(0xFFD1FAE5),
        background = DarkColors.surfaceCanvas,
        onBackground = DarkColors.textPrimary,
        surface = DarkColors.surfaceCard,
        onSurface = DarkColors.textPrimary,
        surfaceVariant = DarkColors.surfaceElevated,
        onSurfaceVariant = DarkColors.textSecondary,
        surfaceContainerLowest = DarkColors.surfaceCanvas,
        surfaceContainerLow = DarkColors.surfaceCard,
        surfaceContainer = DarkColors.surfaceCard,
        surfaceContainerHigh = DarkColors.surfaceElevated,
        surfaceContainerHighest = Color(0xFF192338),
        outline = DarkColors.borderSubtle,
        outlineVariant = Color(0xFF162032),
        error = DarkColors.accentDanger,
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFF450A0A),
        onErrorContainer = Color(0xFFFEE2E2)
    )

    val LightColorScheme: ColorScheme = lightColorScheme(
        primary = LightColors.accentPrimary,
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFDBEAFE),
        onPrimaryContainer = Color(0xFF1E3A8A),
        secondary = LightColors.accentSecondary,
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFCFFAFE),
        onSecondaryContainer = Color(0xFF164E63),
        tertiary = LightColors.accentActive,
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFD1FAE5),
        onTertiaryContainer = Color(0xFF064E3B),
        background = LightColors.surfaceCanvas,
        onBackground = LightColors.textPrimary,
        surface = LightColors.surfaceCard,
        onSurface = LightColors.textPrimary,
        surfaceVariant = LightColors.surfaceElevated,
        onSurfaceVariant = LightColors.textSecondary,
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = LightColors.surfaceCanvas,
        surfaceContainer = LightColors.surfaceElevated,
        surfaceContainerHigh = Color(0xFFE2E8F0),
        surfaceContainerHighest = Color(0xFFCBD5E1),
        outline = LightColors.borderSubtle,
        outlineVariant = Color(0xFFCBD5E1),
        error = LightColors.accentDanger,
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFEE2E2),
        onErrorContainer = Color(0xFF7F1D1D)
    )

    val Typography: Typography = Typography(
        displayLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 44.sp,
            lineHeight = 48.sp,
            letterSpacing = (-1.2).sp,
            fontFeatureSettings = "tnum"
        ),
        displayMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 36.sp,
            lineHeight = 40.sp,
            letterSpacing = (-0.9).sp,
            fontFeatureSettings = "tnum"
        ),
        displaySmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 28.sp,
            lineHeight = 32.sp,
            letterSpacing = (-0.6).sp,
            fontFeatureSettings = "tnum"
        ),
        headlineLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 28.sp,
            letterSpacing = (-0.5).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 24.sp,
            letterSpacing = (-0.3).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            lineHeight = 22.sp,
            letterSpacing = (-0.2).sp
        ),
        titleLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            letterSpacing = (-0.2).sp,
            fontFeatureSettings = "tnum"
        ),
        titleMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            letterSpacing = (-0.1).sp,
            fontFeatureSettings = "tnum"
        ),
        titleSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.sp,
            fontFeatureSettings = "tnum"
        ),
        bodyLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.1.sp
        ),
        bodySmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.1.sp
        ),
        labelLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.1.sp,
            fontFeatureSettings = "tnum"
        ),
        labelMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.2.sp,
            fontFeatureSettings = "tnum"
        ),
        labelSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.2.sp,
            fontFeatureSettings = "tnum"
        )
    )

    val Shapes: Shapes = Shapes(
        extraSmall = RoundedCornerShape(6.dp),
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(14.dp),
        large = RoundedCornerShape(20.dp),
        extraLarge = RoundedCornerShape(28.dp)
    )
}

val LocalQuickyColors = staticCompositionLocalOf { QuickyTokens.DarkColors }

object QuickyTheme {
    val colors: QuickyColors
        @Composable
        @ReadOnlyComposable
        get() = LocalQuickyColors.current
}

@Composable
fun QuickyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val quickyColors = if (darkTheme) QuickyTokens.DarkColors else QuickyTokens.LightColors
    val colorScheme = if (darkTheme) QuickyTokens.DarkColorScheme else QuickyTokens.LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalQuickyColors provides quickyColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = QuickyTokens.Typography,
            shapes = QuickyTokens.Shapes,
            content = content
        )
    }
}
