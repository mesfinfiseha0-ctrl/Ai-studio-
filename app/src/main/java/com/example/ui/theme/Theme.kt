package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FidelCutColorScheme = darkColorScheme(
    primary = BrassGold,
    onPrimary = OnBrassGold,
    primaryContainer = BrassGoldContainer,
    onPrimaryContainer = BrassGoldBright,
    secondary = HighlandEmerald,
    onSecondary = ObsidianBlack,
    secondaryContainer = HighlandEmeraldContainer,
    onSecondaryContainer = HighlandEmerald,
    tertiary = TerracottaCrimson,
    onTertiary = TeffCream,
    tertiaryContainer = TerracottaContainer,
    onTertiaryContainer = TerracottaCrimson,
    background = StudioVoid,
    onBackground = TeffCream,
    surface = StudioSurface,
    onSurface = TeffCream,
    surfaceVariant = StudioSurfaceHigh,
    onSurfaceVariant = MutedStone,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = StudioVoid,
    surfaceContainer = StudioSurface,
    surfaceContainerHigh = StudioSurfaceHigh,
    surfaceContainerHighest = StudioSurfaceHighest,
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle,
    error = TerracottaCrimson,
    onError = ObsidianBlack,
    errorContainer = TerracottaContainer,
    onErrorContainer = TeffCream,
)

val FidelCutShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun FidelCutTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = FidelCutColorScheme,
        typography = FidelCutTypography,
        shapes = FidelCutShapes,
        content = content,
    )
}
