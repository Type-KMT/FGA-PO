package io.github.fate_grand_automata.ui

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.graphics.Color
import io.github.fate_grand_automata.prefs.core.AppThemeMode
import io.github.fate_grand_automata.util.nightMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

class AppThemeTest {
    @Test
    fun `system follows the device and explicit choices reuse the upstream palettes`() {
        val light = fgaColorScheme(AppThemeMode.System, false)
        val dark = fgaColorScheme(AppThemeMode.System, true)
        assertEquals(md_theme_light_background, light.background)
        assertEquals(md_theme_dark_background, dark.background)
        assertNotEquals(Color.Black, dark.background)

        for (systemDark in listOf(false, true)) {
            assertSame(light, fgaColorScheme(AppThemeMode.Light, systemDark))
            assertSame(dark, fgaColorScheme(AppThemeMode.Dark, systemDark))
        }
    }

    @Test
    fun `OLED changes surfaces without replacing the dark accents and foregrounds`() {
        val oled = fgaColorScheme(AppThemeMode.Oled, false)
        val dark = fgaColorScheme(AppThemeMode.Dark, false)
        assertSame(oled, fgaColorScheme(AppThemeMode.Oled, true))
        assertEquals(Color.Black, oled.background)
        assertEquals(Color.Black, oled.surface)
        assertEquals(Color(0xFF181818), oled.surfaceVariant)
        assertEquals(Color(0xFF202020), oled.surfaceContainerHigh)
        assertEquals(dark.onSurface, oled.onSurface)
        assertEquals(dark.onSurfaceVariant, oled.onSurfaceVariant)
        assertEquals(dark.primary, oled.primary)
        assertEquals(dark.secondary, oled.secondary)
        assertEquals(dark.tertiary, oled.tertiary)
        assertEquals(dark.error, oled.error)
    }

    @Test
    fun `floating controls retain the upstream dark scheme unless OLED is selected`() {
        val dark = fgaColorScheme(AppThemeMode.Dark, false)
        val oled = fgaColorScheme(AppThemeMode.Oled, false)
        for (mode in AppThemeMode.entries) {
            for (systemDark in listOf(false, true)) {
                assertSame(if (mode == AppThemeMode.Oled) oled else dark, fgaColorScheme(mode, systemDark, true))
            }
        }
    }

    @Test
    fun `native windows use the resource night mode of the selected theme`() {
        assertEquals(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, AppThemeMode.System.nightMode)
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, AppThemeMode.Light.nightMode)
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, AppThemeMode.Dark.nightMode)
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, AppThemeMode.Oled.nightMode)
    }
}
