package io.github.fate_grand_automata.scripts.models

import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NpFormTemplatePngTest {
    private fun header(width: Int, height: Int, color: Int = 6, depth: Int = 8): ByteArray =
        ByteBuffer.allocate(33).apply {
            put(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a))
            putInt(13)
            put("IHDR".encodeToByteArray())
            putInt(width)
            putInt(height)
            put(depth.toByte())
            put(color.toByte())
        }.array()

    @Test
    fun `only allows exact portrait geometry before native decode`() {
        for (color in listOf(0, 2, 6)) assertTrue(NpFormTemplatePng.isAllowed(header(20, 40, color)))
        for (invalid in listOf(
            header(19, 40),
            header(20, 41),
            header(40, 20),
            header(20, 40, 3),
            header(20, 40, depth = 16),
        )) {
            assertFalse(NpFormTemplatePng.isAllowed(invalid))
        }
        assertFalse(NpFormTemplatePng.isAllowed(ByteArray(NpFormTemplatePng.MAX_BYTES + 1)))
        assertFalse(NpFormTemplatePng.isAllowed(ByteArray(16)))
    }
}
