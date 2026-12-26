package io.github.fate_grand_automata.ui.runner

import io.github.fate_grand_automata.scripts.enums.ScriptModeEnum
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CompletedRunsVisibilityTest {
    @Test
    fun battleRunCountDisappearsWhileOverlayIsHiddenAndReturnsAfterward() {
        val state = ScriptRunnerUIState.Running
        val script = ScriptModeEnum.Battle

        assertTrue(state.shouldShowCompletedRuns(script, hidePlayButton = false))
        assertFalse(state.shouldShowCompletedRuns(script, hidePlayButton = true))
        assertTrue(state.shouldShowCompletedRuns(script, hidePlayButton = false))
    }

    @Test
    fun completedRunCountIsNeverShownForOtherModes() {
        for (mode in ScriptModeEnum.entries.filter { it != ScriptModeEnum.Battle }) {
            assertFalse(ScriptRunnerUIState.Running.shouldShowCompletedRuns(mode, hidePlayButton = false))
            assertFalse(ScriptRunnerUIState.Running.shouldShowCompletedRuns(mode, hidePlayButton = true))
        }
    }

    @Test
    fun completedRunCountIsNeverShownWhenIdleOrPaused() {
        val states = listOf(
            ScriptRunnerUIState.Idle,
            ScriptRunnerUIState.Paused(null),
            ScriptRunnerUIState.Paused(IllegalStateException("test")),
        )

        for (state in states) {
            for (mode in ScriptModeEnum.entries) {
                assertFalse(state.shouldShowCompletedRuns(mode, hidePlayButton = false))
                assertFalse(state.shouldShowCompletedRuns(mode, hidePlayButton = true))
            }
        }
    }
}
