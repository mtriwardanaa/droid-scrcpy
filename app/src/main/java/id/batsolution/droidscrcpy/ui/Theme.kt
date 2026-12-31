package id.batsolution.droidscrcpy.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Obsidian tonal hierarchy matching the DroidScrcpy brand icon
val BgDark = Color(0xFF0A0E14)
val SurfaceDark = Color(0xFF121822)
val SurfaceCard = Color(0xFF192230)
val SurfaceHigh = Color(0xFF212D40)
val BorderSubtle = Color(0xFF263346)

// Semantic roles — color carries meaning, never decoration
val AccentBlue = Color(0xFF38BDF8)      // Brand / primary action / active nav
val AccentGreen = Color(0xFF34D399)     // Live / paired / ready state
val AccentAmber = Color(0xFFFBBF24)     // Warning (e.g. Android 12 VD limitation)
val AccentRed = Color(0xFFF87171)       // Destructive / error

val TextPrimary = Color(0xFFEDF2F7)
val TextMuted = Color(0xFF94A3B8)

private val DroidDarkColors = darkColorScheme(
    primary = AccentBlue,
    onPrimary = Color(0xFF051C2C),
    primaryContainer = Color(0xFF0D2F45),
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = AccentGreen,
    onSecondary = Color(0xFF052417),
    secondaryContainer = Color(0xFF0D3326),
    onSecondaryContainer = Color(0xFFA7F3D0),
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextMuted,
    surfaceContainerLowest = BgDark,
    surfaceContainerLow = Color(0xFF0F141D),
    surfaceContainer = SurfaceDark,
    surfaceContainerHigh = SurfaceCard,
    surfaceContainerHighest = SurfaceHigh,
    error = AccentRed,
    onError = Color(0xFF2B0808),
    outline = BorderSubtle,
    outlineVariant = Color(0xFF1E293B)
)

private val DroidTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleSmall = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun DroidScrcpyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DroidDarkColors,
        typography = DroidTypography,
        content = content
    )
}
