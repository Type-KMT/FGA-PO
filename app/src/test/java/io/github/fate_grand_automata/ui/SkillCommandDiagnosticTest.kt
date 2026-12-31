package io.github.fate_grand_automata.ui

import io.github.fate_grand_automata.R
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotNull

class SkillCommandDiagnosticTest {
    @Test
    fun explicitParserReasonsGetSpecificLocalizedResourceIds() {
        for ((command, expected) in listOf(
            "4&1qab,a" to R.string.fga_po_skill_error_strict_mixed,
            "4^1!qb4" to R.string.fga_po_skill_error_transform_terminal,
            "4a4^1!qb" to R.string.fga_po_skill_error_transform_single,
            "n24^1!qb" to R.string.fga_po_skill_error_qb_first,
            "n34" to R.string.fga_po_skill_error_cards_before_np,
            "&1qa" to R.string.fga_po_strict_syntax_help,
            "4a~1qab" to R.string.fga_po_skill_error_servant_color_terminal,
            "~1qab1abq" to R.string.fga_po_skill_error_duplicate_priority,
        )) {
            val e = assertFails { AutoSkillCommand.parse(command) }
            val diagnostic = skillCommandDiagnostic(e.cause ?: e)
            assertEquals(expected, diagnostic.reason, command)
            assertNotNull(diagnostic.detail, command)
        }
    }

    @Test
    fun implementationDependentParseErrorsUseGenericReasonButKeepDiagnostic() {
        for (command in listOf("5^7", "5^", "?")) {
            val e = assertFails { AutoSkillCommand.parse(command) }
            val cause = e.cause ?: e
            val diagnostic = skillCommandDiagnostic(cause)
            assertEquals(R.string.fga_po_skill_error_syntax, diagnostic.reason, command)
            assertEquals(cause.message?.takeIf { it.isNotBlank() } ?: cause.javaClass.simpleName, diagnostic.detail)
        }
        val unspecified = skillCommandDiagnostic(null)
        assertEquals(R.string.fga_po_skill_error_syntax, unspecified.reason)
        assertEquals(null, unspecified.detail)
    }
}
