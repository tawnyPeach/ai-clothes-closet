package com.aicloset.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.aicloset.app.domain.model.GarmentStatus

val LocalDarkTheme = staticCompositionLocalOf { false }
val LocalStudioPolish = staticCompositionLocalOf { true }

private val LightColorScheme = lightColorScheme(
    primary = SagePrimaryLight,
    onPrimary = OnSagePrimaryLight,
    primaryContainer = SageContainerLight,
    onPrimaryContainer = OnSageContainerLight,
    secondary = TerracottaSecondaryLight,
    onSecondary = OnTerracottaSecondaryLight,
    secondaryContainer = TerracottaContainerLight,
    onSecondaryContainer = OnTerracottaContainerLight,
    tertiary = WarmTertiaryLight,
    background = AlabasterBackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnBackgroundLight,
    surfaceVariant = SurfaceCardTonalLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = SurfaceCardElevatedLight,
    surfaceContainer = SurfaceCardTonalLight,
    surfaceContainerHigh = Color(0xFFE7E2D9),
    outline = SurfaceOutlineLight,
    outlineVariant = Color(0xFFE4DED4)
)

private val DarkColorScheme = darkColorScheme(
    primary = SagePrimaryDark,
    onPrimary = OnSagePrimaryDark,
    primaryContainer = SageContainerDark,
    onPrimaryContainer = OnSageContainerDark,
    secondary = TerracottaSecondaryDark,
    onSecondary = OnTerracottaSecondaryDark,
    secondaryContainer = TerracottaContainerDark,
    onSecondaryContainer = OnTerracottaContainerDark,
    tertiary = WarmTertiaryDark,
    background = CharcoalBackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnBackgroundDark,
    surfaceVariant = SurfaceCardTonalDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    surfaceContainerLowest = Color(0xFF0E0F0D),
    surfaceContainerLow = SurfaceCardElevatedDark,
    surfaceContainer = SurfaceCardTonalDark,
    surfaceContainerHigh = Color(0xFF2D302A),
    outline = SurfaceOutlineDark,
    outlineVariant = Color(0xFF31342E)
)

@Composable
fun AiClosetTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    studioPolishEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    CompositionLocalProvider(
        LocalDarkTheme provides darkTheme,
        LocalStudioPolish provides studioPolishEnabled
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ClosetTypography,
            content = content
        )
    }
}

@Composable
fun statusBadgeColors(
    status: GarmentStatus,
    darkTheme: Boolean = LocalDarkTheme.current
): Pair<Color, Color> = when (status) {
    GarmentStatus.CLEAN -> if (darkTheme) {
        StatusCleanContainerDark to StatusCleanContentDark
    } else {
        StatusCleanContainerLight to StatusCleanContentLight
    }
    GarmentStatus.WORN -> if (darkTheme) {
        StatusWornContainerDark to StatusWornContentDark
    } else {
        StatusWornContainerLight to StatusWornContentLight
    }
    GarmentStatus.IN_LAUNDRY -> if (darkTheme) {
        StatusLaundryContainerDark to StatusLaundryContentDark
    } else {
        StatusLaundryContainerLight to StatusLaundryContentLight
    }
}
