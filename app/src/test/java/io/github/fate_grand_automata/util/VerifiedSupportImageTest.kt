package io.github.fate_grand_automata.util

import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith

class VerifiedSupportImageTest {
    @Test
    fun verifiesTheClosedDestinationRatherThanTheBytesSentToTheProvider() {
        val image = ByteArray(30217) { it.toByte() }
        val stored = ByteArrayOutputStream()
        copyAndVerifySupportImage({ image.inputStream() }, { stored }, { stored.toByteArray().inputStream() })
        assertContentEquals(image, stored.toByteArray())
        assertFailsWith<IllegalStateException> {
            copyAndVerifySupportImage(
                { image.inputStream() },
                { ByteArrayOutputStream() },
                { image.copyOf(100).inputStream() },
            )
        }
        assertFailsWith<IllegalStateException> {
            copyAndVerifySupportImage(
                { image.inputStream() },
                { ByteArrayOutputStream() },
                { image.copyOf().also { it[1]++ }.inputStream() },
            )
        }
    }

    @Test
    fun neverPublishesEmptyAssetOrUnreadableDestination() {
        assertFailsWith<IllegalStateException> {
            copyAndVerifySupportImage(
                { ByteArray(0).inputStream() },
                { ByteArrayOutputStream() },
                { error("Should not read an empty candidate") },
            )
        }
        assertFailsWith<IllegalArgumentException> {
            copyAndVerifySupportImage(
                { byteArrayOf(1).inputStream() },
                { ByteArrayOutputStream() },
                { throw IllegalArgumentException("Provider no longer available") },
            )
        }
    }
}
