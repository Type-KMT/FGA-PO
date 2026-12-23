package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.Images
import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.fate_grand_automata.scripts.models.OrderChangeMember
import io.github.fate_grand_automata.scripts.models.ParsedCard
import io.github.fate_grand_automata.scripts.models.ServantTarget
import io.github.fate_grand_automata.scripts.models.Skill
import io.github.fate_grand_automata.scripts.models.SpamConfigPerTeamSlot
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.fate_grand_automata.scripts.models.battle.BattleState
import io.github.fate_grand_automata.scripts.prefs.IBattleConfig
import io.github.lib_automata.Location
import io.github.lib_automata.Match
import io.github.lib_automata.Pattern
import io.github.lib_automata.Region
import io.mockk.every
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration

/**
 * Synthetic screen observations at the real turn/reset entry points. The battle, command, caster,
 * roster, NP gate and card selector are real; the face-card color/marker observations are supplied.
 * This is neither a replay of device pixels nor a test of quest navigation between battles.
 */
class NpHudRepeatBattleTest {
    private enum class Fault {
        NONE,
        TRANSIENT,
        MISSING_BEFORE_SKILL,
        MISSING_OWNER,
        WRONG_OWNER,
        MISSING_NP,
        C_FACE_ONLY,
        C_PHYSICAL,
        C_PHYSICAL_TRANSIENT,
        POST_SKILL_ALLIES,
    }

    private class Screen : IFgoAutomataApi by mockk<IFgoAutomataApi>(relaxed = true) {
        val taps = mutableListOf<String>()
        val opened = mutableListOf<FieldSlot>()
        var fault = Fault.NONE
        var transformed = false
        var afterSkill = false
        var duringCards = false
        var firstHiddenCompanion: Int? = null
        var firstHiddenOwner: Int? = null
        val hiddenCFrames = mutableSetOf<Int>()
        var simulatedSkillTimeouts = 0
        private var frame = 0
        private var frozen = false
        private var info: FieldSlot = FieldSlot.A
        private val names = mutableMapOf<Pattern, String>()
        private val reads = mutableMapOf<Region, () -> String>()
        private val clicks = mutableMapOf<Location, () -> Unit>()
        private val idle: Region

        private fun image(key: String): Pattern = mockk<Pattern>(relaxed = true).also { names[it] = key }
        private fun region(read: () -> String): Region = Region(0, reads.size + 1, 1, 1).also { reads[it] = read }
        private fun button(action: () -> Unit): Location = Location(clicks.size + 1, 7).also { clicks[it] = action }

        private fun observed(slot: FieldSlot): String = when (slot) {
            FieldSlot.A -> if (transformed) "new-form" else "old-form"
            FieldSlot.B -> "companion-2"
            FieldSlot.C -> "companion-3"
        }

        private fun sees(slot: FieldSlot): Boolean {
            if (duringCards || transformed) return true
            if (slot == FieldSlot.C && fault == Fault.MISSING_BEFORE_SKILL) return false
            if (slot != FieldSlot.A && afterSkill && fault == Fault.POST_SKILL_ALLIES) return false
            val id = if (frozen) frame else ++frame
            if (slot == FieldSlot.C && fault in setOf(Fault.C_PHYSICAL, Fault.C_PHYSICAL_TRANSIENT)) {
                // Four independent unreadable frames model one observation that stays hidden
                // through roster acquisition and returns during the short pre-command retry.
                if (fault == Fault.C_PHYSICAL || id in hiddenCFrames || hiddenCFrames.size < 4) {
                    hiddenCFrames += id
                    return false
                }
            }
            if (fault == Fault.TRANSIENT && !afterSkill && slot == FieldSlot.C) {
                if (firstHiddenCompanion == null) firstHiddenCompanion = id
                return firstHiddenCompanion != id
            }
            if (afterSkill && slot == FieldSlot.A) {
                if (fault == Fault.MISSING_OWNER) return false
                if (fault == Fault.TRANSIENT) {
                    if (firstHiddenOwner == null) firstHiddenOwner = id
                    return firstHiddenOwner != id
                }
            }
            return true
        }

        init {
            every { prefs.npCardTypeSimilarity } returns 0.8
            every { prefs.npCardDetectionSimilarity } returns 0.8
            every { prefs.platformPrefs.minSimilarity } returns 0.8
            for (id in Images.entries) {
                val asset = image(id.name)
                every { images[id] } returns asset
            }
            idle = region { if (duringCards) "" else Images.BattleScreen.name }
            every { locations.battle.screenCheckRegion } returns idle
            val wave = region { "wave1" }
            every { locations.battle.master.stageCountRegion } returns wave
            val detail = region { "face:" + observed(info) }
            every { locations.battle.servantDetailsFaceCardRegion } returns detail
            val color = region { Images.NpArts.name }
            every { locations.battle.servantNpCardTypeRegion } returns color
            for (slot in FieldSlot.list) {
                val present = region { if (sees(slot)) Images.ServantExist.name else "" }
                every { locations.battle.servantPresentRegion(slot) } returns present
                val portrait = region {
                    when {
                        !sees(slot) -> ""
                        slot == FieldSlot.C && fault == Fault.C_FACE_ONLY -> "obscured-portrait"
                        afterSkill && slot == FieldSlot.A && fault == Fault.WRONG_OWNER -> "hud:companion-2"
                        else -> "hud:" + observed(slot)
                    }
                }
                every { locations.battle.servantChangeCheckRegion(slot) } returns portrait
                val open = button {
                    info = slot
                    opened += slot
                }
                every { locations.battle.servantOpenDetailsClick(slot) } returns open
            }
            for (skill in Skill.Servant.list) {
                val input = button {
                    taps += "skill:${skill.autoSkillCode}"
                    afterSkill = true
                }
                every { locations.battle.locate(skill) } returns input
            }
            for (target in listOf(ServantTarget.A, ServantTarget.B, ServantTarget.Left, ServantTarget.Right)) {
                val choice = button { taps += "target:${target.autoSkillCode}" }
                every { locations.battle.locate(target) } returns choice
            }
            val attack = button {
                duringCards = true
                taps += "attack"
            }
            every { locations.battle.attackClick } returns attack
            val npFace = region { if (fault == Fault.MISSING_NP) "" else "face:" + observed(FieldSlot.A) }
            every { locations.attack.servantNPMatchRegion(CommandCard.NP.A) } returns npFace
            val np = button { taps += "np" }
            every { locations.attack.clickLocation(CommandCard.NP.A) } returns np
            for (face in CommandCard.Face.list) {
                val body = region { "face:" + observed(FieldSlot.A) }
                every { locations.attack.servantMatchRegion(face) } returns body
                val key = button { taps += "face:${face.index}" }
                every { locations.attack.clickLocation(face) } returns key
            }
        }

        override fun <T> useSameSnapIn(block: () -> T): T {
            if (frozen) return block()
            frame++
            frozen = true
            return try {
                block()
            } finally {
                frozen = false
            }
        }

        override fun Duration.wait(applyMultiplier: Boolean) = Unit
        override fun Location.click(times: Int) = repeat(times) { clicks[this]?.invoke() }
        override fun Region.getPattern(tag: String): Pattern = image(reads[this]?.invoke() ?: "unused")
        override fun Region.contains(image: Pattern): Boolean =
            names[image]?.let { it == reads[this]?.invoke() } == true
        override fun Region.contains(images: Collection<Pattern>): Boolean = images.any { it in this }
        override fun Region.exists(image: Pattern, timeout: Duration, similarity: Double?): Boolean {
            if (this == idle && timeout > Duration.ZERO && afterSkill && !duringCards && fault == Fault.TRANSIENT &&
                simulatedSkillTimeouts == 0
            ) {
                simulatedSkillTimeouts++
                return false
            }
            return image in this
        }

        override fun Region.find(pattern: Pattern, similarity: Double?): Match? =
            if (pattern in this) Match(this, 1.0) else null

        override fun Pattern.find(pattern: Pattern, similarity: Double?): Match? =
            if (names[this] != null && names[this] == names[pattern]) Match(Region(0, 0, 1, 1), 1.0) else null

        fun startRun(mode: Fault) {
            fault = mode
            transformed = false
            afterSkill = false
            duringCards = false
        }
    }

    private class Replay(command: String = "a14^1!qb,&1qab,&1qab") {
        val screen = Screen()
        val state = BattleState()
        private val config = mockk<IBattleConfig>(relaxed = true).apply {
            every { spam } returns emptyList()
        }
        private val route = AutoSkillCommand.parse(command)
        val tracker = ServantTracker(screen, config, route)
        private val caster = Caster(screen, state, tracker)
        private fun hand(afterTransformation: Boolean): List<ParsedCard> {
            assertEquals(afterTransformation, screen.transformed)
            val colors = if (afterTransformation) "QAAAB" else "QAABB"
            val owners = tracker.faceCardsGroupedByServant(true)
            return CommandCard.Face.list.mapIndexed { i, face ->
                val owner = owners.entries.singleOrNull { face in it.value }?.key ?: TeamSlot.Unknown
                val type = when (colors[i]) {
                    'Q' -> CardTypeEnum.Quick
                    'A' -> CardTypeEnum.Arts
                    else -> CardTypeEnum.Buster
                }
                val marked = (i == 3).takeIf { !afterTransformation && type == CardTypeEnum.Buster }
                ParsedCard(face, owner, FieldSlot.A, type, swapMarked = marked)
            }
        }

        private val parser = mockk<CardParser>().apply {
            every { parse(true, true, TeamSlot.A) } answers { hand(false) }
            every { parse(true, true, null) } answers { hand(screen.transformed) }
        }
        private val card = Card(
            screen,
            tracker,
            state,
            SpamConfigPerTeamSlot(emptyList()),
            caster,
            parser,
            mockk(),
            config,
        )
        val battle = Battle(
            screen, tracker, state, config, AutoSkill(screen, route, caster), caster, card,
            mockk(relaxed = true), mockk(), StageTracker(screen, state), mockk(),
        )

        fun startSecondTurn(mode: Fault) {
            battle.performBattle()
            assertEquals(listOf("attack", "face:1", "face:2", "face:4"), screen.taps)
            assertEquals(listOf(FieldSlot.A, FieldSlot.B, FieldSlot.C), screen.opened)
            screen.taps.clear()
            screen.duringCards = false
            screen.fault = mode
        }

        fun threeTurns(fault: Fault) {
            screen.startRun(fault)
            val start = screen.taps.size
            battle.performBattle()
            screen.transformed = true
            repeat(2) {
                screen.duringCards = false
                battle.performBattle()
            }
            assertEquals(
                listOf(
                    "skill:a", "target:1", "attack", "np", "face:1", "face:5",
                    "attack", "face:1", "face:2", "face:5",
                    "attack", "face:1", "face:2", "face:5",
                ),
                screen.taps.drop(start),
            )
            assertEquals(2, state.turn)
            assertEquals(
                mapOf(FieldSlot.A to TeamSlot.A, FieldSlot.B to TeamSlot.B, FieldSlot.C to TeamSlot.C),
                tracker.deployed,
            )
            battle.resetState()
            assertEquals(-1, state.stage)
            assertTrue(tracker.checkImages.isEmpty())
        }
    }

    @Test
    fun fourCleanRunsThenTransientInitialAndPostSkillHudLossDoNotReplayAnyAction() {
        val replay = Replay()
        repeat(4) { replay.threeTurns(Fault.NONE) }
        assertEquals(4, replay.state.runs)
        assertEquals(null, replay.screen.firstHiddenCompanion)
        assertEquals(null, replay.screen.firstHiddenOwner)
        replay.threeTurns(Fault.TRANSIENT)
        assertEquals(5, replay.state.runs)
        assertTrue(replay.screen.firstHiddenCompanion != null && replay.screen.firstHiddenOwner != null)
        assertEquals(1, replay.screen.simulatedSkillTimeouts)
        val captures = listOf(FieldSlot.A, FieldSlot.B, FieldSlot.C, FieldSlot.A)
        assertEquals(List(5) { captures }.flatten(), replay.screen.opened)
    }

    @Test
    fun obscuredCompanionBeforeSkillsNeverShrinksTheRosterOrRetargetsTheSkill() {
        val replay = Replay()
        replay.screen.startRun(Fault.MISSING_BEFORE_SKILL)
        val error = assertFailsWith<AutoBattle.BattleExitException> { replay.battle.performBattle() }
        assertTrue(error.reason is AutoBattle.ExitReason.NpTransformationUnverified)
        assertTrue(replay.screen.taps.isEmpty())
        assertEquals(TeamSlot.C, replay.tracker.deployed[FieldSlot.C])
        assertEquals(3, replay.tracker.deployed.size)
    }

    @Test
    fun unreadableOrContradictoryOwnerAfterTheSkillStopsBeforeAttackWithoutRetryingTheSkill() {
        for (fault in listOf(Fault.MISSING_OWNER, Fault.WRONG_OWNER)) {
            val replay = Replay()
            replay.screen.startRun(fault)
            val error = assertFailsWith<AutoBattle.BattleExitException> { replay.battle.performBattle() }
            assertTrue(error.reason is AutoBattle.ExitReason.NpTransformationUnverified)
            assertEquals(listOf("skill:a", "target:1"), replay.screen.taps)
            assertEquals(0, replay.state.turn)
            assertTrue(!replay.tracker.awaitingNp)
        }
    }

    @Test
    fun absentNpPortraitAfterAttackStopsBeforeAnyNpOrFaceTap() {
        val replay = Replay()
        replay.screen.startRun(Fault.MISSING_NP)
        val error = assertFailsWith<AutoBattle.BattleExitException> { replay.battle.performBattle() }
        assertTrue(error.reason is AutoBattle.ExitReason.NpTransformationUnverified)
        assertEquals(listOf("skill:a", "target:1", "attack"), replay.screen.taps)
        assertTrue(!replay.tracker.awaitingNp)
    }

    @Test
    fun knownCompanionFaceLossOrRecoveringPresencePreservesTheActualSkillSequenceAndTargets() {
        for (fault in listOf(Fault.C_FACE_ONLY, Fault.C_PHYSICAL_TRANSIENT)) {
            val replay = Replay("&1qab,dfe1ghi4^1!qb")
            replay.startSecondTurn(fault)
            replay.battle.performBattle()
            assertEquals(
                listOf(
                    "skill:d", "skill:f", "skill:e", "target:1", "skill:g", "skill:h", "skill:i",
                    "attack", "np", "face:1", "face:5",
                ),
                replay.screen.taps,
            )
            if (fault == Fault.C_PHYSICAL_TRANSIENT) assertEquals(4, replay.screen.hiddenCFrames.size)
            assertEquals(TeamSlot.C, replay.tracker.deployed[FieldSlot.C])
            assertEquals(listOf(FieldSlot.A, FieldSlot.B, FieldSlot.C), replay.screen.opened)
        }
    }

    @Test
    fun physicallyMissingCompanionStopsBeforeSkillsOnlyIfTheirPresenceAffectsTheScript() {
        for (command in listOf("dfe1ghi", "g", "d1", "d")) {
            val replay = Replay("&1qab,${command}4^1!qb")
            replay.startSecondTurn(Fault.C_PHYSICAL)
            if (command == "d") {
                // B's un-targeted skill does not depend on C or the target button layout.
                replay.battle.performBattle()
                assertEquals(listOf("skill:d", "attack", "np", "face:1", "face:5"), replay.screen.taps)
            } else {
                val error = assertFailsWith<AutoBattle.BattleExitException> { replay.battle.performBattle() }
                assertTrue(error.reason is AutoBattle.ExitReason.NpTransformationUnverified)
                assertTrue(replay.screen.taps.isEmpty(), command)
            }
            assertEquals(TeamSlot.C, replay.tracker.deployed[FieldSlot.C])
            assertEquals(3, replay.tracker.deployed.size)
        }
    }

    @Test
    fun hiddenAlliesAfterSkillOnlyAllowTheExplicitQbFollowUpToOpenAttack() {
        for (qb in listOf(false, true)) {
            val replay = Replay(if (qb) "a14^1!qb" else "a14^1")
            replay.screen.startRun(Fault.POST_SKILL_ALLIES)
            if (qb) {
                replay.battle.performBattle()
                assertEquals(listOf("skill:a", "target:1", "attack", "np", "face:1", "face:5"), replay.screen.taps)
            } else {
                val error = assertFailsWith<AutoBattle.BattleExitException> { replay.battle.performBattle() }
                assertTrue(error.reason is AutoBattle.ExitReason.NpTransformationUnverified)
                assertEquals(listOf("skill:a", "target:1"), replay.screen.taps)
            }
            assertEquals(3, replay.tracker.deployed.size)
        }
    }

    @Test
    fun explicitOrderChangeToAnUnseenReserveDoesNotOverwriteTheRosterOrOpenInfo() {
        val replay = Replay()
        replay.tracker.beginTurn()
        val lineup = replay.tracker.deployed.toMap()
        val opened = replay.screen.opened.toList()
        val error = assertFailsWith<AutoBattle.BattleExitException> {
            replay.tracker.orderChanged(OrderChangeMember.Starting.B, OrderChangeMember.Sub.A)
        }
        assertTrue(error.reason is AutoBattle.ExitReason.NpTransformationUnverified)
        assertEquals(lineup, replay.tracker.deployed)
        assertEquals(opened, replay.screen.opened)
        assertTrue(replay.screen.taps.isEmpty())
    }
}
