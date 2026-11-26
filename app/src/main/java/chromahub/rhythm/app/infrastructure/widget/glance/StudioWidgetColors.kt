/* SPDX-License-Identifier: GPL-3.0-or-later */
package chromahub.rhythm.app.infrastructure.widget.glance
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.glance.LocalContext
import androidx.glance.unit.ColorProvider
import chromahub.rhythm.app.ui.theme.studioColorScheme
/** Same commercial-font-compatible palette used by the application. */
internal object StudioWidgetColors {
    val onPrimary: ColorProvider
        @Composable get() {
            val dark = LocalContext.current.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            return ColorProvider(studioColorScheme(dark).onPrimary)
        }
    val onPrimaryContainer: ColorProvider
        @Composable get() {
            val dark = LocalContext.current.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            return ColorProvider(studioColorScheme(dark).onPrimaryContainer)
        }
    val onSurface: ColorProvider
        @Composable get() {
            val dark = LocalContext.current.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            return ColorProvider(studioColorScheme(dark).onSurface)
        }
    val onSurfaceVariant: ColorProvider
        @Composable get() {
            val dark = LocalContext.current.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            return ColorProvider(studioColorScheme(dark).onSurfaceVariant)
        }
    val onTertiary: ColorProvider
        @Composable get() {
            val dark = LocalContext.current.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            return ColorProvider(studioColorScheme(dark).onTertiary)
        }
    val primary: ColorProvider
        @Composable get() {
            val dark = LocalContext.current.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            return ColorProvider(studioColorScheme(dark).primary)
        }
    val primaryContainer: ColorProvider
        @Composable get() {
            val dark = LocalContext.current.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            return ColorProvider(studioColorScheme(dark).primaryContainer)
        }
    val tertiary: ColorProvider
        @Composable get() {
            val dark = LocalContext.current.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            return ColorProvider(studioColorScheme(dark).tertiary)
        }
    val widgetBackground: ColorProvider
        @Composable get() {
            val dark = LocalContext.current.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            return ColorProvider(studioColorScheme(dark).surfaceContainer)
        }
}
