package com.letter.zeropwa.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.letter.zeropwa.data.AppThemeMode
import com.letter.zeropwa.data.AppThemeState

val ZeroPwaLightColors: ColorScheme = lightColorScheme(
    primary = ZeroPwaPalette.Cobalt,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDDE3FF),
    onPrimaryContainer = Color(0xFF001550),
    inversePrimary = Color(0xFFB4C5FF),
    secondary = ZeroPwaPalette.AquaDeep,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFB2F5EC),
    onSecondaryContainer = Color(0xFF00201C),
    tertiary = ZeroPwaPalette.CoralDeep,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDBD0),
    onTertiaryContainer = Color(0xFF3B0A00),
    background = ZeroPwaPalette.Paper,
    onBackground = ZeroPwaPalette.Ink,
    surface = ZeroPwaPalette.Paper,
    onSurface = ZeroPwaPalette.Ink,
    surfaceVariant = Color(0xFFE2E1F0),
    onSurfaceVariant = Color(0xFF45465A),
    surfaceTint = ZeroPwaPalette.Cobalt,
    inverseSurface = Color(0xFF2F303B),
    inverseOnSurface = Color(0xFFF2EFFA),
    surfaceBright = Color(0xFFFBF8FF),
    surfaceDim = Color(0xFFD9D7E7),
    surfaceContainer = Color(0xFFEEECFA),
    surfaceContainerHigh = Color(0xFFE8E6F5),
    surfaceContainerHighest = Color(0xFFE2E0F0),
    surfaceContainerLow = Color(0xFFF4F2FF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF757689),
    outlineVariant = Color(0xFFC6C5D6),
    scrim = Color(0xFF000000)
)

val ZeroPwaDarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFB8C6FF),
    onPrimary = Color(0xFF00276B),
    primaryContainer = Color(0xFF2448C7),
    onPrimaryContainer = Color(0xFFDDE3FF),
    inversePrimary = ZeroPwaPalette.Cobalt,
    secondary = Color(0xFF5FE6D8),
    onSecondary = Color(0xFF003733),
    secondaryContainer = Color(0xFF00504A),
    onSecondaryContainer = Color(0xFFB2F5EC),
    tertiary = Color(0xFFFFB59E),
    onTertiary = Color(0xFF5B1900),
    tertiaryContainer = Color(0xFF9B2F0C),
    onTertiaryContainer = Color(0xFFFFDBD0),
    background = Color(0xFF0F1018),
    onBackground = Color(0xFFE4E3F0),
    surface = Color(0xFF12131C),
    onSurface = Color(0xFFE4E3F0),
    surfaceVariant = Color(0xFF444557),
    onSurfaceVariant = Color(0xFFC6C5D8),
    surfaceTint = Color(0xFFB8C6FF),
    inverseSurface = Color(0xFFE4E3F0),
    inverseOnSurface = Color(0xFF2F303B),
    surfaceBright = Color(0xFF393A45),
    surfaceDim = Color(0xFF0F1018),
    surfaceContainer = Color(0xFF1D1E29),
    surfaceContainerHigh = Color(0xFF272835),
    surfaceContainerHighest = Color(0xFF323341),
    surfaceContainerLow = Color(0xFF181923),
    surfaceContainerLowest = Color(0xFF0A0B12),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF9091A5),
    outlineVariant = Color(0xFF444557),
    scrim = Color(0xFF000000)
)

val ExpressiveShapes: Shapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ZeroPwaTheme(
    content: @Composable () -> Unit
) {
    val themeMode by AppThemeState.themeMode.collectAsState()
    val dynamicColor by AppThemeState.dynamicColor.collectAsState()

    val darkTheme = when (themeMode) {
        AppThemeMode.FOLLOW_SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> ZeroPwaDarkColors
        else -> ZeroPwaLightColors
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        shapes = ExpressiveShapes,
        typography = ExpressiveTypography,
        content = content
    )
}
