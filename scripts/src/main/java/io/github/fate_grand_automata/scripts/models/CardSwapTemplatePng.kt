package io.github.fate_grand_automata.scripts.models

/**
 * Cheap pre-decode bounds for a user-selected 720p RGBA icon. The search region is
 * 136 x 120 in the matching coordinate space. The native decoder additionally checks the PNG.
 */
object CardSwapTemplatePng {
    const val MAX_BYTES = 512 * 1024
    private val signature = byteArrayOf(
        0x89.toByte(),
        0x50,
        0x4e,
        0x47,
        0x0d,
        0x0a,
        0x1a,
        0x0a,
    )

    private fun ByteArray.uintAt(index: Int): Long {
        var result = 0L
        repeat(4) { result = (result shl 8) or (this[index + it].toLong() and 255L) }
        return result
    }

    fun isAllowed(bytes: ByteArray): Boolean {
        if (bytes.size !in 33..MAX_BYTES || !bytes.copyOfRange(0, 8).contentEquals(signature)) return false
        if (bytes.uintAt(8) != 13L || bytes.copyOfRange(12, 16).decodeToString() != "IHDR") return false
        val width = bytes.uintAt(16)
        val height = bytes.uintAt(20)
        return width in 8L..136L && height in 8L..120L &&
            bytes[24].toInt() == 8 && bytes[25].toInt() == 6 &&
            bytes[26].toInt() == 0 && bytes[27].toInt() == 0 &&
            bytes[28].toInt() in 0..1
    }
}
