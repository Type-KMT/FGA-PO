package io.github.fate_grand_automata.ui.skill_maker

import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import kotlin.test.Test
import kotlin.test.assertEquals

class SkillTargetPersistenceTest {
    @Test
    fun editorPreservesLegacyAndExplicitNpTargets() {
        fun parse(text: String) = AutoSkillCommand.parse(text)[0, 0].single() as AutoSkillAction.ServantSkill

        val legacy = listOf("e1", "e2", "e3", "b7", "b8", "aK", "aU", "a[Ch3A]")
        val explicit = listOf("e[Np3A]", "e[Np3B]", "e[Np3C]", "e([Np3A]2)")
        for (text in legacy + explicit) {
            val original = parse(text)
            val saved = SkillMakerEntry.Action(original).toString()
            assertEquals(text, saved)
            assertEquals(original.targets, parse(saved).targets)
        }
    }
}
