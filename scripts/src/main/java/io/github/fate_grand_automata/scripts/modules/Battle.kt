package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.Images
import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import io.github.fate_grand_automata.scripts.models.NPUsage
import io.github.fate_grand_automata.scripts.models.ParsedCard
import io.github.fate_grand_automata.scripts.models.Skill
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.fate_grand_automata.scripts.models.battle.BattleState
import io.github.fate_grand_automata.scripts.prefs.IBattleConfig
import io.github.lib_automata.dagger.ScriptScope
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

@ScriptScope
class Battle @Inject constructor(
    api: IFgoAutomataApi,
    private val servantTracker: ServantTracker,
    private val state: BattleState,
    private val battleConfig: IBattleConfig,
    private val autoSkill: AutoSkill,
    private val caster: Caster,
    private val card: Card,
    private val skillSpam: SkillSpam,
    private val shuffleChecker: ShuffleChecker,
    private val stageTracker: StageTracker,
    private val autoChooseTarget: AutoChooseTarget,
) : IFgoAutomataApi by api {
    init {
        prefs.stopAfterThisRun = false
        state.markStartTime()

        resetState()
    }

    fun resetState() {
        servantTracker.abandonNpTransformation()
        // Don't increment no. of runs if we're just clicking on quest again and again
        // This can happen due to lags introduced during some events
        if (state.stage != -1) {
            state.nextRun()

            servantTracker.nextRun()

            prefs.updateCompletedRuns(state.runs)
        }

        if (prefs.stopAfterThisRun) {
            prefs.stopAfterThisRun = false
            throw AutoBattle.BattleExitException(AutoBattle.ExitReason.StopAfterThisRun)
        }

        if (prefs.selectedServerConfigPref.shouldLimitRuns && state.runs >= prefs.selectedServerConfigPref.limitRuns) {
            throw AutoBattle.BattleExitException(AutoBattle.ExitReason.LimitRuns(state.runs))
        }
    }

    fun isIdle() = images[Images.BattleScreen] in locations.battle.screenCheckRegion

    fun clickAttack(
        strictOwner: Boolean = false,
        strictColors: Boolean = false,
        aokoQbOwner: TeamSlot? = null,
    ): List<ParsedCard> {
        openAttack()
        return card.readCommandCards(strictOwner, strictColors, aokoQbOwner)
    }

    private fun openAttack(): Boolean {
        locations.battle.attackClick.click()

        // Wait for Attack button to disappear
        val attackOpened = locations.battle.screenCheckRegion.waitVanish(images[Images.BattleScreen], 5.seconds)

        prefs.waitBeforeCards.wait()
        return attackOpened
    }

    fun performBattle() {
        prefs.waitBeforeTurn.wait()
        // Refresh the marked member first, before next-turn skills and ordinary replacement checks.
        servantTracker.resolvePendingNpTransformation()

        onTurnStarted()

        if (battleConfig.addRaidTurnDelay) {
            battleConfig.raidTurnDelaySeconds.seconds.wait()
        }

        servantTracker.beginTurn(state.stage, state.turn)

        val npUsage = autoSkill.execute(state.stage, state.turn)
        skillSpam.spamSkills()
        servantTracker.prepareNpTransformation(npUsage)

        if (npUsage.npTransformOwner != null) {
            // No automatic shuffle or another Attack can intervene after the recorded roster.
            val attackOpened = openAttack()
            card.clickTransformingAttack(npUsage, attackOpened)
            0.5.seconds.wait()
            return
        }

        val cards = if (npUsage.strictCards != null) {
            clickAttack(strictOwner = npUsage.strictCards.owner != null, strictColors = true)
        } else {
            val ownerCheck = npUsage.servantColors != null
            clickAttack(strictOwner = ownerCheck).takeUnless { shouldShuffle(it, npUsage) }
                ?: shuffleCards(strictOwner = ownerCheck)
        }

        card.clickCommandCards(cards, npUsage)

        0.5.seconds.wait()
    }

    private fun shouldShuffle(cards: List<ParsedCard>, npUsage: NPUsage): Boolean {
        // Not this wave
        if (state.stage != (battleConfig.shuffleCardsWave - 1)) {
            return false
        }

        // Already shuffled
        if (state.shuffled) {
            return false
        }

        return shuffleChecker.shouldShuffle(
            mode = battleConfig.shuffleCards,
            cards = cards,
            npUsage = npUsage,
        )
    }

    private fun shuffleCards(strictOwner: Boolean = false): List<ParsedCard> {
        locations.attack.backClick.click()

        caster.castMasterSkill(Skill.Master.C)
        state.shuffled = true

        return clickAttack(strictOwner = strictOwner)
    }

    private fun onTurnStarted() = useSameSnapIn {
        stageTracker.checkCurrentStage()

        state.nextTurn()

        if (battleConfig.autoChooseTarget) {
            autoChooseTarget.choose()
        }
    }
}
