package com.sebxcode.vibely.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontFamily
import org.jetbrains.compose.resources.Font
import com.sebxcode.vibely.resources.Res
import com.sebxcode.vibely.resources.plus_jakarta_sans

object VibelyColors {
    val Primary = Color(0xFF6C4CF1)
    val Like = Color(0xFF168562)
    val Pass = Color(0xFFE5415D)
}

@Composable
fun VibelyTheme(dark: Boolean = isSystemInDarkTheme(), highContrast: Boolean = false, content: @Composable () -> Unit) {
    val family = FontFamily(Font(Res.font.plus_jakarta_sans))
    val base = if (dark) darkColorScheme(
        primary = Color(0xFFC5B8FF),
        onPrimary = Color(0xFF28165F),
        primaryContainer = Color(0xFF382A68),
        onPrimaryContainer = Color(0xFFE9E1FF),
        secondary = Color(0xFFC5F36B),
        onSecondary = Color(0xFF253600),
        secondaryContainer = Color(0xFF344C10),
        onSecondaryContainer = Color(0xFFF5F6F8),
        tertiary = Color(0xFFB4B2C4),
        tertiaryContainer = Color(0xFF292938),
        surfaceContainerLowest = Color(0xFF14141C),
        surfaceContainerLow = Color(0xFF1D1D28),
        surfaceContainer = Color(0xFF1D1D28),
        surfaceContainerHigh = Color(0xFF292938),
        surfaceContainerHighest = Color(0xFF343446),
        background = Color(0xFF14141C),
        surface = Color(0xFF1D1D28),
        surfaceVariant = Color(0xFF292938),
        onSurface = Color(0xFFF5F6F8),
        onSurfaceVariant = Color(0xFFB4B2C4),
        outlineVariant = Color(0xFF3C3A4D),
        outline = Color(0xFF75728A),
        error = Color(0xFFFFB3B9), onError = Color(0xFF5C0F18),
        errorContainer = Color(0xFF5A1B22), onErrorContainer = Color(0xFFFFDADD)
    )
    else lightColorScheme(
        primary = Color(0xFF6C4CF1),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFEAE5FF),
        onPrimaryContainer = Color(0xFF24105F),
        secondary = Color(0xFF405A00),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFC5F36B),
        onSecondaryContainer = Color(0xFF201E2B),
        tertiary = Color(0xFF964400),
        tertiaryContainer = Color(0xFFEFEDF7),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF7F7FA),
        surfaceContainer = Color(0xFFEFEDF7),
        surfaceContainerHigh = Color(0xFFE8E5F3),
        surfaceContainerHighest = Color(0xFFDFDCEB),
        background = Color(0xFFF7F7FA),
        surface = Color.White,
        surfaceVariant = Color(0xFFEFEDF7),
        onSurface = Color(0xFF201E2B),
        onSurfaceVariant = Color(0xFF5F5D6C),
        outlineVariant = Color(0xFFDCD8EA),
        outline = Color(0xFF8C88A3),
        error = Color(0xFFC42B3A), onError = Color.White,
        errorContainer = Color(0xFFFDE8EA), onErrorContainer = Color(0xFF5C0F18)
    )
    val ink = if (dark) Color.White else Color.Black
    val accent = if (dark) Color(0xFFE0D7FF) else Color(0xFF3B219F)
    val colors = if (!highContrast) base else base.copy(
        primary = accent, onPrimary = if (dark) Color.Black else Color.White,
        onSurface = ink, onSurfaceVariant = ink, onBackground = ink,
        outline = ink, outlineVariant = if (dark) Color(0xFFB4B2C4) else Color(0xFF5F5D6C)
    )
    val standard = if (dark) DarkRoles else LightRoles
    val roles = if (highContrast) standard.copy(link = accent, field = ink, raisedField = ink,
        sent = accent, onSent = if (dark) Color.Black else Color.White) else standard
    MaterialTheme(
        colorScheme = colors,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(10.dp), large = RoundedCornerShape(12.dp),
            extraLarge = RoundedCornerShape(16.dp)
        ),
        typography = Typography(
            headlineLarge = TextStyle(fontFamily = family, fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold),
            headlineMedium = TextStyle(fontFamily = family, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
            titleLarge = TextStyle(fontFamily = family, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
            titleMedium = TextStyle(fontFamily = family, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
            bodyLarge = TextStyle(fontFamily = family, fontSize = 16.sp, lineHeight = 24.sp),
            bodyMedium = TextStyle(fontFamily = family, fontSize = 14.sp, lineHeight = 20.sp),
            titleSmall = TextStyle(fontFamily = family, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
            bodySmall = TextStyle(fontFamily = family, fontSize = 14.sp, lineHeight = 20.sp),
            labelLarge = TextStyle(fontFamily = family, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
            labelMedium = TextStyle(fontFamily = family, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
            labelSmall = TextStyle(fontFamily = family, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
        )
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface, LocalVibe provides roles, content = content)
    }
}

data class VibeColors(
    val link: Color, val field: Color, val raisedField: Color,
    val success: Color, val successContainer: Color, val onSuccess: Color,
    val warning: Color, val warningContainer: Color, val onWarning: Color,
    val info: Color, val infoContainer: Color, val onInfo: Color,
    val sent: Color, val onSent: Color, val selection: Color, val onSelection: Color
) {
    val focus get() = link
}

internal val LightRoles = VibeColors(
    Color(0xFF5336C2), Color(0xFF8C88A3), Color(0xFF817D98),
    Color(0xFF1B7F4B), Color(0xFFDDF5E7), Color(0xFF0B3D23),
    Color(0xFF8A5A00), Color(0xFFFFEFC7), Color(0xFF402B00),
    Color(0xFF1F63C6), Color(0xFFE1ECFF), Color(0xFF0C2A5C),
    VibelyColors.Primary, Color.White, Color(0xFFEAE5FF), Color(0xFF28165F)
)
internal val DarkRoles = VibeColors(
    Color(0xFFC0AEFF), Color(0xFF75728A), Color(0xFF827F98),
    Color(0xFF7BDCA3), Color(0xFF153D2A), Color(0xFFCBF2DC),
    Color(0xFFFFCB66), Color(0xFF4A3500), Color(0xFFFFE9B8),
    Color(0xFF9CC2FF), Color(0xFF17335F), Color(0xFFD6E6FF),
    Color(0xFF28165F), Color(0xFFE9E1FF), Color(0xFF28165F), Color(0xFFC5B8FF)
)
private val LocalVibe = staticCompositionLocalOf { LightRoles }
val MaterialTheme.vibe: VibeColors @Composable get() = LocalVibe.current
val MaterialTheme.eyebrow: TextStyle @Composable get() = typography.labelSmall.copy(
    fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp
)

object VibeShape {
    val field = RoundedCornerShape(10.dp)
    val action = RoundedCornerShape(14.dp)
    val card = RoundedCornerShape(20.dp)
    val banner = RoundedCornerShape(24.dp)
    val sheet = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
}
