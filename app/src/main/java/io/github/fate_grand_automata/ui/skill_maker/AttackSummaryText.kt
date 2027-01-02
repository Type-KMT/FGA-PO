package io.github.fate_grand_automata.ui.skill_maker

import android.content.Context
import io.github.fate_grand_automata.R
import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.ServantColorPriority

internal fun ServantColorPriority.summary(): String =
    orders.entries.sortedBy { it.key.position }.joinToString(" · ") { (owner, colors) ->
        val order = colors.joinToString(" → ") { it.name.first().toString() }
        "#${owner.position} $order"
    }

private fun fieldNumber(np: CommandCard.NP): Int = when (np) {
    CommandCard.NP.A -> 1
    CommandCard.NP.B -> 2
    CommandCard.NP.C -> 3
}

internal fun formatAttackSummary(context: Context, atk: AutoSkillAction.Atk): String {
    atk.strictCards?.let { strict ->
        val colors = strict.colors.joinToString(" → ") {
            when (it) {
                CardTypeEnum.Quick -> "Q"
                CardTypeEnum.Arts -> "A"
                CardTypeEnum.Buster -> "B"
                CardTypeEnum.Unknown -> "?"
            }
        }
        return strict.owner?.let { owner ->
            context.getString(R.string.fga_po_summary_strict_owner, colors, owner.position)
        } ?: context.getString(R.string.fga_po_summary_strict_any, colors)
    }

    atk.npTransformOwner?.let { owner ->
        val npChain = atk.nps.joinToString(" → ") { fieldNumber(it).toString() }
        val parts = buildList {
            add(context.getString(R.string.fga_po_summary_np_chain, npChain))
            add(context.getString(R.string.fga_po_summary_transform_owner, owner.position))
            if (atk.aokoNpQb) {
                add(context.getString(R.string.fga_po_atk_follow_up_qb))
            } else if (atk.cardsBeforeNP > 0) {
                add(context.getString(R.string.fga_po_summary_cards_before_np, atk.cardsBeforeNP))
            }
        }
        return parts.joinToString(" · ")
    }

    if (atk == AutoSkillAction.Atk.noOp()) {
        return context.getString(R.string.fga_po_summary_no_np)
    }

    val primary = if (atk.nps.isNotEmpty()) {
        val npChain = atk.nps.joinToString(" → ") { fieldNumber(it).toString() }
        val npText = context.getString(R.string.fga_po_summary_np_chain, npChain)
        if (atk.cardsBeforeNP > 0) {
            "$npText (${context.getString(R.string.fga_po_summary_cards_before_np, atk.cardsBeforeNP)})"
        } else {
            npText
        }
    } else if (atk.cardsBeforeNP > 0) {
        context.getString(R.string.fga_po_summary_no_np_before, atk.cardsBeforeNP)
    } else {
        context.getString(R.string.fga_po_summary_no_np)
    }

    val servantColors = atk.servantColors
    return if (servantColors != null) {
        "$primary · ${context.getString(R.string.fga_po_atk_color_priority_chip, servantColors.summary())}"
    } else {
        primary
    }
}

internal fun formatWaveTurnSummary(context: Context, wave: Int, turn: Int, detail: String): String =
    context.getString(R.string.fga_po_summary_wave_turn, wave, turn, detail)

internal fun formatEntrySummary(context: Context, entry: SkillMakerEntry, wave: Int, turn: Int): String? =
    when (entry) {
        is SkillMakerEntry.Start -> null

        is SkillMakerEntry.Next -> formatWaveTurnSummary(
            context,
            wave,
            turn,
            formatAttackSummary(context, entry.action),
        )

        is SkillMakerEntry.Action -> {
            val detail = when (val action = entry.action) {
                is AutoSkillAction.Atk -> formatAttackSummary(context, action)

                is AutoSkillAction.OrderChange -> {
                    val startSlot = action.starting.autoSkillCode - '1' + 1
                    val subSlot = action.sub.autoSkillCode - '1' + 4
                    "${context.getString(R.string.skill_maker_order_change_header)} #$startSlot ↔ #$subSlot"
                }

                is AutoSkillAction.TargetEnemy -> {
                    val enemy = action.enemy.autoSkillCode - '1' + 1
                    context.getString(R.string.skill_maker_main_enemy, enemy)
                }

                else -> entry.toString()
            }
            formatWaveTurnSummary(context, wave, turn, detail)
        }
    }

internal fun formatSpecialTurnSummaries(context: Context, command: AutoSkillCommand): List<String> = buildList {
    var turn = 0
    command.stages.forEachIndexed { waveIndex, turns ->
        turns.forEach { actions ->
            turn++
            actions
                .filterIsInstance<AutoSkillAction.Atk>()
                .filter { it.strictCards != null || it.npTransformOwner != null || it.servantColors != null }
                .forEach { atk ->
                    add(
                        formatWaveTurnSummary(
                            context = context,
                            wave = waveIndex + 1,
                            turn = turn,
                            detail = formatAttackSummary(context, atk),
                        ),
                    )
                }
        }
    }
}
