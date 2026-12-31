package io.github.fate_grand_automata.prefs

import android.content.SharedPreferences
import io.github.fate_grand_automata.prefs.core.AppThemeMode
import io.github.fate_grand_automata.prefs.core.PrefMaker
import io.github.fate_grand_automata.prefs.core.appThemeMode
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AppThemePreferenceTest {
    /** Only the Android backing store is faked. Exercise the actual PrefMaker and enum serializer. */
    private fun store(values: MutableMap<String, String>): SharedPreferences {
        val editor = Proxy.newProxyInstance(
            javaClass.classLoader,
            arrayOf(SharedPreferences.Editor::class.java),
        ) { self, method, args ->
            when (method.name) {
                "putString" -> self.also { values[args[0] as String] = args[1] as String }
                "apply" -> null
                "commit" -> true
                else -> error("Unexpected editor operation: ${method.name}")
            }
        }
        return Proxy.newProxyInstance(
            javaClass.classLoader,
            arrayOf(SharedPreferences::class.java),
        ) { _, method, args ->
            when (method.name) {
                "contains" -> args[0] in values
                "getString" -> values[args[0]] ?: args[1]
                "edit" -> editor
                else -> error("Unexpected store operation: ${method.name}")
            }
        } as SharedPreferences
    }

    @Test
    fun `existing users default to system and all four persisted choices survive reopening`() {
        val values = mutableMapOf<String, String>()
        fun reopened() = PrefMaker(store(values)).appThemeMode()
        assertEquals(AppThemeMode.System, reopened().get())
        assertTrue(values.isEmpty())

        for (mode in AppThemeMode.entries) {
            reopened().set(mode)
            assertEquals(mapOf("po_app_theme" to mode.name), values)
            assertEquals(mode, reopened().get())
        }

        values["po_app_theme"] = "future-or-unknown"
        assertEquals(AppThemeMode.System, reopened().get())
    }
}
