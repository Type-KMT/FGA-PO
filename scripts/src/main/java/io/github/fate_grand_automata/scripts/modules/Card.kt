package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.Images
import io.github.fate_grand_automata.scripts.ScriptLog
import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import io.github.fate_grand_automata.scripts.enums.BraveChainEnum
import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.models.AokoNpFollowUp
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.fate_grand_automata.scripts.models.NPUsage
import io.github.fate_grand_automata.scripts.models.ParsedCard
import io.github.fate_grand_automata.scripts.models.SpamConfigPerTeamSlot
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.fate_grand_automata.scripts.models.battle.BattleState
import io.github.fate_grand_automata.scripts.models.toFieldSlot
import io.github.fate_grand_automata.scripts.modules.attack.AttackPriorityHandler
import io.github.fate_grand_automata.scripts.prefs.IBattleConfig
import io.github.lib_automata.dagger.ScriptScope
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@ScriptScope
class Card @Inject constructor(
    api: IFgoAutomataApi,
    private val servantTracker: ServantTracker,
    private val state: BattleState,
    private val spamConfig: SpamConfigPerTeamSlot,
    private val caster: Caster,
    private val parser: CardParser,
    private val priority: FaceCardPriority,
    private val battleConfig: IBattleConfig,
) : IFgoAutomataApi by api {

    fun readCommandCards(
        strictOwner: Boolean = false,
        strictColors: Boolean = false,
        aokoQbOwner: TeamSlot? = null,
    ): List<ParsedCard> = useSameSnapIn {
        parser.parse(strictOwner, strictColors, aokoQbOwner)
    }

    private val spamNps: Set<CommandCard.NP>
        get() =
            (FieldSlot.list.zip(CommandCard.NP.list))
                .mapNotNull { (servantSlot, np) ->
                    val teamSlot = servantTracker.deployed[servantSlot] ?: return@mapNotNull null
                    val npSpamConfig = spamConfig[teamSlot].np

                    if (caster.canSpam(npSpamConfig.spam) && (state.stage + 1) in npSpamConfig.waves) {
                        np
                    } else {
                        null
                    }
                }
                .toSet()

    private fun pickCards(cards: List<ParsedCard>, npUsage: NPUsage): List<CommandCard.Face> {
        fun <T> List<T>.inCurrentWave(default: T) = if (isNotEmpty()) {
            this[state.stage.coerceIn(indices)]
        } else {
            default
        }

        val cardsOrderedByPriority = priority.sort(
            cards,
            state.stage,
            useServantPriority = battleConfig.useServantPriority.inCurrentWave(false),
            servantColors = npUsage.servantColors,
        )

        val braveChainsPerWave = battleConfig.braveChains
        val rearrangeCardsPerWave = battleConfig.rearrangeCards

        val useChainPriority = battleConfig.useChainPriority.inCurrentWave(false)
        if (useChainPriority) {
            // Only the NPs that fit after the cards clicked before them are part of the attack
            val npUsageToUse = NPUsage(
                (npUsage.nps + spamNps.detected())
                    .take((3 - npUsage.cardsBeforeNP).coerceAtLeast(0))
                    .toSet(),
                npUsage.cardsBeforeNP,
            )

            val npTypes = npUsageToUse.nps.associate { it.toFieldSlot() to it.type() }
            val chainPriority = battleConfig.chainPriority.enabledAtWave(state.stage)
            return AttackPriorityHandler.pick(
                cards = cards,
                priorityOrder = cardsOrderedByPriority,
                npUsage = npUsageToUse,
                braveChainEnum = braveChainsPerWave.inCurrentWave(BraveChainEnum.None),
                chainPriority = chainPriority,
                rearrange = rearrangeCardsPerWave.inCurrentWave(false),
                npTypes = npTypes,
            ).map { it.card }
        }

        // Always is only offered with Chain Priority. Without it, a saved Always acts as With NP.
        val braveChains = braveChainsPerWave.inCurrentWave(BraveChainEnum.None)
            .let { if (it == BraveChainEnum.Always) BraveChainEnum.WithNP else it }
        return ApplyBraveChains.pick(
            cards = cardsOrderedByPriority,
            npUsage = npUsage,
            braveChains = braveChains,
            rearrange = rearrangeCardsPerWave.inCurrentWave(false),
        ).map { it.card }
    }

    private data class TransformingAttack(val hand: List<CommandCard.Face>, val nps: Set<CommandCard.NP>)

    /**
     * Plan and arm the declared NP against one complete command-screen observation.
     * Transient recognition failures retry only the snapshot, never Attack/skill/NP/face taps.
     */
    fun clickTransformingAttack(npUsage: NPUsage, attackOpened: Boolean = true) {
        val owner = requireNotNull(npUsage.npTransformOwner)
        val np = npUsage.nps.single()
        if (prefs.useRootForScreenshots || prefs.useShizuku) {
            throw AutoBattle.BattleExitException(AutoBattle.ExitReason.StrictCardRequiresAccessibility)
        }
        var reason: AutoBattle.ExitReason = AutoBattle.ExitReason.NpTransformationUnverified("^${owner.position}:HAND")
        for (attempt in 1..3) {
            if (attempt > 1) 100.milliseconds.wait()
            val plan = useSameSnapIn {
                val cards = parser.parse(
                    strictOwner = true,
                    strictColors = npUsage.aokoNpQb,
                    aokoQbOwner = owner.takeIf { npUsage.aokoNpQb },
                    reportFailure = false,
                )
                // A timeout alone is recoverable; a hand over a still-visible battle menu is not a plan.
                if (!attackOpened && images[Images.BattleScreen] in locations.battle.screenCheckRegion) {
                    reason = AutoBattle.ExitReason.NpTransformationUnverified("^${owner.position}:ATTACK_SCREEN")
                    return@useSameSnapIn null
                }
                val picked = if (npUsage.aokoNpQb) {
                    AokoNpFollowUp.resolve(cards, owner, np.toFieldSlot())
                } else {
                    pickCards(cards, npUsage).take(2)
                }
                if (picked == null || picked.size != 2 || picked.toSet().size != 2 ||
                    picked.any { chosen ->
                        cards.none { it.card == chosen && !it.isStunned && it.type != CardTypeEnum.Unknown }
                    }
                ) {
                    reason = when {
                        !attackOpened || images[Images.BattleScreen] in locations.battle.screenCheckRegion ->
                            AutoBattle.ExitReason.NpTransformationUnverified("^${owner.position}:ATTACK_SCREEN")

                        npUsage.aokoNpQb -> AutoBattle.ExitReason.AokoNpFollowUpUnverified

                        else -> AutoBattle.ExitReason.NpTransformationUnverified("^${owner.position}:HAND")
                    }
                    null
                } else {
                    // !qb owns all three selected taps and ignores automatic NP spam. Plain ^ retains its
                    // prior check: any competing NP violates the single-armed-transformation contract.
                    val nps = if (npUsage.aokoNpQb) npUsage.nps else npUsage.nps + spamNps
                    reason = AutoBattle.ExitReason.NpTransformationUnverified("^${owner.position}:NP_FACE")
                    TransformingAttack(picked, nps).takeIf {
                        servantTracker.tryArmNpOnCurrentFrame(npUsage, nps)
                    }
                }
            }
            if (plan != null) {
                try {
                    tapPlan(plan.hand, npUsage.cardsBeforeNP) { plan.nps }
                } catch (failure: Throwable) {
                    servantTracker.abandonNpTransformation()
                    throw failure
                }
                return
            }
        }
        throw AutoBattle.BattleExitException(reason)
    }

    fun clickCommandCards(cards: List<ParsedCard>, npUsage: NPUsage) {
        require(npUsage.npTransformOwner == null) // Use clickTransformingAttack for coherent NP evidence.
        // Resolve all three choices before the first tap. Bypass normal priority, rearranging and NP spam.
        if ((npUsage.strictCards != null || npUsage.servantColors != null) &&
            (prefs.useRootForScreenshots || prefs.useShizuku)
        ) {
            throw AutoBattle.BattleExitException(AutoBattle.ExitReason.StrictCardRequiresAccessibility)
        }
        npUsage.strictCards?.let { order ->
            val picked = order.resolve(cards) ?: throw AutoBattle.BattleExitException(
                AutoBattle.ExitReason.StrictCardSelectionFailed(order.toString()),
            )
            messages.log(ScriptLog.ClickingCards(picked))
            picked.forEach { caster.use(it) }
            return
        }

        val pickedCards = pickCards(cards, npUsage).take(3)
        tapPlan(pickedCards, npUsage.cardsBeforeNP) { npUsage.nps + spamNps }
    }

    private fun tapPlan(
        pickedCards: List<CommandCard.Face>,
        cardsBeforeNP: Int,
        pendingNps: () -> Set<CommandCard.NP>,
    ) {
        if (cardsBeforeNP > 0) {
            pickedCards
                .take(cardsBeforeNP)
                .also { messages.log(ScriptLog.ClickingCards(it)) }
                .forEach { caster.use(it) }
        }

        val nps = pendingNps()
        if (nps.isNotEmpty()) {
            nps
                .also { messages.log(ScriptLog.ClickingNPs(it)) }
                .forEach { caster.use(it) }
        }

        pickedCards
            .drop(cardsBeforeNP)
            .also { messages.log(ScriptLog.ClickingCards(it)) }
            .forEach { caster.use(it) }
    }

    fun CommandCard.NP.type(): CardTypeEnum {
        val fieldSlot = this.toFieldSlot()
        val teamSlot = servantTracker.deployed[fieldSlot] ?: return CardTypeEnum.Unknown
        if (teamSlot is TeamSlot.Unknown) return CardTypeEnum.Unknown
        return servantTracker.getNpCardType(teamSlot)
    }

    // TODO: Use this to filter NPs for chain planning once NP card detection is reliable.
    // This helper is intentionally unused for now. In pickCards, scripted NPs are assumed
    // ready and only spam NPs are filtered by detection.
    fun NPUsage.detected(): NPUsage {
        val validNPs = (this.nps + spamNps).detected()
        return NPUsage(validNPs, this.cardsBeforeNP)
    }

    fun Set<CommandCard.NP>.detected(): Set<CommandCard.NP> {
        // Matching the NP portraits is slow, so it is skipped when there are no NPs to check
        if (isEmpty()) return emptySet()
        val npCardsDetected = servantTracker.npCardsDetectedUsingServantFaces()
        return this
            .filter { it in npCardsDetected }
            .toSet()
    }
}
