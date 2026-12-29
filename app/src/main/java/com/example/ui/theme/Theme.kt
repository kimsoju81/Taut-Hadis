package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val PastelGreenColorScheme = lightColorScheme(
    primary = PastelEmeraldPrimary,
    onPrimary = PastelMintWhite,
    primaryContainer = PastelGreenPrimaryContainer,
    onPrimaryContainer = Forest900,
    secondary = PastelSageSecondary,
    onSecondary = PastelMintWhite,
    secondaryContainer = PastelGreenContainer,
    onSecondaryContainer = Forest900,
    tertiary = PastelMatchaTertiary,
    onTertiary = PastelMintWhite,
    tertiaryContainer = PastelMatchaContainer,
    onTertiaryContainer = Forest900,
    background = PastelGreenBackground,
    onBackground = Forest900,
    surface = PastelGreenSurface,
    onSurface = Forest900,
    surfaceVariant = PastelGreenVariant,
    onSurfaceVariant = Forest800,
    surfaceTint = PastelEmeraldPrimary,
    surfaceContainerLowest = PastelMintWhite,
    surfaceContainerLow = PastelGreenSurfaceLow,
    surfaceContainer = PastelGreenContainer,
    surfaceContainerHigh = PastelGreenSurfaceHigh,
    surfaceContainerHighest = PastelGreenVariant,
    outline = PastelGreenOutline,
    outlineVariant = PastelGreenOutlineVariant,
    error = ErrorRedLight,
    onError = PastelMintWhite,
    errorContainer = ErrorContainerLight,
    onErrorContainer = MaroonWarningText
)

val TurathShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TautHadisTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = true
            insetsController.isAppearanceLightNavigationBars = true
        }
    }

    MaterialTheme(
        colorScheme = PastelGreenColorScheme,
        typography = AppTypography,
        shapes = TurathShapes,
        content = content
    )
}
