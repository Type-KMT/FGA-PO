package io.github.fate_grand_automata.ui

import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.ui.skill_maker.SkillMakerEntry
import kotlin.test.Test
import kotlin.test.assertEquals

class AokoNpCommandEditorTest {
    @Test
    fun graphicalCommandHistoryPreservesTheFollowUpOnSaveAndCopy() {
        for (text in listOf("4^1!qb", "6^2!qb", "4^1", "&1qab")) {
            val parsed = AutoSkillCommand.parse(text)[0, 0].single() as AutoSkillAction.Atk
            val roundTrip = SkillMakerEntry.Action(parsed).toString()
            assertEquals(text, roundTrip)
            assertEquals(parsed, AutoSkillCommand.parse(roundTrip)[0, 0].single())
        }
    }
}
