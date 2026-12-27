package app.jannetra.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

private val Light = lightColorScheme(
    secondary = Color(0xFF20564C), onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8EAE2), onSecondaryContainer = Color(0xFF143D34),
    tertiaryContainer = Color(0xFFF7EBD5), onTertiaryContainer = Color(0xFF694218),
    surfaceContainerLow = Color(0xFFF7F6F0), surfaceContainer = Color(0xFFF3F2EC),
    surfaceContainerHigh = Color(0xFFF6F5EF), surfaceContainerHighest = Color(0xFFE6ECE6),
    primary = Color(0xFFAC3C1E), onPrimary = Color.White,
    primaryContainer = Color(0xFFF8E4D9), onPrimaryContainer = Color(0xFF532319),
    background = Color(0xFFF9F8F3), onBackground = Color(0xFF18231F),
    surface = Color.White, onSurface = Color(0xFF18231F),
    surfaceVariant = Color(0xFFEEEDE4), onSurfaceVariant = Color(0xFF52635B),
    outline = Color(0xFF737E77), outlineVariant = Color(0xFFDADBD1),
    error = Color(0xFFB4391C), onError = Color.White,
    errorContainer = Color(0xFFFCE4DD), onErrorContainer = Color(0xFF5A1A0A),
)

private val Dark = darkColorScheme(
    secondary = Color(0xFF93D8C7), onSecondary = Color(0xFF103029),
    secondaryContainer = Color(0xFF224940), onSecondaryContainer = Color(0xFFD4F6E9),
    tertiaryContainer = Color(0xFF393024), onTertiaryContainer = Color(0xFFFFDEA8),
    surfaceContainerLow = Color(0xFF17231D), surfaceContainer = Color(0xFF1D2B24),
    surfaceContainerHigh = Color(0xFF24332B), surfaceContainerHighest = Color(0xFF34423B),
    primary = Color(0xFFFF977E), onPrimary = Color(0xFF381408),
    primaryContainer = Color(0xFF4D251A), onPrimaryContainer = Color(0xFFFFDDCE),
    background = Color(0xFF101916), onBackground = Color(0xFFF9F8F3),
    surface = Color(0xFF19251F), onSurface = Color(0xFFF9F8F3),
    surfaceVariant = Color(0xFF29352E), onSurfaceVariant = Color(0xFFBFCCC6),
    outline = Color(0xFF7F9085), outlineVariant = Color(0xFF37463D),
    error = Color(0xFFF07A5C), onError = Color(0xFF2A0D05),
    errorContainer = Color(0xFF4A1F14), onErrorContainer = Color(0xFFFFDAD1),
)

/** One spacing scale for the whole app. */
object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
}

// These are created once. Building them inside JanTheme made every screen redraw on each settings change.
private val AppTypography = Typography().let { t ->
    t.copy(
        headlineLarge = t.headlineLarge.copy(fontSize = 34.sp, lineHeight = 39.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
        headlineMedium = t.headlineMedium.copy(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        titleLarge = t.titleLarge.copy(fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleMedium = t.titleMedium.copy(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        bodyLarge = t.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium = t.bodyMedium.copy(fontSize = 14.5.sp, lineHeight = 21.sp),
        bodySmall = t.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = t.labelLarge.copy(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = t.labelMedium.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
    )
}
private val AppShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
)

@Composable
fun JanTheme(theme: String, bigText: Boolean, content: @Composable () -> Unit) {
    val dark = when (theme) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        (view.context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val d = LocalDensity.current
    val scaled = remember(d.density, d.fontScale, bigText) {
        Density(d.density, d.fontScale * if (bigText) 1.15f else 1f)
    }
    CompositionLocalProvider(LocalDensity provides scaled) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
