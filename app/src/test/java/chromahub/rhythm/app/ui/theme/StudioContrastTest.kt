package chromahub.rhythm.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class StudioContrastTest {
    @Test fun defaultPalettesKeepReadableTextInBothModes() {
        for (dark in listOf(false, true)) {
            val c = studioColorScheme(dark)
            val pairs = listOf(
                "body" to (c.onSurface to c.surface),
                "card body" to (c.onSurface to c.surfaceContainer),
                "metadata" to (c.onSurfaceVariant to c.surfaceContainer),
                "active title" to (c.primary to c.surface),
                "primary action" to (c.onPrimary to c.primary),
                "selected item" to (c.onPrimaryContainer to c.primaryContainer),
                "error" to (c.error to c.surface)
            )
            for ((name, colors) in pairs) {
                val ratio = contrast(colors.first, colors.second)
                assertTrue("$name in dark=$dark has contrast $ratio", ratio >= 4.5f)
            }
        }
    }
    private fun contrast(a: Color, b: Color): Float =
        (max(a.luminance(), b.luminance()) + 0.05f) / (min(a.luminance(), b.luminance()) + 0.05f)
}
