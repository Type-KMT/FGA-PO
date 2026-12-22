package io.github.fate_grand_automata.util

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import io.github.fate_grand_automata.imaging.DroidCvPattern
import io.github.fate_grand_automata.scripts.models.NpFormTemplatePng
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.lib_automata.Pattern
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/** Each owner gets a private, atomic pair; incomplete uploads never replace a prior valid pair. */
object LocalNpFormTemplates {
    private const val FORMAT = 1

    private fun file(context: Context, owner: TeamSlot): AtomicFile {
        require(owner in TeamSlot.list)
        return AtomicFile(File(context.noBackupFilesDir, "po_np_form_${owner.position}.pair"))
    }

    /** Called on the user's explicit file selection, not holding a persistent URI grant. */
    fun select(context: Context, uri: Uri): ByteArray {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT)
        val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(count > 0 && out.size() + count <= NpFormTemplatePng.MAX_BYTES)
                out.write(buffer, 0, count)
            }
            out.toByteArray()
        }
        DroidCvPattern.npFormTemplate(bytes).use {}
        return bytes
    }

    @Synchronized
    private fun read(context: Context, owner: TeamSlot): Pair<ByteArray, ByteArray>? = runCatching {
        DataInputStream(file(context, owner).openRead()).use { input ->
            require(input.readInt() == FORMAT)
            fun next(): ByteArray {
                val length = input.readInt()
                require(length in 33..NpFormTemplatePng.MAX_BYTES)
                return ByteArray(length).also { input.readFully(it) }
                    .also { require(NpFormTemplatePng.isAllowed(it)) }
            }
            val before = next()
            val after = next()
            require(input.read() == -1 && !before.contentEquals(after))
            before to after
        }
    }.getOrNull()

    fun hasPair(context: Context, owner: TeamSlot): Boolean = read(context, owner) != null

    @Synchronized
    fun save(context: Context, owner: TeamSlot, before: ByteArray, after: ByteArray) {
        require(!before.contentEquals(after))
        DroidCvPattern.npFormTemplate(before).use { first ->
            DroidCvPattern.npFormTemplate(after).use { second ->
                DroidCvPattern.validateNpFormPair(first, second)
            }
        }
        val target = file(context, owner)
        val stream = target.startWrite()
        try {
            // finishWrite owns/closes the file before committing the replacement.
            val output = DataOutputStream(stream)
            output.writeInt(FORMAT)
            output.writeInt(before.size)
            output.write(before)
            output.writeInt(after.size)
            output.write(after)
            output.flush()
            target.finishWrite(stream)
        } catch (error: Exception) {
            target.failWrite(stream)
            throw error
        }
        val saved = read(context, owner)
        check(saved != null && saved.first.contentEquals(before) && saved.second.contentEquals(after))
    }

    fun load(context: Context, owner: TeamSlot): Pair<Pattern, Pattern>? {
        val bytes = read(context, owner) ?: return null
        val first = runCatching { DroidCvPattern.npFormTemplate(bytes.first) }.getOrNull() ?: return null
        var second: DroidCvPattern? = null
        return try {
            val alternate = DroidCvPattern.npFormTemplate(bytes.second)
            second = alternate
            DroidCvPattern.validateNpFormPair(first, alternate)
            first to alternate
        } catch (_: Exception) {
            first.close()
            second?.close()
            null
        }
    }

    @Synchronized
    fun remove(context: Context, owner: TeamSlot): Boolean {
        val target = file(context, owner)
        target.delete()
        return target.isActuallyAbsent()
    }
}
