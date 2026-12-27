package io.github.fate_grand_automata.ui.main

import kotlin.test.Test
import kotlin.test.assertEquals

class OverlayServiceRequestTest {
    private fun calls(start: Boolean, running: Boolean): List<String> = buildList {
        dispatchOverlayServiceRequest(
            start = start,
            running = running,
            beginStart = { add("start setup") },
            cancelPendingStart = { add("cancel pending start") },
            stop = { add("stop") },
        )
    }

    @Test
    fun explicitStopSkipsEveryStartRequirement() {
        assertEquals(listOf("cancel pending start", "stop"), calls(start = false, running = true))
    }

    @Test
    fun stopFromStaleLabelCancelsPendingStartWithoutRestarting() {
        assertEquals(listOf("cancel pending start"), calls(start = false, running = false))
    }

    @Test
    fun staleStartAndPermissionContinuationsDoNotStop() {
        assertEquals(emptyList(), calls(start = true, running = true))
    }

    @Test
    fun startWhileStoppedUsesNormalSetup() {
        assertEquals(listOf("start setup"), calls(start = true, running = false))
    }
}
