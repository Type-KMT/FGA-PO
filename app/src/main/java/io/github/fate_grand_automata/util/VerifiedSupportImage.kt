package io.github.fate_grand_automata.util

import java.io.InputStream
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.MessageDigest

/** Only a complete, read-back-verified staging document is eligible to be published. */
internal fun copyAndVerifySupportImage(
    openAsset: () -> InputStream,
    openTarget: () -> OutputStream,
    readTarget: () -> InputStream,
) {
    val source = MessageDigest.getInstance("SHA-256")
    val count = DigestInputStream(openAsset(), source).use { input ->
        openTarget().use { output -> input.copyTo(output) }
    }
    check(count > 0) { "Empty support image" }
    val actual = MessageDigest.getInstance("SHA-256")
    DigestInputStream(readTarget(), actual).use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (input.read(buffer) != -1) {
            // DigestInputStream updates the hash from bytes actually returned by the provider.
        }
    }
    check(MessageDigest.isEqual(source.digest(), actual.digest())) { "Support image read-back did not match" }
}
