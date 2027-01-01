package io.github.fate_grand_automata.prefs

import android.content.SharedPreferences
import io.github.fate_grand_automata.prefs.core.PrefMaker
import io.github.fate_grand_automata.prefs.core.masterSkillDelay
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals

class MasterSkillDelayTest {
    @Test
    fun existingServantDelayDoesNotOverrideMasterDelay() {
        val values = mutableMapOf("skill_delay" to 800)
        val store = Proxy.newProxyInstance(
            javaClass.classLoader,
            arrayOf(SharedPreferences::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getInt" -> values[args[0]] ?: args[1]
                else -> error(method.name)
            }
        } as SharedPreferences

        fun read() = PrefMaker(store).masterSkillDelay().get()
        assertEquals(1500, read())
        for (delay in listOf(300, 3000)) {
            values["master_skill_delay"] = delay
            assertEquals(delay, read())
            assertEquals(800, values["skill_delay"])
        }
    }
}
