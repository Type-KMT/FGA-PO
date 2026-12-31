package io.github.fate_grand_automata.prefs

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BattleConfigImportInputTest {
    private val legacy = """{"autoskill_name":"同じ名前","autoskill_cmd":"a2b3,#,d1"}"""
    private val poCommand = "a24^1!qb,#,&1qab,#,&1bqa"

    @Test
    fun `legacy and personal settings are read in order before a single save`() {
        val po = BattleConfigFile.encode(
            mapOf(
                "autoskill_name" to "同じ名前",
                "autoskill_cmd" to poCommand,
                "autoskill_party" to "-1",
                "shuffle_cards_wave" to 3,
                "use_servant_priority" to true,
                "support_pref_servant_list" to setOf("Support A", "Support B"),
                "future_string" to "true",
            ),
        )
        val opened = mutableListOf<Int>()
        val closed = mutableListOf<Int>()
        var saves = 0
        BattleConfigImport.run(
            listOf(legacy, po).withIndex().toList(),
            { (index, json) ->
                opened.add(index)
                object : ByteArrayInputStream(json.toByteArray()) {
                    override fun close() {
                        closed.add(index)
                        super.close()
                    }
                }
            },
        ) { records ->
            saves++
            assertEquals(listOf(0, 1), opened)
            assertEquals(setOf(0, 1), closed.toSet())
            assertEquals(listOf("同じ名前", "同じ名前"), records.map { it["autoskill_name"] })
            assertEquals("a2b3,#,d1", records[0]["autoskill_cmd"])
            val exported = BattleConfigFile.decode(BattleConfigFile.encode(records[1]))
            assertEquals(poCommand, exported["autoskill_cmd"])
            assertEquals("-1", exported["autoskill_party"])
            assertEquals(3, exported["shuffle_cards_wave"])
            assertEquals(true, exported["use_servant_priority"])
            assertEquals(setOf("Support A", "Support B"), (exported["support_pref_servant_list"] as List<*>).toSet())
            assertEquals("true", exported["future_string"])
        }
        assertEquals(1, saves)
    }

    @Test
    fun `picker cancellation opens and saves nothing`() {
        BattleConfigImport.run(emptyList<Int>(), { error("Opened after cancellation") }) {
            error("Saved after cancellation")
        }
    }

    @Test
    fun `unreadable URI or interrupted stream after a valid file does not save the batch`() {
        val interrupted = object : InputStream() {
            override fun read(): Int = throw IOException("Read interrupted")
        }
        listOf<() -> InputStream?>({ null }, { throw SecurityException("No grant") }, { interrupted }).forEach { bad ->
            var saved = false
            assertFails {
                BattleConfigImport.run(listOf(true, false), { if (it) legacy.byteInputStream() else bad() }) {
                    saved = true
                }
            }
            assertFalse(saved)
        }
    }

    @Test
    fun `empty malformed nonobject or unsupported-shaped config does not save earlier files`() {
        for (invalid in listOf("", "{", "[]", "{}", """{"autoskill_name":"bad","extra":{"unused":1}}""")) {
            var saved = false
            assertFails { BattleConfigImport.run(listOf(legacy, invalid), { it.byteInputStream() }) { saved = true } }
            assertFalse(saved)
        }
    }

    @Test
    fun `storage failure is not reported as successful decoding and import`() {
        var attempted = false
        assertFails {
            BattleConfigImport.run(listOf(legacy), { it.byteInputStream() }) {
                attempted = true
                throw IOException("No storage")
            }
        }
        assertTrue(attempted)
    }

    @Test
    fun `valid UTF-8 BOM is accepted but a damaged UTF-8 sequence is not replaced silently`() {
        var imported = false
        BattleConfigImport.run(listOf("\uFEFF$legacy"), { it.byteInputStream() }) {
            assertEquals("同じ名前", it.single()["autoskill_name"])
            imported = true
        }
        assertTrue(imported)
        val damaged = """{"autoskill_name":"""".toByteArray() + byteArrayOf(0xc3.toByte(), 0x28) + "\"}".toByteArray()
        var saved = false
        assertFails { BattleConfigImport.run(listOf(damaged), { it.inputStream() }) { saved = true } }
        assertFalse(saved)
    }

    @Test
    fun `complete valid JSON files observe exact per-file batch-byte and file-count boundaries`() {
        val json = """{"autoskill_name":"QA"}"""
        val mib = 1_048_576
        val each = json.padEnd(mib)
        fun accepted(files: List<String>): Boolean {
            var saves = 0
            val result = runCatching {
                BattleConfigImport.run(files, { it.byteInputStream() }) { parsed ->
                    assertEquals(files.size, parsed.size)
                    saves++
                }
            }
            if (result.isFailure) assertEquals(0, saves)
            return result.isSuccess && saves == 1
        }
        assertTrue(accepted(listOf(each)))
        assertFalse(accepted(listOf(each + " ")))
        assertTrue(accepted(List(8) { each }))
        assertFalse(accepted(List(7) { each } + each.dropLast(json.length - 1) + json))
        assertTrue(accepted(List(256) { json }))
        assertFalse(accepted(List(257) { json }))
    }
}
