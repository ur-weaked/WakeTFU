package com.waketfu.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.waketfu.R

val NunitoFontFamily = FontFamily(
    Font(R.font.nunito_regular, FontWeight.Normal),
    Font(R.font.nunito_medium, FontWeight.Medium),
    Font(R.font.nunito_semibold, FontWeight.SemiBold),
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold)
)

private val BaseTypography = Typography()

private fun TextStyle.nunito(bumpSp: Float = 0f): TextStyle = copy(
    fontFamily = NunitoFontFamily,
    fontSize = (fontSize.value + bumpSp).sp,
    lineHeight = (lineHeight.value + bumpSp).sp
)

val WakeTFUTypography = Typography(
    displayLarge = BaseTypography.displayLarge.nunito(),
    displayMedium = BaseTypography.displayMedium.nunito(),
    displaySmall = BaseTypography.displaySmall.nunito(),
    headlineLarge = BaseTypography.headlineLarge.nunito(),
    headlineMedium = BaseTypography.headlineMedium.nunito(),
    headlineSmall = BaseTypography.headlineSmall.nunito(),
    titleLarge = BaseTypography.titleLarge.nunito(1.5f),
    titleMedium = BaseTypography.titleMedium.nunito(1.5f),
    titleSmall = BaseTypography.titleSmall.nunito(1.5f),
    bodyLarge = BaseTypography.bodyLarge.nunito(1.5f),
    bodyMedium = BaseTypography.bodyMedium.nunito(1.5f),
    bodySmall = BaseTypography.bodySmall.nunito(1.5f),
    labelLarge = BaseTypography.labelLarge.nunito(1.5f),
    labelMedium = BaseTypography.labelMedium.nunito(1.5f),
    labelSmall = BaseTypography.labelSmall.nunito(1.5f)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1E4FD1),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E3FF),
    onPrimaryContainer = Color(0xFF072059),
    secondary = Color(0xFF4F5D75),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6ECF5),
    onSecondaryContainer = Color(0xFF17253B),
    tertiary = Color(0xFFC44B1A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE0D3),
    onTertiaryContainer = Color(0xFF5C1E04),
    background = Color(0xFFF6F8FB),
    onBackground = Color(0xFF131922),
    surface = Color(0xFFF6F8FB),
    onSurface = Color(0xFF131922),
    surfaceVariant = Color(0xFFE7ECF4),
    onSurfaceVariant = Color(0xFF4B5568),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF3F8),
    surfaceContainer = Color(0xFFE9EEF6),
    surfaceContainerHigh = Color(0xFFDFE7F4),
    surfaceContainerHighest = Color(0xFFD3DDF0),
    outline = Color(0xFF6B778D),
    outlineVariant = Color(0xFFC9D2E1),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF94B5FF),
    onPrimary = Color(0xFF002A6E),
    primaryContainer = Color(0xFF1A3B82),
    onPrimaryContainer = Color(0xFFDCE7FF),
    secondary = Color(0xFFB9C4D8),
    onSecondary = Color(0xFF243146),
    secondaryContainer = Color(0xFF28344B),
    onSecondaryContainer = Color(0xFFDCE5F5),
    tertiary = Color(0xFFFFB595),
    onTertiary = Color(0xFF5C1D03),
    tertiaryContainer = Color(0xFF7B2A08),
    onTertiaryContainer = Color(0xFFFFE0D3),
    background = Color(0xFF0C1018),
    onBackground = Color(0xFFE8EDF8),
    surface = Color(0xFF0C1018),
    onSurface = Color(0xFFE8EDF8),
    surfaceVariant = Color(0xFF161D2B),
    onSurfaceVariant = Color(0xFFA0AEC6),
    surfaceContainerLowest = Color(0xFF080C13),
    surfaceContainerLow = Color(0xFF121824),
    surfaceContainer = Color(0xFF181F2C),
    surfaceContainerHigh = Color(0xFF1F2839),
    surfaceContainerHighest = Color(0xFF283349),
    outline = Color(0xFF8B97AD),
    outlineVariant = Color(0xFF2E394E),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

@Composable
fun WakeTFUTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = WakeTFUTypography,
        content = content
    )
}
