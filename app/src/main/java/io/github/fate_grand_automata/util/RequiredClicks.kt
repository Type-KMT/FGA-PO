package io.github.fate_grand_automata.util

import io.github.lib_automata.ExitManager

/** Only raised before OS submission or contact start; never retry an unconfirmed dispatch. */
internal class DeferredRequiredClick : Exception()

/** One wait per batch. Once a contact starts, it must be allowed to finish. */
internal inline fun repeatRequiredClicks(
    times: Int,
    exit: ExitManager,
    afterBatch: () -> Unit,
    submit: (beforeSend: () -> Unit) -> Unit,
) {
    repeat(times) {
        while (true) {
            // Only the script thread may block across a pause. Recheck admission without
            // blocking at actual delivery, after a Main-queue wait or the Shizuku start delay.
            exit.checkExitRequested()
            val epoch = exit.pauseEpoch
            try {
                submit {
                    exit.throwIfStopped()
                    if (!exit.mayTapNow || exit.pauseEpoch != epoch) {
                        exit.throwIfStopped()
                        throw DeferredRequiredClick()
                    }
                }
                break
            } catch (_: DeferredRequiredClick) {
                // The callback above has not allowed submission. Wait for resume on the
                // script thread, then prepare this same required click, not an input retry.
            }
        }
    }
    afterBatch()
}
