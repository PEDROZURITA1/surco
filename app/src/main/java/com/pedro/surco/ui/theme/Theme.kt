package com.pedro.surco.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pedro.surco.R
import com.pedro.surco.SurcoApp

/**
 * Estado del tema. Los colores son propiedades con getter para que toda la interfaz
 * cambie a negro puro (AMOLED) sin tener que pasar los colores por parámetro.
 */
private var amoledActive by mutableStateOf(false)

val Bg: Color get() = if (amoledActive) Color(0xFF000000) else Color(0xFF08090B)
val Surface1: Color get() = if (amoledActive) Color(0xFF0B0B0D) else Color(0xFF111317)
val Surface2: Color get() = if (amoledActive) Color(0xFF121214) else Color(0xFF171A1F)
val Surface3: Color get() = if (amoledActive) Color(0xFF1C1C20) else Color(0xFF20242B)
val Surface4: Color get() = if (amoledActive) Color(0xFF29292E) else Color(0xFF2B3038)
val Outline: Color get() = if (amoledActive) Color(0xFF232327) else Color(0xFF272B33)
val Copper = Color(0xFFE8A15D)
val CopperBright = Color(0xFFF4BE8B)
val CopperDeep = Color(0xFFB9773C)
val OnCopper = Color(0xFF1D1308)
val TextPrimary = Color(0xFFF2EEE8)
val TextSecondary = Color(0xFFA7A39D)
val TextMuted = Color(0xFF74716C)
val Sage = Color(0xFF9CCFC3)
val Danger = Color(0xFFE5736B)

val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

val SpaceGrotesk = FontFamily(
    Font(R.font.spacegrotesk_medium, FontWeight.Medium),
    Font(R.font.spacegrotesk_semibold, FontWeight.SemiBold),
    Font(R.font.spacegrotesk_bold, FontWeight.Bold),
)

private fun surcoColorScheme(amoled: Boolean) = darkColorScheme(
    primary = Copper,
    onPrimary = OnCopper,
    primaryContainer = CopperDeep,
    onPrimaryContainer = OnCopper,
    secondary = Sage,
    onSecondary = Color(0xFF0E1F1B),
    tertiary = CopperBright,
    onTertiary = OnCopper,
    background = if (amoled) Color.Black else Color(0xFF08090B),
    onBackground = TextPrimary,
    surface = if (amoled) Color(0xFF0B0B0D) else Color(0xFF111317),
    onSurface = TextPrimary,
    surfaceVariant = if (amoled) Color(0xFF121214) else Color(0xFF171A1F),
    onSurfaceVariant = TextSecondary,
    outline = if (amoled) Color(0xFF232327) else Color(0xFF272B33),
    outlineVariant = if (amoled) Color(0xFF232327) else Color(0xFF272B33),
    error = Danger,
    onError = Color(0xFF2A0B08),
    scrim = Color(0xCC000000),
    surfaceContainerLowest = if (amoled) Color.Black else Color(0xFF08090B),
    surfaceContainerLow = if (amoled) Color(0xFF0B0B0D) else Color(0xFF111317),
    surfaceContainer = if (amoled) Color(0xFF121214) else Color(0xFF171A1F),
    surfaceContainerHigh = if (amoled) Color(0xFF1C1C20) else Color(0xFF20242B),
    surfaceContainerHighest = if (amoled) Color(0xFF29292E) else Color(0xFF2B3038),
)

private val SurcoTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 48.sp,
        letterSpacing = (-1.2).sp,
    ),
    displayMedium = TextStyle(
        fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 40.sp,
        letterSpacing = (-0.8).sp,
    ),
    displaySmall = TextStyle(
        fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 34.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 31.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 27.sp,
        letterSpacing = (-0.2).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 24.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 23.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, lineHeight = 14.sp,
        letterSpacing = 0.8.sp,
    ),
)

private val SurcoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun SurcoTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as? SurcoApp
    val amoled = if (app != null) app.settingsStore.settings.collectAsState().value.amoled else false
    amoledActive = amoled
    val scheme = remember(amoled) { surcoColorScheme(amoled) }
    MaterialTheme(
        colorScheme = scheme,
        typography = SurcoTypography,
        shapes = SurcoShapes,
        content = content,
    )
}
