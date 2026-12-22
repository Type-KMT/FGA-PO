package io.github.fate_grand_automata.scripts.models

/** Header gate for a 20 x 40 crop from the 720p command/servant portrait pipeline. */
object NpFormTemplatePng {
    const val MAX_BYTES = 64 * 1024
    private val signature = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)

    private fun ByteArray.intAt(index: Int): Int {
        var result = 0
        repeat(4) { result = (result shl 8) or (this[index + it].toInt() and 255) }
        return result
    }

    fun isAllowed(bytes: ByteArray): Boolean {
        if (bytes.size !in 33..MAX_BYTES || !bytes.copyOfRange(0, 8).contentEquals(signature)) return false
        if (bytes.intAt(8) != 13 || bytes.copyOfRange(12, 16).decodeToString() != "IHDR") return false
        return bytes.intAt(16) == 20 && bytes.intAt(20) == 40 &&
            bytes[24].toInt() == 8 && bytes[25].toInt() in listOf(0, 2, 6) &&
            bytes[26].toInt() == 0 && bytes[27].toInt() == 0 && bytes[28].toInt() in 0..1
    }
}
