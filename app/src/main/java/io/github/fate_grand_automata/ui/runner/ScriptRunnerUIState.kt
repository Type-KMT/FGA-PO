package io.github.fate_grand_automata.ui.runner

import io.github.fate_grand_automata.scripts.enums.ScriptModeEnum

sealed class ScriptRunnerUIState {
    object Running : ScriptRunnerUIState()
    class Paused(val pausedStatus: Exception?) : ScriptRunnerUIState()
    object Idle : ScriptRunnerUIState()
}

internal fun ScriptRunnerUIState.shouldShowCompletedRuns(script: ScriptModeEnum, hidePlayButton: Boolean): Boolean =
    this == ScriptRunnerUIState.Running && script == ScriptModeEnum.Battle && !hidePlayButton
