package com.bubblereader.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Comic-print palette: cream paper, warm ink, bold crimson / cobalt / golden-yellow
 * spot colours. No wallpaper-based dynamic colours, so the app always looks like a comic.
 */
private val ComicInk = Color(0xFF1A1410)
private val ComicPaper = Color(0xFFFFF8E7)
private val ComicPaperBright = Color(0xFFFFFDF6)
private val ComicRed = Color(0xFFC8102E)
private val ComicRedDark = Color(0xFF8E0B20)
private val ComicRedSoft = Color(0xFFFFDADB)
private val ComicBlue = Color(0xFF1846B8)
private val ComicBlueSoft = Color(0xFFD9E2FF)
private val ComicYellow = Color(0xFFF2B705)
private val ComicYellowSoft = Color(0xFFFFE9A6)

private val ComicLightColorScheme = lightColorScheme(
    primary = ComicRed,
    onPrimary = Color.White,
    primaryContainer = ComicRedSoft,
    onPrimaryContainer = Color(0xFF410008),
    inversePrimary = Color(0xFFFFB3B6),

    secondary = ComicBlue,
    onSecondary = Color.White,
    secondaryContainer = ComicBlueSoft,
    onSecondaryContainer = Color(0xFF00164F),
    tertiary = ComicYellow,
    onTertiary = Color(0xFF261A00),
    tertiaryContainer = ComicYellowSoft,
    onTertiaryContainer = Color(0xFF3D2C00),

    background = ComicPaper,
    onBackground = ComicInk,
    surface = ComicPaper,
    onSurface = ComicInk,
    surfaceVariant = Color(0xFFF2E5C9),
    onSurfaceVariant = Color(0xFF594A3A),
    surfaceTint = ComicRed,
    inverseSurface = Color(0xFF2B211A),
    inverseOnSurface = Color(0xFFFFF1DF),

    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),

    outline = Color(0xFF8A7662),
    outlineVariant = Color(0xFFD8C6AD),
    scrim = Color.Black,
    surfaceBright = ComicPaperBright,
    surfaceDim = Color(0xFFE9DCC2),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFF9EC),
    surfaceContainer = Color(0xFFFFF3DC),
    surfaceContainerHigh = Color(0xFFF8E8CC),
    surfaceContainerHighest = Color(0xFFF0DDBB),
)

private val ComicDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFF6B7A),
    onPrimary = Color(0xFF64000F),
    primaryContainer = Color(0xFF8E1425),
    onPrimaryContainer = Color(0xFFFFDADC),
    inversePrimary = Color(0xFFC8102E),

    secondary = Color(0xFF8FB0FF),
    onSecondary = Color(0xFF00246B),
    secondaryContainer = Color(0xFF173C93),
    onSecondaryContainer = Color(0xFFD9E2FF),
    tertiary = Color(0xFFFFD166),
    onTertiary = Color(0xFF3D2C00),
    tertiaryContainer = Color(0xFF5C4500),
    onTertiaryContainer = Color(0xFFFFE7A3),

    background = Color(0xFF14110F),
    onBackground = Color(0xFFFFF1DF),
    surface = Color(0xFF171310),
    onSurface = Color(0xFFFFF1DF),
    surfaceVariant = Color(0xFF3B2F26),
    onSurfaceVariant = Color(0xFFD9C6AE),
    surfaceTint = Color(0xFFFF6B7A),
    inverseSurface = Color(0xFFFFF1DF),
    inverseOnSurface = Color(0xFF2B211A),

    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),

    outline = Color(0xFFA5907A),
    outlineVariant = Color(0xFF51443A),
    scrim = Color.Black,
    surfaceBright = Color(0xFF33291F),
    surfaceDim = Color(0xFF11100E),
    surfaceContainerLowest = Color(0xFF0E0C0A),
    surfaceContainerLow = Color(0xFF1D1814),
    surfaceContainer = Color(0xFF221C17),
    surfaceContainerHigh = Color(0xFF2D251F),
    surfaceContainerHighest = Color(0xFF3A2F27),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BubbleReaderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) ComicDarkColorScheme else ComicLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        typography = BubbleReaderTypography,
        content = content,
    )
}
