package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.Images
import io.github.fate_grand_automata.scripts.ScriptNotify
import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import io.github.fate_grand_automata.scripts.enums.CardAffinityEnum
import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.enums.GameServer
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.ParsedCard
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.fate_grand_automata.scripts.prefs.IBattleConfig
import io.github.lib_automata.Pattern
import io.github.lib_automata.dagger.ScriptScope
import javax.inject.Inject

@ScriptScope
class CardParser @Inject constructor(
    api: IFgoAutomataApi,
    private val servantTracker: ServantTracker,
    private val battleConfig: IBattleConfig,
) : IFgoAutomataApi by api {

    // Keep the operator's template choice stable for this ScriptScope, not a shared mutable Mat.
    private val localSwapTemplate by lazy { images.readLocalCardSwapTemplate() }

    private fun unverifiedSwap(): Nothing =
        throw AutoBattle.BattleExitException(AutoBattle.ExitReason.CardSwapTemplateUnavailable)

    private fun CommandCard.Face.effectiveType(
        original: CardTypeEnum,
        stunned: Boolean,
        swapTemplate: Pattern?,
    ): CardTypeEnum {
        val minimum = maxOf(0.8, prefs.platformPrefs.minSimilarity)
        return resolveCardSwapColor(original, stunned, swapTemplate != null, minimum) {
            locations.attack.swapIconRegion(this).getPattern().use { region ->
                region.findBestMatch(requireNotNull(swapTemplate), -1.0)?.score
            }
        } ?: unverifiedSwap()
    }

    private fun CommandCard.Face.affinity(): CardAffinityEnum {
        val region = locations.attack.affinityRegion(this)

        if (images[Images.Weak] in region) {
            return CardAffinityEnum.Weak
        }

        if (images[Images.Resist] in region) {
            return CardAffinityEnum.Resist
        }

        return CardAffinityEnum.Normal
    }

    private fun CommandCard.Face.isStunned(): Boolean {
        val stunRegion = locations.attack.typeRegion(this).copy(
            y = 930,
            width = 248,
            height = 188,
        )

        return listOf(
            images[Images.Stun],
            images[Images.Immobilized],
            images[Images.StunBuster],
            images[Images.StunArts],
            images[Images.StunQuick],
        ) in stunRegion
    }

    private fun CommandCard.Face.type(): CardTypeEnum {
        val region = locations.attack.typeRegion(this)

        if (images[Images.Buster] in region) {
            return CardTypeEnum.Buster
        }

        if (images[Images.Arts] in region) {
            return CardTypeEnum.Arts
        }

        if (images[Images.Quick] in region) {
            return CardTypeEnum.Quick
        }

        return CardTypeEnum.Unknown
    }

    private fun CommandCard.Face.strictType(): CardTypeEnum {
        val region = locations.attack.typeRegion(this)
        // Keep strict mode at least as conservative as the upstream default similarity (0.8).
        val minimum = maxOf(0.8, prefs.platformPrefs.minSimilarity)
        return uniqueCardType(
            listOf(
                CardTypeEnum.Buster to region.exists(images[Images.Buster], similarity = minimum),
                CardTypeEnum.Arts to region.exists(images[Images.Arts], similarity = minimum),
                CardTypeEnum.Quick to region.exists(images[Images.Quick], similarity = minimum),
            ),
        )
    }

    fun parse(strictOwner: Boolean = false, strictColors: Boolean = false): List<ParsedCard> {
        if (!battleConfig.cardSwapDetection) return parseCards(strictOwner, strictColors, null)
        if (prefs.useRootForScreenshots || prefs.useShizuku) {
            throw AutoBattle.BattleExitException(AutoBattle.ExitReason.StrictCardRequiresAccessibility)
        }
        if (prefs.gameServer !is GameServer.Jp) unverifiedSwap()

        val bytes = localSwapTemplate ?: unverifiedSwap()
        val template = try {
            images.loadLocalCardSwapPattern(bytes)
        } catch (_: Exception) {
            unverifiedSwap()
        }
        return template.use { parseCards(strictOwner, strictColors = true, swapTemplate = it) }
    }

    private fun parseCards(strictOwner: Boolean, strictColors: Boolean, swapTemplate: Pattern?): List<ParsedCard> {
        val cardsGroupedByServant = servantTracker.faceCardsGroupedByServant(strictOwner)

        val cards = CommandCard.Face.list
            .map {
                val stunned = it.isStunned()
                val originalType = if (stunned) {
                    CardTypeEnum.Unknown
                } else if (strictColors) {
                    it.strictType()
                } else {
                    it.type()
                }
                val type = it.effectiveType(originalType, stunned, swapTemplate)
                val affinity = if (type == CardTypeEnum.Unknown) {
                    CardAffinityEnum.Normal // Couldn't detect card type, so don't care about affinity
                } else {
                    it.affinity()
                }

                val servant = cardsGroupedByServant
                    .filterValues { cards -> it in cards }
                    .keys
                    .firstOrNull()
                    ?: TeamSlot.Unknown

                val fieldSlot = servantTracker.deployed
                    .entries
                    .firstOrNull { (_, teamSlot) -> teamSlot == servant }
                    ?.key

                ParsedCard(
                    card = it,
                    isStunned = stunned,
                    type = type,
                    originalType = originalType,
                    affinity = affinity,
                    servant = servant,
                    fieldSlot = fieldSlot,
                )
            }

        var unknownCardTypes = false
        var unknownServants = false
        val failedToDetermine = cards
            .filter {
                when {
                    it.isStunned -> false

                    it.type == CardTypeEnum.Unknown -> {
                        unknownCardTypes = true
                        true
                    }

                    it.servant is TeamSlot.Unknown && !prefs.skipServantFaceCardCheck -> {
                        unknownServants = true
                        true
                    }

                    else -> false
                }
            }
            .map { it.card }

        if (failedToDetermine.isNotEmpty()) {
            messages.notify(
                ScriptNotify.FailedToDetermineCards(failedToDetermine, unknownCardTypes, unknownServants),
            )
        }

        return cards
    }
}
