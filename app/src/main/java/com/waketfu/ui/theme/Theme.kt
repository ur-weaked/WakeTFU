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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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

val WakeTFUTypography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = NunitoFontFamily),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = NunitoFontFamily),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = NunitoFontFamily),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = NunitoFontFamily),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = NunitoFontFamily),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = NunitoFontFamily),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = NunitoFontFamily),
    titleMedium = BaseTypography.titleMedium.copy(fontFamily = NunitoFontFamily),
    titleSmall = BaseTypography.titleSmall.copy(fontFamily = NunitoFontFamily),
    bodyLarge = BaseTypography.bodyLarge.copy(fontFamily = NunitoFontFamily),
    bodyMedium = BaseTypography.bodyMedium.copy(fontFamily = NunitoFontFamily),
    bodySmall = BaseTypography.bodySmall.copy(fontFamily = NunitoFontFamily),
    labelLarge = BaseTypography.labelLarge.copy(fontFamily = NunitoFontFamily),
    labelMedium = BaseTypography.labelMedium.copy(fontFamily = NunitoFontFamily),
    labelSmall = BaseTypography.labelSmall.copy(fontFamily = NunitoFontFamily)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF2452B3),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE6FF),
    onPrimaryContainer = Color(0xFF0A245C),
    secondary = Color(0xFF4F5E78),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE5ECFA),
    onSecondaryContainer = Color(0xFF172742),
    tertiary = Color(0xFFC44B1A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE0D3),
    onTertiaryContainer = Color(0xFF5C1E04),
    background = Color(0xFFF4F7FC),
    onBackground = Color(0xFF141B27),
    surface = Color(0xFFF4F7FC),
    onSurface = Color(0xFF141B27),
    surfaceVariant = Color(0xFFE6ECF6),
    onSurfaceVariant = Color(0xFF4C576B),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEEF2F9),
    surfaceContainer = Color(0xFFE9EEF7),
    surfaceContainerHigh = Color(0xFFE1E8F3),
    surfaceContainerHighest = Color(0xFFD8E1F0),
    outlineVariant = Color(0xFFCDD5E3),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFAFC6FF),
    onPrimary = Color(0xFF002D75),
    primaryContainer = Color(0xFF1B3A7C),
    onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = Color(0xFFBCC7DC),
    onSecondary = Color(0xFF263349),
    secondaryContainer = Color(0xFF2B3850),
    onSecondaryContainer = Color(0xFFDCE5F7),
    tertiary = Color(0xFFFFB595),
    onTertiary = Color(0xFF5C1D03),
    tertiaryContainer = Color(0xFF7B2A08),
    onTertiaryContainer = Color(0xFFFFE0D3),
    background = Color(0xFF0B0F17),
    onBackground = Color(0xFFE6ECFA),
    surface = Color(0xFF0B0F17),
    onSurface = Color(0xFFE6ECFA),
    surfaceVariant = Color(0xFF151C29),
    onSurfaceVariant = Color(0xFFA0AEC8),
    surfaceContainerLowest = Color(0xFF080B12),
    surfaceContainerLow = Color(0xFF111722),
    surfaceContainer = Color(0xFF151C29),
    surfaceContainerHigh = Color(0xFF1C2434),
    surfaceContainerHighest = Color(0xFF242F43),
    outlineVariant = Color(0xFF2B3549),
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
