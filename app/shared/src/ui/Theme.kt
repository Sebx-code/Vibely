package org.example.tinder.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontFamily
import org.jetbrains.compose.resources.Font
import org.example.tinder.resources.Res
import org.example.tinder.resources.plus_jakarta_sans

object TinderColors {
    val Primary = Color(0xFF6C4CF1)
    val Like = Color(0xFF168562)
    val Pass = Color(0xFFE5415D)
}

@Composable
fun TinderTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val family = FontFamily(Font(Res.font.plus_jakarta_sans))
    val colors = if (dark) darkColorScheme(
        primary = Color(0xFFC5B8FF),
        onPrimary = Color(0xFF28165F),
        primaryContainer = Color(0xFF382A68),
        onPrimaryContainer = Color(0xFFE9E1FF),
        secondary = Color(0xFFC5F36B),
        onSecondary = Color(0xFF253600),
        secondaryContainer = Color(0xFF344C10),
        onSecondaryContainer = Color(0xFFF5F6F8),
        tertiary = Color(0xFFB1B8C3),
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
        onSurfaceVariant = Color(0xFFB1B8C3),
        outlineVariant = Color(0xFF3A3E48)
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
        outlineVariant = Color(0xFFDCD8EA)
    )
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
            labelLarge = TextStyle(fontFamily = family, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        )
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface, content = content)
    }
}
