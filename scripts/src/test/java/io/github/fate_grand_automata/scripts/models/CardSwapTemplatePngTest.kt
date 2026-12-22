package io.github.fate_grand_automata.scripts.models

import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CardSwapTemplatePngTest {
    // Synthetic header only; native PNG decoding is separately required after this cheap size gate.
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
    fun `accepts only bounded eight bit RGBA icon dimensions`() {
        assertTrue(CardSwapTemplatePng.isAllowed(header(8, 8)))
        assertTrue(CardSwapTemplatePng.isAllowed(header(136, 120)))
        for (bad in listOf(header(7, 8), header(137, 120), header(136, 121), header(-1, 8), header(8, 0))) {
            assertFalse(CardSwapTemplatePng.isAllowed(bad))
        }
        assertFalse(CardSwapTemplatePng.isAllowed(header(8, 8, color = 2)))
        assertFalse(CardSwapTemplatePng.isAllowed(header(8, 8, depth = 16)))
    }

    @Test
    fun `rejects oversized unrecognised and short content before native decode`() {
        assertFalse(CardSwapTemplatePng.isAllowed(ByteArray(CardSwapTemplatePng.MAX_BYTES + 1)))
        assertFalse(CardSwapTemplatePng.isAllowed(ByteArray(33)))
        assertFalse(CardSwapTemplatePng.isAllowed(header(8, 8).copyOf(16)))
    }
}
