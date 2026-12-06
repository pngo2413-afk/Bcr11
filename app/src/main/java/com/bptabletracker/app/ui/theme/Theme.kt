package com.bptabletracker.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val TrackerColorScheme = darkColorScheme(
    primary = ColorPlayerGreen,
    onPrimary = TextPrimary,
    secondary = ColorBankerRed,
    onSecondary = TextPrimary,
    tertiary = ColorTieYellow,
    onTertiary = ColorTieTextDark,
    background = BgSlate,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextMuted,
    outline = BorderHairline
)

@Composable
fun BPTableTrackerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TrackerColorScheme,
        content = content
    )
}
