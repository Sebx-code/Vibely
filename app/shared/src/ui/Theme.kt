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

object TinderColors {
    val Primary = Color(0xFFB92C49)
    val Like = Color(0xFF168562)
    val Pass = Color(0xFFE5415D)
    val SuperLike = Color(0xFF187CCB)
}

@Composable
fun TinderTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) darkColorScheme(
        primary = Color(0xFFFF647C),
        onPrimary = Color(0xFF321019),
        primaryContainer = Color(0xFF38292E),
        onPrimaryContainer = Color(0xFFF4DDE3),
        secondary = Color(0xFFB1B8C3),
        onSecondary = Color(0xFF1C1E24),
        secondaryContainer = Color(0xFF292C34),
        onSecondaryContainer = Color(0xFFF5F6F8),
        tertiary = Color(0xFFB1B8C3),
        tertiaryContainer = Color(0xFF292C34),
        surfaceContainerLowest = Color(0xFF111216),
        surfaceContainerLow = Color(0xFF1C1E24),
        surfaceContainer = Color(0xFF1C1E24),
        surfaceContainerHigh = Color(0xFF292C34),
        surfaceContainerHighest = Color(0xFF33363E),
        background = Color(0xFF111216),
        surface = Color(0xFF1C1E24),
        surfaceVariant = Color(0xFF292C34),
        onSurface = Color(0xFFF5F6F8),
        onSurfaceVariant = Color(0xFFB1B8C3),
        outlineVariant = Color(0xFF3A3E48)
    )
    else lightColorScheme(
        primary = Color(0xFFB92C49),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFE9EE),
        onPrimaryContainer = Color(0xFF49222C),
        secondary = Color(0xFF62635E),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFF0EFEB),
        onSecondaryContainer = Color(0xFF242522),
        tertiary = Color(0xFF62635E),
        tertiaryContainer = Color(0xFFF0EFEB),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFFAF9F6),
        surfaceContainer = Color(0xFFF0EFEB),
        surfaceContainerHigh = Color(0xFFEAE9E5),
        surfaceContainerHighest = Color(0xFFE3E3DE),
        background = Color(0xFFFAF9F6),
        surface = Color.White,
        surfaceVariant = Color(0xFFF0EFEB),
        onSurface = Color(0xFF242522),
        onSurfaceVariant = Color(0xFF62635E),
        outlineVariant = Color(0xFFDDDED8)
    )
    MaterialTheme(
        colorScheme = colors,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(10.dp), large = RoundedCornerShape(12.dp),
            extraLarge = RoundedCornerShape(16.dp)
        ),
        typography = Typography(
            headlineLarge = TextStyle(fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold),
            headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
            titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
            titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
            bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
            bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
            labelLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        )
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface, content = content)
    }
}
