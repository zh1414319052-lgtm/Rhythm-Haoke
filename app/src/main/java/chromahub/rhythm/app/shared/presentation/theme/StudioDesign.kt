/* SPDX-License-Identifier: GPL-3.0-or-later */
package chromahub.rhythm.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Mirrors the editable JSON projects in design/studio. Custom/Monet palettes stay selectable. */
object StudioDesign {
    val pageInset = 20.dp
    val coverRadius = 20.dp
    val cardRadius = 20.dp
    val iconTarget = 48.dp
    const val feedbackMillis = 180
    const val navigationMillis = 280
    const val sheetMillis = 320
}

fun studioColorScheme(dark: Boolean): ColorScheme = if (dark) darkColorScheme(
    primary = Color(0xFFBCE5C6), onPrimary = Color(0xFF13281A),
    primaryContainer = Color(0xFF263C2D), onPrimaryContainer = Color(0xFFD9F2DE),
    secondary = Color(0xFFB9CEC0), onSecondary = Color(0xFF203529),
    secondaryContainer = Color(0xFF26342D), onSecondaryContainer = Color(0xFFDCE7DE),
    tertiary = Color(0xFFC7D9BC), onTertiary = Color(0xFF25341F),
    tertiaryContainer = Color(0xFF33472C), onTertiaryContainer = Color(0xFFE0EDD7),
    background = Color(0xFF111817), onBackground = Color(0xFFEDF3ED),
    surface = Color(0xFF111817), onSurface = Color(0xFFEDF3ED),
    surfaceVariant = Color(0xFF2C3933), onSurfaceVariant = Color(0xFFA5B2AA),
    surfaceContainerLowest = Color(0xFF111817), surfaceContainerLow = Color(0xFF18201D),
    surfaceContainer = Color(0xFF1C2522), surfaceContainerHigh = Color(0xFF26342D),
    surfaceContainerHighest = Color(0xFF304038), surfaceBright = Color(0xFF35443B),
    surfaceDim = Color(0xFF111817), outline = Color(0xFF7F9185), outlineVariant = Color(0xFF2C3933),
    inverseSurface = Color(0xFFE5ECE4), inverseOnSurface = Color(0xFF1D2A21),
    inversePrimary = Color(0xFF285F3D), surfaceTint = Color(0xFFBCE5C6),
    error = Color(0xFFFFB4AB), onError = Color(0xFF5C1711),
    errorContainer = Color(0xFF6A2820), onErrorContainer = Color(0xFFFFDAD5)
) else lightColorScheme(
    primary = Color(0xFF285F3D), onPrimary = Color.White,
    primaryContainer = Color(0xFFD5EBD9), onPrimaryContainer = Color(0xFF183D25),
    secondary = Color(0xFF526357), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3EBE1), onSecondaryContainer = Color(0xFF263D2B),
    tertiary = Color(0xFF586C4B), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCE9CE), onTertiaryContainer = Color(0xFF263B1D),
    background = Color(0xFFF4F7F2), onBackground = Color(0xFF17251D),
    surface = Color(0xFFF4F7F2), onSurface = Color(0xFF17251D),
    surfaceVariant = Color(0xFFE3EBE1), onSurfaceVariant = Color(0xFF526357),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF4F7F2),
    surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFEAF0E7),
    surfaceContainerHighest = Color(0xFFE3EBE1), surfaceBright = Color.White,
    surfaceDim = Color(0xFFDAE3D8), outline = Color(0xFF6C7C70), outlineVariant = Color(0xFFD2DCD2),
    inverseSurface = Color(0xFF26342D), inverseOnSurface = Color(0xFFEDF3ED),
    inversePrimary = Color(0xFFBCE5C6), surfaceTint = Color(0xFF285F3D),
    error = Color(0xFFA32B23), onError = Color.White,
    errorContainer = Color(0xFFFFDAD5), onErrorContainer = Color(0xFF410800)
)
