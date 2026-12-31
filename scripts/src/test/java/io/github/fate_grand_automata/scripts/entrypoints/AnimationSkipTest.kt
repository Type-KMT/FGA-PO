package io.github.fate_grand_automata.scripts.entrypoints

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnimationSkipTest {
    private val events = mutableListOf<Long>()
    private var pending = false
    private var accepted = true
    private fun controller(enabled: Boolean = true) = AnimationSkip(enabled) { events += it.inWholeMilliseconds }
    private val tap = {
        events += 0L
        accepted
    }
    private val skip = controller()
    private fun frame(fade: Fade?, refresh: () -> Fade? = { fade }) = skip.poll(fade, { pending }, refresh, tap)

    @Test
    fun normalServerKeepsDefaultCadence() {
        val regular = controller(false)
        regular.startQuest(true)
        regular.enterBattle()
        assertTrue(regular.inBattle)
        assertFalse(regular.scanning)
        for (fade in Fade.entries) assertFalse(regular.poll(fade, { false }, { fade }, tap))
        assertTrue(events.isEmpty())
    }

    @Test
    fun onlyConsistentInteriorSamplesQualify() {
        fun detect(vararg samples: Int) = skip.detect(samples.toList(), { it <= 55 }, { it >= 200 })
        skip.startQuest(false)
        assertNull(detect(255, 255, 255))
        assertEquals(Fade.BLACK, detect(0, 10, 55))
        skip.enterBattle()
        assertNull(detect(0, 0, 150))
        assertNull(detect(255, 0, 255))
        assertEquals(Fade.WHITE, detect(200, 255, 255))
    }

    @Test
    fun initialAndRepeatEachSpendOneStartPair() {
        for (repeat in listOf(false, true)) {
            events.clear()
            skip.startQuest(repeat)
            frame(Fade.BLACK)
            frame(null)
            frame(Fade.BLACK)
            assertFalse(skip.scanning)
            assertEquals((if (repeat) listOf(2000L) else emptyList()) + listOf(120L, 0L, 60L, 0L), events)
        }
    }

    @Test
    fun waveAndNpUseDifferentLeadTimesAndNoFastPollingAfterTap() {
        skip.enterBattle()
        frame(Fade.BLACK)
        assertFalse(frame(Fade.BLACK))
        assertFalse(frame(null))
        frame(Fade.WHITE)
        skip.enterBattle()
        frame(Fade.WHITE)
        assertFalse(frame(Fade.WHITE))
        assertEquals(listOf(120L, 0L, 60L, 0L, 50L, 0L, 60L, 0L), events)
    }

    @Test
    fun transformationBlocksBothFadesUntilNextTurn() {
        skip.enterBattle()
        pending = true
        assertFalse(frame(Fade.WHITE))
        assertFalse(frame(Fade.BLACK))
        assertFalse(frame(null))
        frame(Fade.WHITE)
        pending = false
        frame(Fade.WHITE)
        assertTrue(events.isEmpty())
        skip.enterBattle()
        frame(Fade.WHITE)
        assertEquals(listOf(50L, 0L, 60L, 0L), events)
    }

    @Test
    fun withdrawAndStoryInterruptCancelEligibility() {
        skip.enterBattle()
        skip.leaveBattle()
        frame(Fade.WHITE)
        frame(Fade.BLACK)
        assertFalse(skip.inBattle)
        skip.startQuest(false)
        skip.interrupt()
        frame(Fade.BLACK)
        assertTrue(events.isEmpty())
    }

    @Test
    fun changedScreenCancelsFirstOrSecondStroke() {
        skip.enterBattle()
        frame(Fade.WHITE) { null }
        skip.enterBattle()
        var first = true
        frame(Fade.BLACK) { if (first) Fade.BLACK.also { first = false } else null }
        assertEquals(listOf(50L, 120L, 0L, 60L), events)
    }

    @Test
    fun failedDispatchAndNewTransformationCancelFollowUp() {
        skip.enterBattle()
        accepted = false
        frame(Fade.BLACK)
        accepted = true
        skip.enterBattle()
        frame(Fade.WHITE) {
            pending = events.last() == 60L
            Fade.WHITE
        }
        assertEquals(listOf(120L, 0L, 50L, 0L, 60L), events)
    }

    @Test
    fun interruptedFlashRearmsEvenWithoutAnIdleCycle() {
        skip.enterBattle()
        frame(Fade.WHITE) { null }
        frame(Fade.WHITE)
        // Historical ID retained: one missing frame no longer proves the flash ended.
        assertEquals(listOf(50L), events)
    }

    @Test
    fun interruptedSecondStrokeRearmsSameColour() {
        skip.enterBattle()
        frame(Fade.BLACK) { if (events.last() == 60L) null else Fade.BLACK }
        frame(Fade.BLACK)
        // In particular, a missing second frame cannot yield three strokes on one effect.
        assertEquals(listOf(120L, 0L, 60L), events)
    }
}
