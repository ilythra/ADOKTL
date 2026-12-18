package com.adoktl.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

enum class ThemePreset(val id: String, val seedColor: Color) {
    OCEAN("ocean", Color(0xFF116682)),
    SAKURA("sakura", Color(0xFF984061)),
    FOREST("forest", Color(0xFF146C43)),
    AMBER("amber", Color(0xFF8C5000)),
    SLATE("slate", Color(0xFF4B5C6B));

    companion object {
        fun fromId(id: String?): ThemePreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: OCEAN
    }
}

fun presetColorScheme(preset: ThemePreset, darkTheme: Boolean): ColorScheme = when (preset) {
    ThemePreset.OCEAN -> if (darkTheme) OceanDark else OceanLight
    ThemePreset.SAKURA -> if (darkTheme) SakuraDark else SakuraLight
    ThemePreset.FOREST -> if (darkTheme) ForestDark else ForestLight
    ThemePreset.AMBER -> if (darkTheme) AmberDark else AmberLight
    ThemePreset.SLATE -> if (darkTheme) SlateDark else SlateLight
}

private val OceanLight = lightColorScheme(
    primary = Color(0xFF116682),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFBDE9FF),
    onPrimaryContainer = Color(0xFF004D64),
    secondary = Color(0xFF4D616C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD0E6F2),
    onSecondaryContainer = Color(0xFF354A53),
    tertiary = Color(0xFF5D5B7D),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE3DFFF),
    onTertiaryContainer = Color(0xFF454364),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    background = Color(0xFFF6FAFD),
    onBackground = Color(0xFF171C1F),
    surface = Color(0xFFF6FAFD),
    onSurface = Color(0xFF171C1F),
    surfaceVariant = Color(0xFFDCE4E9),
    onSurfaceVariant = Color(0xFF40484C),
    outline = Color(0xFF70787D),
    outlineVariant = Color(0xFFC0C8CD),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F4F8),
    surfaceContainer = Color(0xFFEAEEF2),
    surfaceContainerHigh = Color(0xFFE4E9EC),
    surfaceContainerHighest = Color(0xFFDFE3E7),
    surfaceBright = Color(0xFFF6FAFD),
    surfaceDim = Color(0xFFD6DBDE)
)

private val OceanDark = darkColorScheme(
    primary = Color(0xFF8BD0EF),
    onPrimary = Color(0xFF003546),
    primaryContainer = Color(0xFF004D64),
    onPrimaryContainer = Color(0xFFBDE9FF),
    secondary = Color(0xFFB4CAD6),
    onSecondary = Color(0xFF1F333C),
    secondaryContainer = Color(0xFF354A53),
    onSecondaryContainer = Color(0xFFD0E6F2),
    tertiary = Color(0xFFC6C2EA),
    onTertiary = Color(0xFF2E2D4D),
    tertiaryContainer = Color(0xFF454364),
    onTertiaryContainer = Color(0xFFE3DFFF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0F1417),
    onBackground = Color(0xFFDFE3E7),
    surface = Color(0xFF0F1417),
    onSurface = Color(0xFFDFE3E7),
    surfaceVariant = Color(0xFF40484C),
    onSurfaceVariant = Color(0xFFC0C8CD),
    outline = Color(0xFF8A9297),
    outlineVariant = Color(0xFF40484C),
    surfaceContainerLowest = Color(0xFF0A0F11),
    surfaceContainerLow = Color(0xFF171C1F),
    surfaceContainer = Color(0xFF1B2023),
    surfaceContainerHigh = Color(0xFF262B2D),
    surfaceContainerHighest = Color(0xFF303538),
    surfaceBright = Color(0xFF353A3D),
    surfaceDim = Color(0xFF0F1417)
)

private val SakuraLight = lightColorScheme(
    primary = Color(0xFF8F4863),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9E3),
    onPrimaryContainer = Color(0xFF3B0720),
    secondary = Color(0xFF74565F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFD9E3),
    onSecondaryContainer = Color(0xFF2B151D),
    tertiary = Color(0xFF7C5635),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCC0),
    onTertiaryContainer = Color(0xFF2E1500),
    background = Color(0xFFFFF8F8),
    onBackground = Color(0xFF22191C),
    surface = Color(0xFFFFF8F8),
    onSurface = Color(0xFF22191C),
    surfaceVariant = Color(0xFFF2DDE2),
    onSurfaceVariant = Color(0xFF514347),
    outline = Color(0xFF837377),
    outlineVariant = Color(0xFFD5C2C6),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF0F2),
    surfaceContainer = Color(0xFFFAEAED),
    surfaceContainerHigh = Color(0xFFF4E4E7),
    surfaceContainerHighest = Color(0xFFEEE0E3)
)

private val SakuraDark = darkColorScheme(
    primary = Color(0xFFFFB0C9),
    onPrimary = Color(0xFF571B34),
    primaryContainer = Color(0xFF72314B),
    onPrimaryContainer = Color(0xFFFFD9E3),
    secondary = Color(0xFFE2BDC7),
    onSecondary = Color(0xFF422931),
    secondaryContainer = Color(0xFF5A3F48),
    onSecondaryContainer = Color(0xFFFFD9E3),
    tertiary = Color(0xFFEFBD94),
    onTertiary = Color(0xFF48290B),
    tertiaryContainer = Color(0xFF613F20),
    onTertiaryContainer = Color(0xFFFFDCC0),
    background = Color(0xFF191114),
    onBackground = Color(0xFFEFDFE2),
    surface = Color(0xFF191114),
    onSurface = Color(0xFFEFDFE2),
    surfaceVariant = Color(0xFF514347),
    onSurfaceVariant = Color(0xFFD5C2C6),
    outline = Color(0xFF9E8C90),
    outlineVariant = Color(0xFF514347),
    surfaceContainerLowest = Color(0xFF130C0E),
    surfaceContainerLow = Color(0xFF22191C),
    surfaceContainer = Color(0xFF261D20),
    surfaceContainerHigh = Color(0xFF31272A),
    surfaceContainerHighest = Color(0xFF3C3235)
)

private val ForestLight = lightColorScheme(
    primary = Color(0xFF226A4C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFAAF2CB),
    onPrimaryContainer = Color(0xFF002113),
    secondary = Color(0xFF4D6357),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCFE9D9),
    onSecondaryContainer = Color(0xFF092016),
    tertiary = Color(0xFF3D6473),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC1E9FB),
    onTertiaryContainer = Color(0xFF001F29),
    background = Color(0xFFF5FBF5),
    onBackground = Color(0xFF171D19),
    surface = Color(0xFFF5FBF5),
    onSurface = Color(0xFF171D19),
    surfaceVariant = Color(0xFFDCE5DD),
    onSurfaceVariant = Color(0xFF404943),
    outline = Color(0xFF707973),
    outlineVariant = Color(0xFFC0C9C1),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF5EF),
    surfaceContainer = Color(0xFFEAEFEA),
    surfaceContainerHigh = Color(0xFFE4EAE4),
    surfaceContainerHighest = Color(0xFFDEE4DE)
)

private val ForestDark = darkColorScheme(
    primary = Color(0xFF8FD5B0),
    onPrimary = Color(0xFF003824),
    primaryContainer = Color(0xFF005236),
    onPrimaryContainer = Color(0xFFAAF2CB),
    secondary = Color(0xFFB3CCBD),
    onSecondary = Color(0xFF1F352A),
    secondaryContainer = Color(0xFF354B40),
    onSecondaryContainer = Color(0xFFCFE9D9),
    tertiary = Color(0xFFA5CCDE),
    onTertiary = Color(0xFF073543),
    tertiaryContainer = Color(0xFF244C5A),
    onTertiaryContainer = Color(0xFFC1E9FB),
    background = Color(0xFF0F1511),
    onBackground = Color(0xFFDEE4DE),
    surface = Color(0xFF0F1511),
    onSurface = Color(0xFFDEE4DE),
    surfaceVariant = Color(0xFF404943),
    onSurfaceVariant = Color(0xFFC0C9C1),
    outline = Color(0xFF8A938C),
    outlineVariant = Color(0xFF404943),
    surfaceContainerLowest = Color(0xFF0A0F0C),
    surfaceContainerLow = Color(0xFF171D19),
    surfaceContainer = Color(0xFF1B211D),
    surfaceContainerHigh = Color(0xFF262B27),
    surfaceContainerHighest = Color(0xFF303632)
)

private val AmberLight = lightColorScheme(
    primary = Color(0xFF865219),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDCC0),
    onPrimaryContainer = Color(0xFF2D1600),
    secondary = Color(0xFF725A42),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFEDDBF),
    onSecondaryContainer = Color(0xFF291806),
    tertiary = Color(0xFF56633B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD9E9B6),
    onTertiaryContainer = Color(0xFF141F01),
    background = Color(0xFFFFF8F4),
    onBackground = Color(0xFF211A14),
    surface = Color(0xFFFFF8F4),
    onSurface = Color(0xFF211A14),
    surfaceVariant = Color(0xFFF2DFD1),
    onSurfaceVariant = Color(0xFF50453A),
    outline = Color(0xFF837569),
    outlineVariant = Color(0xFFD5C3B6),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF1E8),
    surfaceContainer = Color(0xFFFAECE2),
    surfaceContainerHigh = Color(0xFFF4E6DC),
    surfaceContainerHighest = Color(0xFFEEE0D7)
)

private val AmberDark = darkColorScheme(
    primary = Color(0xFFFEB876),
    onPrimary = Color(0xFF4B2800),
    primaryContainer = Color(0xFF6B3B01),
    onPrimaryContainer = Color(0xFFFFDCC0),
    secondary = Color(0xFFE0C1A4),
    onSecondary = Color(0xFF402C18),
    secondaryContainer = Color(0xFF58422C),
    onSecondaryContainer = Color(0xFFFEDDBF),
    tertiary = Color(0xFFBDCD9C),
    onTertiary = Color(0xFF283412),
    tertiaryContainer = Color(0xFF3E4B26),
    onTertiaryContainer = Color(0xFFD9E9B6),
    background = Color(0xFF19120C),
    onBackground = Color(0xFFEEE0D7),
    surface = Color(0xFF19120C),
    onSurface = Color(0xFFEEE0D7),
    surfaceVariant = Color(0xFF50453A),
    onSurfaceVariant = Color(0xFFD5C3B6),
    outline = Color(0xFF9D8E82),
    outlineVariant = Color(0xFF50453A),
    surfaceContainerLowest = Color(0xFF130D07),
    surfaceContainerLow = Color(0xFF211A14),
    surfaceContainer = Color(0xFF261E18),
    surfaceContainerHigh = Color(0xFF312822),
    surfaceContainerHighest = Color(0xFF3C332C)
)

private val SlateLight = lightColorScheme(
    primary = Color(0xFF4B5F71),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCFE4FA),
    onPrimaryContainer = Color(0xFF061C2C),
    secondary = Color(0xFF545F69),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD8E4EF),
    onSecondaryContainer = Color(0xFF111C25),
    tertiary = Color(0xFF685975),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFEEDCFE),
    onTertiaryContainer = Color(0xFF23172F),
    background = Color(0xFFF8F9FC),
    onBackground = Color(0xFF191C20),
    surface = Color(0xFFF8F9FC),
    onSurface = Color(0xFF191C20),
    surfaceVariant = Color(0xFFDFE3EA),
    onSurfaceVariant = Color(0xFF43474E),
    outline = Color(0xFF73777F),
    outlineVariant = Color(0xFFC3C7CF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F3F7),
    surfaceContainer = Color(0xFFECEEF2),
    surfaceContainerHigh = Color(0xFFE6E8EC),
    surfaceContainerHighest = Color(0xFFE0E2E6)
)

private val SlateDark = darkColorScheme(
    primary = Color(0xFFB3C8DD),
    onPrimary = Color(0xFF1D3142),
    primaryContainer = Color(0xFF344859),
    onPrimaryContainer = Color(0xFFCFE4FA),
    secondary = Color(0xFFBCC8D3),
    onSecondary = Color(0xFF26313A),
    secondaryContainer = Color(0xFF3D4851),
    onSecondaryContainer = Color(0xFFD8E4EF),
    tertiary = Color(0xFFD2C0E1),
    onTertiary = Color(0xFF382B45),
    tertiaryContainer = Color(0xFF50425C),
    onTertiaryContainer = Color(0xFFEEDCFE),
    background = Color(0xFF111417),
    onBackground = Color(0xFFE1E2E6),
    surface = Color(0xFF111417),
    onSurface = Color(0xFFE1E2E6),
    surfaceVariant = Color(0xFF43474E),
    onSurfaceVariant = Color(0xFFC3C7CF),
    outline = Color(0xFF8D9199),
    outlineVariant = Color(0xFF43474E),
    surfaceContainerLowest = Color(0xFF0C0E12),
    surfaceContainerLow = Color(0xFF191C20),
    surfaceContainer = Color(0xFF1D2024),
    surfaceContainerHigh = Color(0xFF282A2E),
    surfaceContainerHighest = Color(0xFF323539)
)

// NLE Timeline & Status semantic accents
val TimelineLaneFlow = Color(0xFF4FC3F7)
val TimelineLaneCamera = Color(0xFFFFB74D)
val TimelineLaneTrack = Color(0xFF81C784)
val TimelineLaneFx = Color(0xFFCE93D8)
val TimelinePlayhead = Color(0xFFFF5252)
val FpsGoodColor = Color(0xFF69F0AE)
val FpsWarnColor = Color(0xFFFFD54F)
val FpsLowColor = Color(0xFFFF8A80)
