package com.onthecrow.wallper.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/*
 * Wallper's own colours, for when the system's aren't used: Material You switched off in the settings, or Android
 * before 12. They are what Android 17 made of a Wallper wallpaper (seed #35A09B, the Expressive style) with secondary
 * and tertiary of their own. The primary, the neutrals, the surfaces and error are the system's. Its secondary and
 * tertiary were sand and gold, a hue far from the teal; these sit next to it on the colour wheel, at HCT hue 215
 * (steel blue, chroma 22, 16 in the dark) and 265 (periwinkle, chroma 36, 32 in the dark) against the primary's 192,
 * at the tones the system gave its secondary roles (light: 40, 98, container 92, 36; dark: 80, 27, container 15, 67;
 * fixed 92, 87, 28, 40 and 94, 89, 30, 42).
 *
 * In the light theme primary, secondary and tertiary themselves are brighter than the system's: tone 48, not 40
 * (primary #00807B, not #006B67). That is as bright as they go with 4.5:1 for the text on them (onPrimary and the
 * others) and for them as text on the background; the menu's raised groups (surfaceContainerHigh) get 3.9:1.
 */

internal val LightWallperColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF00807B),
    onPrimary = Color(0xFFE1FFFC),
    primaryContainer = Color(0xFF69F1EA),
    onPrimaryContainer = Color(0xFF005855),
    inversePrimary = Color(0xFF76FDF6),
    secondary = Color(0xFF537881),
    onSecondary = Color(0xFFF0FBFF),
    secondaryContainer = Color(0xFFC7EFF9),
    onSecondaryContainer = Color(0xFF355A63),
    tertiary = Color(0xFF5772A6),
    onTertiary = Color(0xFFF9F9FF),
    tertiaryContainer = Color(0xFFE0E8FF),
    onTertiaryContainer = Color(0xFF395487),
    background = Color(0xFFE7FEFF),
    onBackground = Color(0xFF00393C),
    surface = Color(0xFFE7FEFF),
    onSurface = Color(0xFF00393C),
    surfaceVariant = Color(0xFFB0EDF1),
    onSurfaceVariant = Color(0xFF2A686C),
    surfaceTint = Color(0xFF00807B),
    inverseSurface = Color(0xFF001112),
    inverseOnSurface = Color(0xFF84A2A5),
    error = Color(0xFFAC3434),
    onError = Color(0xFFFFF7F6),
    errorContainer = Color(0xFFF56965),
    onErrorContainer = Color(0xFF65000B),
    outline = Color(0xFF488488),
    outlineVariant = Color(0xFF80BCC0),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFE7FEFF),
    surfaceContainer = Color(0xFFC8F6F9),
    surfaceContainerHigh = Color(0xFFBCF2F5),
    surfaceContainerHighest = Color(0xFFB0EDF1),
    surfaceContainerLow = Color(0xFFD4FBFD),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFA1E6EB),
    primaryFixed = Color(0xFF69F1EA),
    primaryFixedDim = Color(0xFF59E3DC),
    onPrimaryFixed = Color(0xFF004441),
    onPrimaryFixedVariant = Color(0xFF00635F),
    secondaryFixed = Color(0xFFC7EFF9),
    secondaryFixedDim = Color(0xFFB9E1EB),
    onSecondaryFixed = Color(0xFF214750),
    onSecondaryFixedVariant = Color(0xFF3F646D),
    tertiaryFixed = Color(0xFFE0E8FF),
    tertiaryFixedDim = Color(0xFFCADAFF),
    onTertiaryFixed = Color(0xFF254273),
    onTertiaryFixedVariant = Color(0xFF435E91),
)

internal val DarkWallperColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFB0FFFA),
    onPrimary = Color(0xFF006562),
    primaryContainer = Color(0xFF9CF1EC),
    onPrimaryContainer = Color(0xFF005C59),
    inversePrimary = Color(0xFF006B67),
    secondary = Color(0xFFB2CBD2),
    onSecondary = Color(0xFF2C4349),
    secondaryContainer = Color(0xFF11292E),
    onSecondaryContainer = Color(0xFF8FA7AE),
    tertiary = Color(0xFFB0C7F8),
    onTertiary = Color(0xFF284069),
    tertiaryContainer = Color(0xFF09254D),
    onTertiaryContainer = Color(0xFF8DA3D3),
    background = Color(0xFF001112),
    onBackground = Color(0xFFC2EDF0),
    surface = Color(0xFF001112),
    onSurface = Color(0xFFC2EDF0),
    surfaceVariant = Color(0xFF002B2D),
    onSurfaceVariant = Color(0xFF89B2B5),
    surfaceTint = Color(0xFFB0FFFA),
    inverseSurface = Color(0xFFE7FEFF),
    inverseOnSurface = Color(0xFF44595A),
    error = Color(0xFFFF716C),
    onError = Color(0xFF490006),
    errorContainer = Color(0xFF8A1A1E),
    onErrorContainer = Color(0xFFFF9993),
    outline = Color(0xFF537C7F),
    outlineVariant = Color(0xFF254E51),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF003235),
    surfaceContainer = Color(0xFF001D1F),
    surfaceContainerHigh = Color(0xFF002426),
    surfaceContainerHighest = Color(0xFF002B2D),
    surfaceContainerLow = Color(0xFF001718),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceDim = Color(0xFF001112),
    primaryFixed = Color(0xFF97ECE6),
    primaryFixedDim = Color(0xFF89DDD8),
    onPrimaryFixed = Color(0xFF004441),
    onPrimaryFixedVariant = Color(0xFF00635F),
    secondaryFixed = Color(0xFFD9F2F9),
    secondaryFixedDim = Color(0xFFCBE4EB),
    onSecondaryFixed = Color(0xFF334A50),
    onSecondaryFixedVariant = Color(0xFF4F676D),
    tertiaryFixed = Color(0xFFE8EDFF),
    tertiaryFixedDim = Color(0xFFD3E0FF),
    onTertiaryFixed = Color(0xFF2F4671),
    onTertiaryFixedVariant = Color(0xFF4D638F),
)
