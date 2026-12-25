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
    primary = Color(0xFF0F766E), onPrimary = Color.White,
    primaryContainer = Color(0xFFE8F1F0), onPrimaryContainer = Color(0xFF0B3D39),
    background = Color(0xFFF4F5F6), onBackground = Color(0xFF14181C),
    surface = Color.White, onSurface = Color(0xFF14181C),
    surfaceVariant = Color(0xFFEDEFF1), onSurfaceVariant = Color(0xFF5B6670),
    outline = Color(0xFFC9CED3), outlineVariant = Color(0xFFE0E4E7),
    error = Color(0xFFB4391C), onError = Color.White,
    errorContainer = Color(0xFFFCE4DD), onErrorContainer = Color(0xFF5A1A0A),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF2DB3A6), onPrimary = Color(0xFF06201D),
    primaryContainer = Color(0xFF13292A), onPrimaryContainer = Color(0xFFBFE9E4),
    background = Color(0xFF0F1214), onBackground = Color(0xFFE7EBEE),
    surface = Color(0xFF171B1F), onSurface = Color(0xFFE7EBEE),
    surfaceVariant = Color(0xFF20262B), onSurfaceVariant = Color(0xFF8D99A3),
    outline = Color(0xFF3A434B), outlineVariant = Color(0xFF262C32),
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
