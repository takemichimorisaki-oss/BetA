package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val SenseiDarkColorScheme = darkColorScheme(
    primary = DojoCyan,
    onPrimary = DojoMidnight,
    primaryContainer = DojoCyanContainer,
    onPrimaryContainer = DojoCyanSoft,
    secondary = SenseiGold,
    onSecondary = DojoMidnight,
    secondaryContainer = SenseiGoldContainer,
    onSecondaryContainer = Color(0xFFFEF3C7),
    tertiary = CrimsonBand,
    onTertiary = Color.White,
    tertiaryContainer = CrimsonContainer,
    onTertiaryContainer = Color(0xFFFFE4E6),
    background = DojoMidnight,
    onBackground = DarkInk,
    surface = DojoDeepNavy,
    onSurface = DarkInk,
    surfaceVariant = DojoSlateSurface,
    onSurfaceVariant = DarkMutedInk,
    surfaceContainerHigh = DojoElevatedSurface,
    outline = Color(0xFF334155),
    error = Color(0xFFFB7185),
    onError = DojoMidnight
)

private val SenseiLightColorScheme = lightColorScheme(
    primary = DojoCyanDark,
    onPrimary = Color.White,
    primaryContainer = DojoCyanSoft,
    onPrimaryContainer = Color(0xFF082F49),
    secondary = SenseiGoldDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF451A03),
    tertiary = CrimsonBandDark,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE4E6),
    onTertiaryContainer = Color(0xFF4C0519),
    background = LightCloudBackground,
    onBackground = LightInk,
    surface = LightCardSurface,
    onSurface = LightInk,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightMutedInk,
    surfaceContainerHigh = Color(0xFFDCE6F4),
    outline = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626),
    onError = Color.White
)

val SenseiShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SenseiPinguiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SenseiDarkColorScheme else SenseiLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SenseiTypography,
        shapes = SenseiShapes,
        content = content
    )
}
