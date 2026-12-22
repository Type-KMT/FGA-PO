package io.github.fate_grand_automata.util

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import io.github.fate_grand_automata.imaging.DroidCvPattern
import io.github.fate_grand_automata.scripts.models.CardSwapTemplatePng
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

/** Local, explicitly selected template, not a packaged game asset or part of app backup. */
object LocalCardSwapTemplate {
    private fun file(context: Context) = AtomicFile(File(context.noBackupFilesDir, "po_jp_card_swap.png"))

    private fun InputStream.readTemplate(): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            require(count > 0 && out.size() + count <= CardSwapTemplatePng.MAX_BYTES)
            out.write(buffer, 0, count)
        }
        return out.toByteArray().also { require(CardSwapTemplatePng.isAllowed(it)) }
    }

    @Synchronized
    fun read(context: Context): ByteArray? = runCatching {
        file(context).openRead().use { it.readTemplate() }
    }.getOrNull()

    @Synchronized
    fun import(context: Context, uri: Uri) {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT)
        val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { it.readTemplate() }
        // Check PNG decoding and mask quality before replacing an existing valid template.
        DroidCvPattern.maskedCardSwapTemplate(bytes, isColor = false).use {}
        val target = file(context)
        val stream = target.startWrite()
        try {
            stream.write(bytes)
            target.finishWrite(stream)
        } catch (error: Exception) {
            target.failWrite(stream)
            throw error
        }
        check(read(context)?.contentEquals(bytes) == true)
    }

    @Synchronized
    fun remove(context: Context): Boolean {
        val target = file(context)
        target.delete()
        return target.isActuallyAbsent()
    }
}

/** AtomicFile.openRead() returning null can also mean a malformed/unreadable file. */
internal fun AtomicFile.isActuallyAbsent(): Boolean {
    val base = baseFile
    return listOf(base, File(base.path + ".bak"), File(base.path + ".new")).none { it.exists() }
}
