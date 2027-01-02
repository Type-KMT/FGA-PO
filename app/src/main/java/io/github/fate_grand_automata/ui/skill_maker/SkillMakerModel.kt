package io.github.fate_grand_automata.ui.skill_maker

import androidx.compose.runtime.toMutableStateList
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand

internal fun hasPrecedingNonNoOpAtkInSameTurn(entries: List<SkillMakerEntry>, beforeIndexExclusive: Int): Boolean {
    var i = beforeIndexExclusive - 1
    while (i >= 0) {
        val entry = entries[i]
        if (entry is SkillMakerEntry.Next || entry is SkillMakerEntry.Start) return false
        if (entry is SkillMakerEntry.Action && entry.action is AutoSkillAction.Atk &&
            entry.action != AutoSkillAction.Atk.noOp()
        ) {
            return true
        }
        i--
    }
    return false
}

class SkillMakerModel(skillString: String) {
    private fun reduce(
        acc: List<SkillMakerEntry>,
        add: List<SkillMakerEntry>,
        separator: (AutoSkillAction.Atk) -> SkillMakerEntry.Next,
    ): List<SkillMakerEntry> {
        if (acc.isNotEmpty()) {
            val last = acc.last()

            if (last is SkillMakerEntry.Action && last.action is AutoSkillAction.Atk) {
                val collapseLast = !(
                    last.action == AutoSkillAction.Atk.noOp() &&
                        hasPrecedingNonNoOpAtkInSameTurn(acc, acc.lastIndex)
                    )
                if (collapseLast) {
                    return acc.subList(0, acc.lastIndex) + separator(last.action) + add
                }
                return acc + separator(AutoSkillAction.Atk.noOp()) + add
            }
        }

        return acc + separator(AutoSkillAction.Atk.noOp()) + add
    }

    val skillCommand = AutoSkillCommand.parse(skillString)
        .stages
        .map { turns ->
            turns
                .map { turn ->
                    turn.map<AutoSkillAction, SkillMakerEntry> {
                        SkillMakerEntry.Action(it)
                    }
                }
                .reduce { acc, turn ->
                    reduce(acc, turn) { SkillMakerEntry.Next.Turn(it) }
                }
        }
        .reduce { acc, stage ->
            reduce(acc, stage) { SkillMakerEntry.Next.Wave(it) }
        }
        .let { listOf(SkillMakerEntry.Start) + it }
        .toMutableStateList()

    // An unfinished turn or wave still needs its separator when the editor is recreated.
    internal fun editorSnapshot(): String = skillCommand.joinToString("")

    internal fun editorEntries(): ArrayList<String> = ArrayList(skillCommand.drop(1).map { it.toString() })

    companion object {
        internal fun restoreEditorEntries(entries: List<String>): SkillMakerModel = SkillMakerModel("").apply {
            for (token in entries) {
                val entry = SkillMakerModel(token).skillCommand.drop(1).single()
                check(entry.toString() == token)
                skillCommand.add(entry)
            }
        }
    }

    internal fun completedCommand(): String = commandString(
        skillCommand.dropLastWhile { it is SkillMakerEntry.Next && it.action == AutoSkillAction.Atk.noOp() },
    )

    override fun toString(): String = commandString(skillCommand)

    private fun commandString(entries: List<SkillMakerEntry>): String {
        val last = entries.lastOrNull()
        val output = if (last is SkillMakerEntry.Next) {
            // Remove a final turn or wave delimiter without altering the editor state.
            entries.dropLast(1) + SkillMakerEntry.Action(last.action)
        } else {
            entries
        }

        return output.joinToString("")
    }
}
