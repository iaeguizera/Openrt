package app.openrt.nativeapp.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

internal object Palette {
    val Charcoal = Color(0xFF1E1E1C)
    val Sand = Color(0xFFD8CBB3)
    val Electric = Color(0xFF2F6BFF)
    val BabyBlue = Color(0xFF8EC5FF)

    // Blocos de código
    val CodeBg = Color(0xFF161615)
    val CodeHeader = Color(0xFF2A2A27)
    val CodeBorder = Color(0xFF3A3A35)
    val CodeMuted = Sand
}

internal val LightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF2459E0),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Palette.BabyBlue,
    onPrimaryContainer = Palette.Charcoal,
    inversePrimary = Palette.BabyBlue,
    secondary = Color(0xFF55524A),
    onSecondary = Palette.Sand,
    secondaryContainer = Color(0xFFD9E9FF),
    onSecondaryContainer = Palette.Charcoal,
    tertiary = Color(0xFF24578A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD6E8FF),
    onTertiaryContainer = Palette.Charcoal,
    background = Color(0xFFF1ECE1),
    onBackground = Palette.Charcoal,
    surface = Color(0xFFFBF9F4),
    onSurface = Palette.Charcoal,
    surfaceVariant = Color(0xFFE6DDCB),
    onSurfaceVariant = Color(0xFF55524A),
    surfaceTint = Palette.Charcoal,
    inverseSurface = Palette.Charcoal,
    inverseOnSurface = Palette.Sand,
    outline = Color(0xFF857D6D),
    outlineVariant = Color(0xFFD8CBB3),
    error = Color(0xFFA33A2A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF5D8CE),
    onErrorContainer = Color(0xFF4A140C),
    surfaceBright = Color(0xFFFDFAF5),
    surfaceDim = Color(0xFFD8CBB3),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEAE3D4),
    surfaceContainer = Color(0xFFE6DDCB),
    surfaceContainerHigh = Color(0xFFF1ECE1),
    surfaceContainerHighest = Color(0xFFD8CBB3)
)

internal val DarkColors: ColorScheme = darkColorScheme(
    primary = Palette.BabyBlue,
    onPrimary = Palette.Charcoal,
    primaryContainer = Color(0xFF203A70),
    onPrimaryContainer = Color(0xFFECE6D8),
    inversePrimary = Color(0xFF24578A),
    secondary = Palette.BabyBlue,
    onSecondary = Palette.Charcoal,
    secondaryContainer = Color(0xFF253B55),
    onSecondaryContainer = Color(0xFFD6E8FF),
    tertiary = Palette.BabyBlue,
    onTertiary = Palette.Charcoal,
    tertiaryContainer = Color(0xFF253B55),
    onTertiaryContainer = Color(0xFFD6E8FF),
    background = Color(0xFF1E1E1C),
    onBackground = Color(0xFFECE6D8),
    surface = Color(0xFF282826),
    onSurface = Color(0xFFECE6D8),
    surfaceVariant = Color(0xFF30302D),
    onSurfaceVariant = Color(0xFFB9B1A0),
    surfaceTint = Palette.BabyBlue,
    inverseSurface = Palette.Sand,
    inverseOnSurface = Palette.Charcoal,
    outline = Color(0xFF7A756A),
    outlineVariant = Color(0xFF3A3A36),
    error = Color(0xFFFFB4A5),
    onError = Color(0xFF5A1A0E),
    errorContainer = Color(0xFF6B2A1C),
    onErrorContainer = Color(0xFFFFDAD2),
    surfaceBright = Color(0xFF3A3A36),
    surfaceDim = Color(0xFF141413),
    surfaceContainerLowest = Color(0xFF111110),
    surfaceContainerLow = Color(0xFF181817),
    surfaceContainer = Color(0xFF252523),
    surfaceContainerHigh = Color(0xFF30302D),
    surfaceContainerHighest = Color(0xFF3A3A36)
)

internal fun openrtColorScheme(dark: Boolean, dynamicColor: Boolean, context: Context): ColorScheme {
    val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    return when {
        dynamicColor && supportsDynamic && dark -> dynamicDarkColorScheme(context)
        dynamicColor && supportsDynamic && !dark -> dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
}
