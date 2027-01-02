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
    primary = InkPrimaryLight,
    onPrimary = OnInkLight,
    primaryContainer = StudioGreyLight,
    onPrimaryContainer = InkPrimaryLight,
    secondary = SageSecondaryLight,
    onSecondary = PureWhite,
    secondaryContainer = SageContainerLight,
    onSecondaryContainer = OnSageContainerLight,
    tertiary = TerracottaTertiaryLight,
    onTertiary = PureWhite,
    tertiaryContainer = TerracottaContainerLight,
    onTertiaryContainer = OnTerracottaContainerLight,
    error = TerracottaTertiaryLight,
    onError = PureWhite,
    errorContainer = TerracottaContainerLight,
    onErrorContainer = OnTerracottaContainerLight,
    background = AlabasterLight,
    onBackground = InkPrimaryLight,
    surface = AlabasterLight,
    onSurface = InkPrimaryLight,
    surfaceVariant = StudioGreyLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = SurfaceLowLight,
    surfaceContainer = StudioGreyLight,
    surfaceContainerHigh = SurfaceHighLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight
)

private val DarkColorScheme = darkColorScheme(
    primary = AlabasterPrimaryDark,
    onPrimary = OnAlabasterDark,
    primaryContainer = StudioContainerDark,
    onPrimaryContainer = AlabasterPrimaryDark,
    secondary = SageSecondaryDark,
    onSecondary = Color(0xFF13261A),
    secondaryContainer = SageContainerDark,
    onSecondaryContainer = OnSageContainerDark,
    tertiary = TerracottaTertiaryDark,
    onTertiary = Color(0xFF3E180B),
    tertiaryContainer = TerracottaContainerDark,
    onTertiaryContainer = OnTerracottaContainerDark,
    error = TerracottaTertiaryDark,
    onError = Color(0xFF3E180B),
    errorContainer = TerracottaContainerDark,
    onErrorContainer = OnTerracottaContainerDark,
    background = CharcoalDark,
    onBackground = AlabasterPrimaryDark,
    surface = CharcoalDark,
    onSurface = AlabasterPrimaryDark,
    surfaceVariant = StudioContainerDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    surfaceContainerLowest = SurfaceLowestDark,
    surfaceContainerLow = SurfaceLowDark,
    surfaceContainer = StudioContainerDark,
    surfaceContainerHigh = SurfaceHighDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark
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

@Composable
fun statusDotColor(
    status: GarmentStatus,
    darkTheme: Boolean = LocalDarkTheme.current
): Color = when (status) {
    GarmentStatus.CLEAN -> if (darkTheme) StatusDotCleanDark else StatusDotCleanLight
    GarmentStatus.WORN -> if (darkTheme) StatusDotWornDark else StatusDotWornLight
    GarmentStatus.IN_LAUNDRY -> if (darkTheme) StatusDotLaundryDark else StatusDotLaundryLight
}
