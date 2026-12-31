package io.github.fate_grand_automata.ui

import android.content.Context
import androidx.annotation.StringRes
import io.github.fate_grand_automata.R

internal data class SkillCommandDiagnostic(@param:StringRes val reason: Int, val detail: String?)

internal fun skillCommandDiagnostic(cause: Throwable?): SkillCommandDiagnostic {
    // Only match stable, explicit parser messages; implementation-dependent exceptions use
    // the generic localized instruction. Preserve the original diagnostic separately.
    val reason = when (cause?.message) {
        "Strict card order cannot be combined with NP or another attack",
        "Strict order cannot be combined with another attack",
        -> R.string.fga_po_skill_error_strict_mixed

        "Expected a terminal transformation marker, for example 4^1 or 4^1!qb",
        "NP transformation must be terminal",
        -> R.string.fga_po_skill_error_transform_terminal

        "NP transformation requires exactly one preceding NP" -> R.string.fga_po_skill_error_transform_single

        "!qb requires the transforming NP first" -> R.string.fga_po_skill_error_qb_first

        "Only 0, 1 or 2 cards can be used before NP" -> R.string.fga_po_skill_error_cards_before_np

        "Servant color priority must follow the final attack" -> R.string.fga_po_skill_error_servant_color_terminal

        "Duplicate servant color priority" -> R.string.fga_po_skill_error_duplicate_priority

        "Expected &qab or &1qab (party slot 1-6, three Q/A/B colors)" -> R.string.fga_po_strict_syntax_help

        else -> R.string.fga_po_skill_error_syntax
    }
    return SkillCommandDiagnostic(reason, cause?.message?.takeIf { it.isNotBlank() } ?: cause?.javaClass?.simpleName)
}

internal fun skillCommandErrorText(context: Context, cause: Throwable?, command: String? = null): String = buildString {
    val diagnostic = skillCommandDiagnostic(cause)
    val heading = if (command == null) {
        R.string.fga_po_skill_parse_error
    } else {
        R.string.battle_config_cmd_invalid
    }
    val enteredCommand = command.orEmpty()
    append(context.getString(heading, context.getString(diagnostic.reason)))
    if ('&' in enteredCommand && diagnostic.reason != R.string.fga_po_strict_syntax_help) {
        append("\n")
        append(context.getString(R.string.fga_po_strict_syntax_help))
    }
    if ('~' in enteredCommand) {
        append("\n")
        append(context.getString(R.string.fga_po_servant_color_help))
    }
    if ('^' in enteredCommand) {
        append("\n")
        append(context.getString(R.string.fga_po_np_transform_help))
    }
    diagnostic.detail?.let {
        append("\n\n")
        append(context.getString(R.string.fga_po_command_diagnostic_detail))
        append(": ")
        append(it)
    }
}
