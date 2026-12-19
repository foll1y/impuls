package com.impuls.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.impuls.app.data.AccentTheme

private val SageLight = lightColorScheme(
    primary = Color(0xFF266A54),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB7F0D6),
    onPrimaryContainer = Color(0xFF002117),
    secondary = Color(0xFF4C6358),
    secondaryContainer = Color(0xFFCFE9DC),
    onSecondaryContainer = Color(0xFF0F382B),
    tertiary = Color(0xFF3E6374),
    tertiaryContainer = Color(0xFFD3E5F5),
    onTertiaryContainer = Color(0xFF14354B),
    background = Color(0xFFF4F7F4),
    surface = Color(0xFFF4F7F4),
    surfaceContainerLow = Color(0xFFE9EFEA),
    surfaceContainerHigh = Color(0xFFDCE6DF),
)

private val SageDark = darkColorScheme(
    primary = Color(0xFF8ED6B8),
    onPrimary = Color(0xFF003828),
    primaryContainer = Color(0xFF0B513D),
    onPrimaryContainer = Color(0xFFB7F0D6),
    secondary = Color(0xFFB3CCBE),
    secondaryContainer = Color(0xFF244135),
    onSecondaryContainer = Color(0xFFC5EAD9),
    tertiary = Color(0xFFA7CCE0),
    tertiaryContainer = Color(0xFF233A4A),
    onTertiaryContainer = Color(0xFFC7E2F7),
    background = Color(0xFF101512),
    surface = Color(0xFF101512),
    surfaceContainerLow = Color(0xFF1A211D),
    surfaceContainerHigh = Color(0xFF25312B),
)

private val LavenderLight = lightColorScheme(
    primary = Color(0xFF6750A4),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEADDFF),
    onPrimaryContainer = Color(0xFF21005D),
    secondary = Color(0xFF625B71),
    secondaryContainer = Color(0xFFE8DEF8),
    onSecondaryContainer = Color(0xFF1D192B),
    tertiary = Color(0xFF7D5260),
    tertiaryContainer = Color(0xFFFFD8E4),
    onTertiaryContainer = Color(0xFF31111D),
    background = Color(0xFFF8F5FC),
    surface = Color(0xFFF8F5FC),
    surfaceContainerLow = Color(0xFFEFEAF6),
    surfaceContainerHigh = Color(0xFFE6DEF2),
)

private val LavenderDark = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    onPrimary = Color(0xFF381E72),
    primaryContainer = Color(0xFF4F378B),
    onPrimaryContainer = Color(0xFFEADDFF),
    secondary = Color(0xFFCCC2DC),
    secondaryContainer = Color(0xFF4A4458),
    onSecondaryContainer = Color(0xFFE8DEF8),
    tertiary = Color(0xFFEFB8C8),
    tertiaryContainer = Color(0xFF633B48),
    onTertiaryContainer = Color(0xFFFFD8E4),
    background = Color(0xFF141218),
    surface = Color(0xFF141218),
    surfaceContainerLow = Color(0xFF1F1C26),
    surfaceContainerHigh = Color(0xFF2E293A),
)

private val TerracottaLight = lightColorScheme(
    primary = Color(0xFF9A452A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBD0),
    onPrimaryContainer = Color(0xFF3A0B00),
    secondary = Color(0xFF77574D),
    secondaryContainer = Color(0xFFFFDBD0),
    onSecondaryContainer = Color(0xFF2C150E),
    tertiary = Color(0xFF6B5D2F),
    tertiaryContainer = Color(0xFFF4E2B8),
    onTertiaryContainer = Color(0xFF231B04),
    background = Color(0xFFFBF5F2),
    surface = Color(0xFFFBF5F2),
    surfaceContainerLow = Color(0xFFF4EAE4),
    surfaceContainerHigh = Color(0xFFEFE0D8),
)

private val TerracottaDark = darkColorScheme(
    primary = Color(0xFFFFB59D),
    onPrimary = Color(0xFF5B1A06),
    primaryContainer = Color(0xFF7B2E16),
    onPrimaryContainer = Color(0xFFFFDBD0),
    secondary = Color(0xFFE7BDB1),
    secondaryContainer = Color(0xFF5A3226),
    onSecondaryContainer = Color(0xFFFFDBD0),
    tertiary = Color(0xFFD8C68D),
    tertiaryContainer = Color(0xFF4A3E1F),
    onTertiaryContainer = Color(0xFFF4E2B8),
    background = Color(0xFF181210),
    surface = Color(0xFF181210),
    surfaceContainerLow = Color(0xFF241C19),
    surfaceContainerHigh = Color(0xFF342722),
)

private val OceanLight = lightColorScheme(
    primary = Color(0xFF245FA6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD4E3FF),
    onPrimaryContainer = Color(0xFF001C3B),
    secondary = Color(0xFF545F71),
    secondaryContainer = Color(0xFFD8E3F8),
    onSecondaryContainer = Color(0xFF111C2B),
    tertiary = Color(0xFF3B6652),
    tertiaryContainer = Color(0xFFD7E8DC),
    onTertiaryContainer = Color(0xFF113322),
    background = Color(0xFFF4F7FB),
    surface = Color(0xFFF4F7FB),
    surfaceContainerLow = Color(0xFFE8EFF8),
    surfaceContainerHigh = Color(0xFFDCE6F4),
)

private val OceanDark = darkColorScheme(
    primary = Color(0xFFA5C8FF),
    onPrimary = Color(0xFF00315E),
    primaryContainer = Color(0xFF004785),
    onPrimaryContainer = Color(0xFFD4E3FF),
    secondary = Color(0xFFBCC7DC),
    secondaryContainer = Color(0xFF233D5E),
    onSecondaryContainer = Color(0xFFD4E3FF),
    tertiary = Color(0xFFA1D1BA),
    tertiaryContainer = Color(0xFF223D2E),
    onTertiaryContainer = Color(0xFFD7E8DC),
    background = Color(0xFF10141A),
    surface = Color(0xFF10141A),
    surfaceContainerLow = Color(0xFF1A2029),
    surfaceContainerHigh = Color(0xFF253040),
)

private fun ColorScheme.asAmoledBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0E0E0E),
    surfaceContainer = Color(0xFF121212),
    surfaceContainerHigh = Color(0xFF1A1A1A),
    surfaceContainerHighest = Color(0xFF222222),
)

fun AccentTheme.previewSwatchColor(): Color = when (this) {
    AccentTheme.DYNAMIC -> Color(0xFF4285F4)
    AccentTheme.SAGE -> Color(0xFF266A54)
    AccentTheme.LAVENDER -> Color(0xFF6750A4)
    AccentTheme.TERRACOTTA -> Color(0xFF9A452A)
    AccentTheme.OCEAN -> Color(0xFF245FA6)
}

@Composable
fun ImpulsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoledDark: Boolean = false,
    accentTheme: AccentTheme = AccentTheme.DYNAMIC,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val baseScheme = when (accentTheme) {
        AccentTheme.DYNAMIC -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (darkTheme) SageDark else SageLight
            }
        }
        AccentTheme.SAGE -> if (darkTheme) SageDark else SageLight
        AccentTheme.LAVENDER -> if (darkTheme) LavenderDark else LavenderLight
        AccentTheme.TERRACOTTA -> if (darkTheme) TerracottaDark else TerracottaLight
        AccentTheme.OCEAN -> if (darkTheme) OceanDark else OceanLight
    }

    val finalScheme = if (darkTheme && amoledDark) baseScheme.asAmoledBlack() else baseScheme

    MaterialTheme(
        colorScheme = finalScheme,
        typography = Typography,
        content = content,
    )
}
