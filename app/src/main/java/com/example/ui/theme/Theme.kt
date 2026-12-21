package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightHorologyColorScheme = lightColorScheme(
    primary = IndigoPrimary,
    onPrimary = IndigoOnPrimary,
    primaryContainer = IndigoContainer,
    onPrimaryContainer = OnIndigoContainer,
    secondary = TerracottaSecondary,
    onSecondary = TerracottaOnSecondary,
    secondaryContainer = TerracottaContainer,
    onSecondaryContainer = OnTerracottaContainer,
    tertiary = SageTertiary,
    onTertiary = SageOnTertiary,
    tertiaryContainer = SageContainer,
    onTertiaryContainer = OnSageContainer,
    background = WashiBackground,
    onBackground = SumiOnBackground,
    surface = WashiSurface,
    onSurface = SumiOnBackground,
    surfaceVariant = WashiSurfaceContainer,
    onSurfaceVariant = SumiOnSurfaceVariant,
    surfaceContainerLowest = WashiSurfaceContainerLowest,
    surfaceContainerLow = WashiSurfaceContainerLow,
    surfaceContainer = WashiSurfaceContainer,
    surfaceContainerHigh = WashiSurfaceContainerHigh,
    outline = WashiOutline,
    outlineVariant = WashiOutlineVariant,
)

private val DarkHorologyColorScheme = darkColorScheme(
    primary = MoonlightPrimary,
    onPrimary = MoonlightOnPrimary,
    primaryContainer = MoonlightContainer,
    onPrimaryContainer = OnMoonlightContainer,
    secondary = LanternSecondary,
    onSecondary = LanternOnSecondary,
    secondaryContainer = LanternContainer,
    onSecondaryContainer = OnLanternContainer,
    tertiary = MistSageTertiary,
    onTertiary = MistSageOnTertiary,
    tertiaryContainer = MistSageContainer,
    onTertiaryContainer = OnMistSageContainer,
    background = NightBackground,
    onBackground = AlabasterOnBackground,
    surface = NightSurface,
    onSurface = AlabasterOnBackground,
    surfaceVariant = NightSurfaceContainer,
    onSurfaceVariant = AlabasterOnSurfaceVariant,
    surfaceContainerLowest = NightSurfaceContainerLowest,
    surfaceContainerLow = NightSurfaceContainerLow,
    surfaceContainer = NightSurfaceContainer,
    surfaceContainerHigh = NightSurfaceContainerHigh,
    outline = NightOutline,
    outlineVariant = NightOutlineVariant,
)

val TokineShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
)

@Composable
fun TokineChimeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkHorologyColorScheme else LightHorologyColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = TokineShapes,
        content = content,
    )
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    TokineChimeTheme(darkTheme = darkTheme, content = content)
}
