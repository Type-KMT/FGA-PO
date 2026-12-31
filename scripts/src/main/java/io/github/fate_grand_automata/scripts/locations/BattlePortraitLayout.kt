package io.github.fate_grand_automata.scripts.locations

import io.github.fate_grand_automata.scripts.isWide
import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.fate_grand_automata.scripts.models.Skill
import io.github.fate_grand_automata.scripts.models.skill2
import io.github.fate_grand_automata.scripts.models.skill3
import io.github.lib_automata.Location
import io.github.lib_automata.Region

/** One source of game-relative 1440p coordinates for live tracking and local screenshot import. */
class BattlePortraitLayout(area: Region) {
    private val wide = area.size.isWide()

    val idle = (if (wide) Region(-660, -210, 400, 175) else Region(-455, -181, 336, 116)) +
        Location(area.right, area.bottom)

    fun portrait(slot: FieldSlot) = Region(skillButton(slot.skill2(), wide).x + 20, 865, 40, 80)

    fun present(slot: FieldSlot) = skillButton(slot.skill3(), wide).let {
        Region(it.x + 35, it.y + 67, 120, 120)
    }

    /** Wider context for visual confirmation only; never saved as a recognition template. */
    fun preview(slot: FieldSlot) = portrait(slot).let { Region(it.x - 140, it.y - 190, 320, 320) }

    companion object {
        fun skillButton(skill: Skill.Servant, isWide: Boolean) = when (skill) {
            Skill.Servant.A1 -> 148
            Skill.Servant.A2 -> 324
            Skill.Servant.A3 -> 500
            Skill.Servant.B1 -> 784
            Skill.Servant.B2 -> 960
            Skill.Servant.B3 -> 1136
            Skill.Servant.C1 -> 1418
            Skill.Servant.C2 -> 1594
            Skill.Servant.C3 -> 1770
        }.let { x -> Location(x + if (isWide) 108 else 0, if (isWide) 1117 else 1158) }
    }
}
