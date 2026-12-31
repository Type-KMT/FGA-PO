package io.github.fate_grand_automata.prefs

import android.content.SharedPreferences
import io.github.fate_grand_automata.prefs.core.BattleConfigCore
import java.io.IOException
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

class BattleConfigImportPublishTest {
    // Only the SharedPreferences operations used by the import transaction are modelled.
    // As on Android, a failing disk commit can still update the in-process map.
    private class File(val onWrite: () -> Unit = {}) {
        val values = mutableMapOf<String, Any?>()
        var failNextWrite = false
        var throwNextWrite = false

        private inline fun <reified T> proxy(crossinline invoke: (T, String, Array<out Any?>) -> Any?): T =
            Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { proxy, method, args ->
                when (method.name) {
                    "toString" -> T::class.java.simpleName
                    "hashCode" -> System.identityHashCode(proxy)
                    "equals" -> proxy === args[0]
                    else -> invoke(T::class.java.cast(proxy), method.name, args.orEmpty())
                }
            } as T

        val prefs: SharedPreferences = proxy { _, method, args ->
            when (method) {
                "getAll" -> values.toMap()
                "contains" -> args[0] in values
                "getStringSet", "getString", "getBoolean", "getInt" -> values[args[0]] ?: args[1]
                "edit" -> editor()
                else -> error(method)
            }
        }

        private fun editor(): SharedPreferences.Editor {
            val changes = mutableMapOf<String, Any?>()
            var clear = false
            return proxy { editor, method, args ->
                when (method) {
                    "putString", "putInt", "putStringSet", "putBoolean" -> editor.also {
                        changes[args[0] as String] = args[1]
                    }

                    "clear" -> editor.also { clear = true }

                    "remove" -> editor.also { changes[args[0] as String] = null }

                    "commit", "apply" -> {
                        if (clear) values.clear()
                        changes.forEach { (key, value) ->
                            if (value == null) values.remove(key) else values[key] = value
                        }
                        onWrite()
                        if (throwNextWrite) {
                            throwNextWrite = false
                            throw IOException("Commit interrupted")
                        }
                        (!failNextWrite).also { failNextWrite = false }
                    }

                    else -> error(method)
                }
            }
        }
    }

    private class Batch {
        val old = mapOf<String, Any?>("autoskill_name" to "既存", "autoskill_cmd" to "EXISTING")
        val files = mutableMapOf("original" to File().apply { values.putAll(old) })
        val published = mutableListOf<Any?>()
        val index = File { published.add(visibleIds()) }.apply { values["autoskill_list"] = setOf("original") }
        val maps = listOf(
            mapOf<String, Any>("autoskill_name" to "既存", "autoskill_cmd" to "a1b"),
            mapOf<String, Any>("autoskill_name" to "既存", "autoskill_cmd" to "4^1!qb"),
        )

        fun visibleIds(): Any? = index.values["autoskill_list"]

        fun run(
            ids: List<String> = listOf("new-1", "new-2"),
            configs: List<Map<String, Any>> = maps,
            validate: (String) -> Unit = {},
        ) {
            val fresh = ids.iterator()
            BattleConfigImport.publish(
                configs,
                index.prefs,
                "autoskill_list",
                fresh::next,
                { files.getOrPut(it) { File() }.prefs },
                validate,
                { files.remove(it) },
            )
        }

        fun assertOriginalOnly() {
            assertEquals(setOf("original"), visibleIds())
            assertEquals(setOf("original"), files.keys)
            assertEquals(old, files.getValue("original").values)
        }
    }

    @Test
    fun `both new configs keep identical display names without overwriting an existing config`() {
        val batch = Batch()
        val readBack = mutableListOf<Map<String, Any?>>()
        batch.run { key ->
            assertEquals(setOf("original"), batch.visibleIds())
            readBack.add(batch.files.getValue(key).values.toMap())
        }
        assertEquals<List<Map<String, Any?>>>(batch.maps, readBack)
        assertEquals<List<Any?>>(listOf(setOf("original", "new-1", "new-2")), batch.published)
        assertEquals(batch.old, batch.files.getValue("original").values)
    }

    @Test
    fun `validation failure of the second file discards both unlisted staged files`() {
        val batch = Batch()
        assertFails { batch.run { key -> if (key == "new-2") throw ClassCastException("Bad stored value type") } }
        batch.assertOriginalOnly()
    }

    @Test
    fun `an existing or repeated generated id never replaces another file`() {
        for (collision in listOf("original", "new-1")) {
            val batch = Batch()
            assertFails { batch.run(ids = listOf("new-1", collision)) }
            batch.assertOriginalOnly()
        }
    }

    @Test
    fun `an index commit failure leaves the old index and its file intact`() {
        for (interrupt in listOf(false, true)) {
            val batch = Batch()
            if (interrupt) batch.index.throwNextWrite = true else batch.index.failNextWrite = true
            assertFails { batch.run() }
            batch.assertOriginalOnly()
        }
    }

    @Test
    fun `valid old and PO files pass real typed preferences validation and export after reopening`() {
        val batch = Batch()
        val command = "a24^1!qb,#,&1qab,#,&1bqa"
        val legacy = """{"autoskill_name":"周回","autoskill_cmd":"a2b3,#,d1"}"""
        val config = mapOf(
            "autoskill_name" to "周回",
            "autoskill_cmd" to command,
            "autoskill_party" to "-1",
            "shuffle_cards_wave" to 2,
            "use_chain_priority" to true,
            "card_priority" to "WB, WA, WQ, B, A, Q, RB, RA, RQ",
            "chain_priority" to "Mighty,!Buster,Arts,Quick,!Avoid",
            "support_pref_servant_list" to setOf("Example"),
            "unknown_future_key" to "kept",
        )
        BattleConfigImport.run(listOf(legacy, BattleConfigFile.encode(config)), { it.byteInputStream() }) { decoded ->
            batch.run(configs = decoded) { id -> BattleConfigCore.validateImported(id, batch.files.getValue(id).prefs) }
        }
        val persisted = batch.files.getValue("new-2").prefs.all
        assertEquals(config, persisted)
        val reexported = BattleConfigFile.decode(BattleConfigFile.encode(persisted))
        assertEquals(command, reexported["autoskill_cmd"])
        assertEquals("a2b3,#,d1", batch.files.getValue("new-1").prefs.getString("autoskill_cmd", null))
        assertEquals(batch.old, batch.files.getValue("original").values)
    }

    @Test
    fun `wrong concrete list-field types and invalid serialized priorities never reach visible index`() {
        val invalid = listOf(
            mapOf("autoskill_name" to 42),
            mapOf("autoskill_name" to "壊れた設定", "support_pref_servant_list" to "not a set"),
            mapOf("autoskill_name" to "壊れた設定", "card_priority" to "invalid"),
            mapOf("unknown_only" to "not a config"),
        )
        for (bad in invalid) {
            val batch = Batch()
            assertFails {
                batch.run(configs = listOf(batch.maps.first(), bad)) { id ->
                    BattleConfigCore.validateImported(id, batch.files.getValue(id).prefs)
                }
            }
            batch.assertOriginalOnly()
        }
    }

    @Test
    fun `fresh file write failure or unlisted existing file never damages other files`() {
        val failed = Batch()
        failed.files["new-2"] = File().apply { failNextWrite = true }
        assertFails { failed.run() }
        failed.assertOriginalOnly()

        val collision = Batch()
        val orphan = File().apply { values["autoskill_name"] = "unlisted but existing" }
        collision.files["new-2"] = orphan
        assertFails { collision.run() }
        assertEquals(setOf("original"), collision.visibleIds())
        assertEquals(setOf("original", "new-2"), collision.files.keys)
        assertEquals("unlisted but existing", orphan.prefs.getString("autoskill_name", null))
    }
}
