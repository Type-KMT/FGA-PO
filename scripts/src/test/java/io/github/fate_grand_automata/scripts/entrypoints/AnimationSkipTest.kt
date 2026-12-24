package io.github.fate_grand_automata.scripts.entrypoints

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AnimationSkipTest {
    private val skip = AnimationSkip(true)

    @Test
    fun questThenWaveThenNp() {
        assertFalse(skip.observe(Fade.BLACK, false, false, false))
        assertFalse(skip.observe(Fade.WHITE, false, true, false))
        assertFalse(skip.observe(Fade.BLACK, false, true, false))
        assertTrue(skip.observe(Fade.BLACK, false, true, false))
        assertFalse(skip.observe(Fade.BLACK, false, true, false))
        assertFalse(skip.observe(null, true, false, false))
        for (fade in Fade.entries) {
            assertFalse(skip.observe(fade, true, false, false))
            assertTrue(skip.observe(fade, true, false, false))
            assertFalse(skip.observe(fade, true, false, false))
        }
    }

    @Test
    fun interruptedFadeAndPendingTransformation() {
        for (fade in Fade.entries) {
            assertFalse(skip.observe(fade, true, false, false))
            assertFalse(skip.observe(null, true, false, false))
            assertFalse(skip.observe(fade, true, false, false))
            assertFalse(skip.observe(fade, true, false, true))
            assertFalse(skip.observe(fade, true, false, false))
        }
    }

    @Test
    fun regularServerNeverDoubleTaps() {
        val regular = AnimationSkip(false)
        for (fade in Fade.entries) {
            repeat(3) {
                assertFalse(regular.observe(fade, false, true, false))
                assertFalse(regular.observe(fade, true, false, false))
            }
        }
    }
}
