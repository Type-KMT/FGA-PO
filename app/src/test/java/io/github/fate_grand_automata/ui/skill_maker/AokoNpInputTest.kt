package io.github.fate_grand_automata.ui.skill_maker

import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AokoNpInputTest {
    private fun roundTrip(fields: String, before: Int, owner: Int?, qb: Boolean, expected: String) {
        val attack = assertNotNull(makeAtkAction(fields, before, owner, qb))
        assertEquals(expected, SkillMakerEntry.Action(attack).toString())

        val parsed = AutoSkillCommand.parse(expected)[0, 0].single() as AutoSkillAction.Atk
        assertEquals(attack, parsed)
        val usage = parsed.toNPUsage()
        assertEquals(fields.map { it + 3 }, usage.nps.map { it.autoSkillCode })
        assertEquals(owner, usage.npTransformOwner?.position)
        assertEquals(qb, usage.aokoNpQb)
        assertEquals(before, usage.cardsBeforeNP)
        assertNull(usage.strictCards)
        assertNull(usage.servantColors)
    }

    @Test
    fun transformationUsesFieldForNpAndOriginalPartyForTracking() {
        for (field in 1..3) {
            for (owner in 1..6) {
                val token = "${field + 3}^$owner"
                roundTrip("$field", 0, owner, false, token)
                roundTrip("$field", 1, owner, false, "n1$token")
                roundTrip("$field", 2, owner, false, "n2$token")
                roundTrip("$field", 0, owner, true, "$token!qb")
            }
        }
    }

    @Test
    fun ordinaryChainsKeepTheirOrder() {
        val sequences = listOf(
            "1", "2", "3", "12", "13", "21", "23", "31", "32",
            "123", "132", "213", "231", "312", "321",
        )
        for (fields in sequences) {
            for (before in 0..(3 - fields.length)) {
                val prefix = if (before == 0) "" else "n$before"
                roundTrip(fields, before, null, false, prefix + fields.map { it + 3 }.joinToString(""))
            }
        }
        assertEquals(AutoSkillAction.Atk.noOp(), makeAtkAction("", 0))
        assertEquals(AutoSkillAction.Atk.cardsBeforeNP(2), makeAtkAction("", 2))
    }

    @Test
    fun invalidChoicesAreNotSilentlyDowngraded() {
        for (fields in listOf("", "0", "4", "11", "12", "1x")) {
            assertNull(makeAtkAction(fields, 0, 1))
        }
        for (owner in listOf(0, 7)) {
            assertNull(makeAtkAction("1", 0, owner))
        }
        for (before in listOf(1, 2)) {
            assertNull(makeAtkAction("1", before, 1, true))
        }
        assertNull(makeAtkAction("1", 0, null, true))
        assertNull(makeAtkAction("1", -1, 1))
        assertNull(makeAtkAction("1", 3, 1))
        assertNull(makeAtkAction("12", 2))
    }
}
