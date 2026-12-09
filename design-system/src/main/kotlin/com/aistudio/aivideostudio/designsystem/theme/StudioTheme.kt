package com.aistudio.aivideostudio.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.aivideostudio.designsystem.R

object StudioColors {
    val ObsidianBg = Color(0xFF0A0B0F)
    val StudioSurface = Color(0xFF12141C)
    val StudioSurfaceElevated = Color(0xFF1A1E29)
    val StudioSurfaceHighest = Color(0xFF232837)
    val StudioBorder = Color(0xFF2A3142)

    val CinemaAmber = Color(0xFFF59E0B)
    val CinemaAmberDark = Color(0xFF78350F)
    val ElectricCyan = Color(0xFF22D3EE)
    val ElectricCyanDark = Color(0xFF083344)
    val CrimsonPlayhead = Color(0xFFF43F5E)
    val EmeraldReady = Color(0xFF10B981)
    val VioletTrack = Color(0xFFA855F7)
    val IndigoTrack = Color(0xFF6366F1)

    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

val SpaceGroteskFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

val PlusJakartaFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium)
)

val StudioMonoTextStyle = TextStyle(
    fontFamily = JetBrainsMonoFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp
)

private val DarkStudioColorScheme = darkColorScheme(
    primary = StudioColors.CinemaAmber,
    onPrimary = Color(0xFF0A0B0F),
    primaryContainer = StudioColors.CinemaAmberDark,
    onPrimaryContainer = Color(0xFFFEF3C7),
    secondary = StudioColors.ElectricCyan,
    onSecondary = Color(0xFF041016),
    secondaryContainer = StudioColors.ElectricCyanDark,
    onSecondaryContainer = Color(0xFFCFFAFE),
    tertiary = StudioColors.CrimsonPlayhead,
    onTertiary = Color.White,
    background = StudioColors.ObsidianBg,
    onBackground = StudioColors.TextPrimary,
    surface = StudioColors.StudioSurface,
    onSurface = StudioColors.TextPrimary,
    surfaceVariant = StudioColors.StudioSurfaceElevated,
    onSurfaceVariant = StudioColors.TextSecondary,
    outline = StudioColors.StudioBorder,
    error = Color(0xFFEF4444),
    onError = Color.White
)

private val StudioTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleLarge = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelSmall = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

private val StudioShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun AiVideoStudioTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DarkStudioColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
