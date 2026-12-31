package io.github.fate_grand_automata.prefs

import android.content.SharedPreferences
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer

/** The picker returns untrusted content URIs, not filesystem paths. Never use an imported name as a storage ID. */
object BattleConfigImport {
    private const val FILE_LIMIT = 1_048_576
    private const val BATCH_LIMIT = 8 * FILE_LIMIT
    private const val FILE_COUNT_LIMIT = 256

    /** Decode every document before writing any preferences. A picker cancellation is a no-op. */
    fun <T> run(inputs: List<T>, open: (T) -> InputStream?, save: (List<Map<String, Any>>) -> Unit) {
        if (inputs.isEmpty()) return
        require(inputs.size <= FILE_COUNT_LIMIT)
        var remaining = BATCH_LIMIT
        val batch = inputs.map { input ->
            val bytes = (open(input) ?: throw IOException("Document unavailable")).use { stream ->
                val data = ByteArrayOutputStream()
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                val limit = minOf(FILE_LIMIT, remaining)
                while (true) {
                    val n = stream.read(buffer)
                    if (n == -1) break
                    require(n > 0 && n <= limit - data.size())
                    data.write(buffer, 0, n)
                }
                data.toByteArray()
            }
            remaining -= bytes.size
            val text = Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
            BattleConfigFile.decode(text)
        }
        save(batch)
    }

    /** Payloads are written under fresh, unlisted IDs; a single index edit publishes the entire selection. */
    internal fun publish(
        configs: List<Map<String, Any>>,
        index: SharedPreferences,
        indexKey: String,
        newId: () -> String,
        file: (String) -> SharedPreferences,
        validate: (String) -> Unit,
        discard: (String) -> Unit,
    ) {
        if (configs.isEmpty()) return
        val staged = mutableSetOf<String>()
        var retainStaged = false
        try {
            for (values in configs) {
                val id = newId()
                val prefs = file(id)
                check(id !in staged && id !in index.getStringSet(indexKey, emptySet()).orEmpty() && prefs.all.isEmpty())
                staged.add(id)
                check(prefs.edit().also { it.import(values) }.commit())
                // Exercise the very same typed reads and serializers that the UI and battle runner use.
                validate(id)
            }

            synchronized(index) {
                val previous = index.getStringSet(indexKey, null)?.toSet()
                check(previous.orEmpty().none(staged::contains))
                try {
                    check(index.edit().putStringSet(indexKey, previous.orEmpty() + staged).commit())
                } catch (e: Exception) {
                    // A failed Android commit may already have updated the in-memory map.
                    // If rollback itself fails, preserve complete payloads rather than leaving dangling IDs.
                    retainStaged = true
                    val rollback = index.edit()
                    if (previous == null) rollback.remove(indexKey) else rollback.putStringSet(indexKey, previous)
                    if (rollback.commit()) retainStaged = false
                    throw e
                }
            }
        } catch (e: Exception) {
            if (!retainStaged) {
                staged.forEach { id ->
                    try {
                        discard(id)
                    } catch (cleanup: Exception) {
                        e.addSuppressed(cleanup)
                    }
                }
            }
            throw e
        }
    }
}
