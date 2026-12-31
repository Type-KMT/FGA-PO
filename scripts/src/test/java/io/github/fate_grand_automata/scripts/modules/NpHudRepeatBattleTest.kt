package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.Images
import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.enums.GameServer
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.scripts.models.CardPriorityPerWave
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.fate_grand_automata.scripts.models.OrderChangeMember
import io.github.fate_grand_automata.scripts.models.ParsedCard
import io.github.fate_grand_automata.scripts.models.ServantPriorityPerWave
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
import io.github.lib_automata.ScriptAbortException
import io.github.lib_automata.Size
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration

/**
 * Synthetic screen observations at the real turn/reset entry points. The battle, command, caster,
 * roster, NP gate and card selector are real; the face-card color/marker observations are supplied.
 * This is neither a replay of device pixels nor a test of quest navigation between battles.
 */
class NpHudRepeatBattleTest {
    // Boundary substitute: the Android gesture service itself has separate callback tests.
    private class InputRejected : Exception()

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
        HAND_DELAY,
        MARK_DELAY,
        HAND_ALTERNATES,
        NP_DELAY,
        NP_ALTERNATES,
        WRONG_NP,
        TARGET_DEPARTURE,
        ALLY_KNOWN_REPLACEMENT,
        ALL_HUD_GONE,
        PROVISIONAL_ALLY_HIDDEN,
        ATTACK_NOT_OPEN,
        REAL_PARSER_MARK_DELAY,
    }

    private class Screen : IFgoAutomataApi by mockk<IFgoAutomataApi>(relaxed = true) {
        val taps = mutableListOf<String>()
        val opened = mutableListOf<FieldSlot>()
        var fault = Fault.NONE
        var transformed = false
        var wave = 1
        var failInfoClose = false
        var failedInfoCloses = 0
        private var infoOpen = false
        var afterSkill = false
        var duringCards = false
        var firstHiddenCompanion: Int? = null
        var firstHiddenOwner: Int? = null
        val hiddenCFrames = mutableSetOf<Int>()
        var simulatedSkillTimeouts = 0
        private var frame = 0
        var cardFrame = 0
            private set

        // Command-card evidence and the idle HUD are independent after an Attack wait times out.
        var idleSnapshotsAfterTimeout = Int.MAX_VALUE
        var secondAttackHand: String? = null
        private var attackTimedOut = false
        val snapshotsAfterTimeout = mutableListOf<Int>()
        val rawClicksAfterTimeout = mutableListOf<Int>()
        val handsRead = mutableListOf<Int>()
        val npFrames = linkedSetOf<Int>()
        val markerFrames = mutableListOf<Int>()
        val capturedPatterns = mutableListOf<Pair<String, Pattern>>()
        private val labels = mutableMapOf<Region, CommandCard.Face>()
        var failTap: String? = null
        var cancelled = false

        fun recordHand() {
            assertTrue(frozen, "Hand must be observed within one cached snapshot")
            handsRead += frame
        }

        private fun attemptedTap(label: String) {
            taps += label
            if (label == failTap) {
                if (cancelled) throw ScriptAbortException()
                throw InputRejected()
            }
        }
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
            FieldSlot.B -> if (fault == Fault.ALLY_KNOWN_REPLACEMENT) "companion-3" else "companion-2"
            FieldSlot.C -> "companion-3"
        }

        private fun sees(slot: FieldSlot): Boolean {
            if (fault == Fault.ALL_HUD_GONE) return false
            if (fault == Fault.PROVISIONAL_ALLY_HIDDEN && slot == FieldSlot.C) return false
            if (fault == Fault.TARGET_DEPARTURE && slot == FieldSlot.A) return false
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
            every { prefs.gameServer } returns GameServer.Jp.Original
            every { prefs.npCardTypeSimilarity } returns 0.8
            every { prefs.npCardDetectionSimilarity } returns 0.8
            every { prefs.platformPrefs.minSimilarity } returns 0.8
            for (id in Images.entries) {
                val asset = image(id.name)
                every { images[id] } returns asset
                if (id == Images.Buster) {
                    every { asset.width } returns 89
                    every { asset.height } returns 26
                }
            }
            idle = region {
                if (duringCards || (attackTimedOut && snapshotsAfterTimeout.size > idleSnapshotsAfterTimeout)) {
                    ""
                } else {
                    Images.BattleScreen.name
                }
            }
            every { locations.battle.screenCheckRegion } returns idle
            val stage = region { "wave$wave" }
            every { locations.battle.master.stageCountRegion } returns stage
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
                    infoOpen = true
                    opened += slot
                }
                every { locations.battle.servantOpenDetailsClick(slot) } returns open
            }
            val closeInfo = button {
                if (infoOpen && failInfoClose) {
                    failedInfoCloses++
                    throw InputRejected()
                }
                infoOpen = false
            }
            every { locations.battle.extraInfoWindowCloseClick } returns closeInfo
            for (skill in Skill.Servant.list) {
                val input = button {
                    attemptedTap("skill:${skill.autoSkillCode}")
                    afterSkill = true
                }
                every { locations.battle.locate(skill) } returns input
            }
            for (target in listOf(ServantTarget.A, ServantTarget.B, ServantTarget.Left, ServantTarget.Right)) {
                val choice = button { attemptedTap("target:${target.autoSkillCode}") }
                every { locations.battle.locate(target) } returns choice
            }
            val attack = button {
                duringCards = fault != Fault.ATTACK_NOT_OPEN
                cardFrame = 0
                attemptedTap("attack")
            }
            every { locations.battle.attackClick } returns attack
            val npFace = region {
                npFrames += frame
                when {
                    fault == Fault.WRONG_NP -> "face:" + observed(FieldSlot.B)
                    fault == Fault.MISSING_NP -> ""
                    fault == Fault.NP_DELAY && cardFrame == 1 -> ""
                    fault == Fault.NP_ALTERNATES && cardFrame != 2 -> ""
                    else -> "face:" + observed(FieldSlot.A)
                }
            }
            every { locations.attack.servantNPMatchRegion(CommandCard.NP.A) } returns npFace
            val np = button { attemptedTap("np") }
            every { locations.attack.clickLocation(CommandCard.NP.A) } returns np
            for (face in CommandCard.Face.list) {
                val label = region {
                    val colors = when {
                        transformed -> "ABAAQ"
                        attackTimedOut && snapshotsAfterTimeout.size == 2 -> secondAttackHand ?: "BBAAQ"
                        else -> "BBAAQ"
                    }
                    when (colors[face.index - 1]) {
                        'B' -> Images.Buster.name
                        'Q' -> Images.Quick.name
                        else -> Images.Arts.name
                    }
                }
                labels[label] = face
                every { locations.attack.typeRegion(face) } returns label
                val affinity = region { "" }
                every { locations.attack.affinityRegion(face) } returns affinity
                val body = region { "face:" + observed(FieldSlot.A) }
                every { locations.attack.servantMatchRegion(face) } returns body
                val key = button { attemptedTap("face:${face.index}") }
                every { locations.attack.clickLocation(face) } returns key
            }
        }

        override fun <T> useSameSnapIn(block: () -> T): T {
            if (frozen) return block()
            frame++
            if (duringCards) cardFrame++
            if (attackTimedOut) snapshotsAfterTimeout += frame
            frozen = true
            return try {
                block()
            } finally {
                frozen = false
            }
        }

        override fun Duration.wait(applyMultiplier: Boolean) = Unit
        override fun Location.click(times: Int) = repeat(times) {
            if (attackTimedOut) rawClicksAfterTimeout += frame
            clicks[this]?.invoke()
        }
        private fun markerRoi(face: CommandCard.Face): Pattern {
            assertTrue(frozen)
            markerFrames += frame
            val anchor = Region(54, 12, 89, 26)
            val mark = face == CommandCard.Face.A
            val profile = if (mark) {
                mapOf(112 to 155, 123 to 145, 103 to 140, 97 to 125, 110 to 24, 101 to 169, 121 to 181, 130 to 20)
            } else {
                // Ordinary B initially has an invented 80-level side interference, not a ring.
                mapOf(
                    112 to 67, 123 to if (cardFrame == 1) 80 else 40, 103 to 40,
                    97 to 70, 110 to 30, 101 to 30, 121 to 35, 130 to 20, 122 to 44,
                )
            }
            val roi = mockk<Pattern>(relaxed = true)
            val buster = images[Images.Buster]
            every { roi.width } returns 256
            every { roi.height } returns 100
            every { roi.findBestMatch(buster, 0.88) } returns Match(anchor, 0.96)
            every { roi.crop(any()) } answers {
                val level = profile.getValue(firstArg<Region>().x - anchor.x)
                val mean = mockk<Pattern>(relaxed = true)
                every { mean.threshold(any()) } answers {
                    val white = level > firstArg<Double>() * 255
                    mockk<Pattern>(relaxed = true).also { every { it.isWhite() } returns white }
                }
                mockk<Pattern>(relaxed = true).also { every { it.resize(Size(1, 1)) } returns mean }
            }
            return roi
        }

        override fun Region.getPattern(tag: String): Pattern {
            labels[this]?.let { return markerRoi(it) }
            val value = reads[this]?.invoke() ?: "unused"
            return image(value).also { capturedPatterns += value to it }
        }

        override fun Region.waitVanish(image: Pattern, timeout: Duration, similarity: Double?): Boolean {
            val failed = fault == Fault.ATTACK_NOT_OPEN && "attack" in taps
            if (failed && this == idle) attackTimedOut = true
            return !failed
        }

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
            attackTimedOut = false
            snapshotsAfterTimeout.clear()
            rawClicksAfterTimeout.clear()
            fault = mode
            transformed = false
            wave = 1
            afterSkill = false
            duringCards = false
        }
    }

    private class Replay(command: String = "a14^1!qb,&1qab,&1qab", realParser: Boolean = false) {
        val screen = Screen()
        val state = BattleState()
        private val config = mockk<IBattleConfig>(relaxed = true).apply {
            every { spam } returns emptyList()
            every { useServantPriority } returns emptyList()
            every { useChainPriority } returns emptyList()
            every { rearrangeCards } returns emptyList()
            every { braveChains } returns emptyList()
        }
        private val route = AutoSkillCommand.parse(command)
        val tracker = ServantTracker(screen, config, route)
        private val caster = Caster(screen, state, tracker)
        private fun hand(afterTransformation: Boolean): List<ParsedCard> {
            assertEquals(afterTransformation, screen.transformed)
            screen.recordHand()
            val special = screen.fault in setOf(
                Fault.HAND_DELAY,
                Fault.HAND_ALTERNATES,
                Fault.NP_DELAY,
                Fault.NP_ALTERNATES,
                Fault.WRONG_NP,
                Fault.MARK_DELAY,
            )
            val colors = when {
                afterTransformation -> "QAAAB"
                screen.fault == Fault.ATTACK_NOT_OPEN -> "UUUUU"
                screen.fault == Fault.HAND_DELAY && screen.cardFrame <= 2 -> "UUUUU"
                screen.fault == Fault.HAND_ALTERNATES && screen.cardFrame == 2 -> "ABBAU"
                screen.fault == Fault.HAND_ALTERNATES -> "AUUAQ"
                screen.fault == Fault.NP_DELAY && screen.cardFrame == 1 -> "QAABB"
                special -> "ABBAQ"
                else -> "QAABB"
            }
            val owners = tracker.faceCardsGroupedByServant(true)
            return CommandCard.Face.list.mapIndexed { i, face ->
                val owner = owners.entries.singleOrNull { face in it.value }?.key ?: TeamSlot.Unknown
                val type = when (colors[i]) {
                    'Q' -> CardTypeEnum.Quick
                    'A' -> CardTypeEnum.Arts
                    'B' -> CardTypeEnum.Buster
                    else -> CardTypeEnum.Unknown
                }
                val marked = if (!afterTransformation && type == CardTypeEnum.Buster) {
                    when {
                        screen.fault == Fault.MARK_DELAY && screen.cardFrame == 1 -> null
                        screen.fault == Fault.NP_ALTERNATES && screen.cardFrame == 2 -> null
                        colors == "QAABB" -> i == 3
                        else -> i == 2
                    }
                } else {
                    null
                }
                ParsedCard(face, owner, FieldSlot.A, type, swapMarked = marked)
            }
        }

        private val parser = if (realParser) {
            CardParser(screen, tracker)
        } else {
            mockk<CardParser>().apply {
                every { parse(true, true, TeamSlot.A, false) } answers { hand(false) }
                every { parse(true, true, null, true) } answers { hand(screen.transformed) }
                every { parse(true, false, null, false) } answers { hand(screen.transformed) }
            }
        }
        private val card = Card(
            screen,
            tracker,
            state,
            SpamConfigPerTeamSlot(emptyList()),
            caster,
            parser,
            FaceCardPriority(
                CardPriorityPerWave.of("Q, A, B, WQ, WA, WB, RQ, RA, RB"),
                ServantPriorityPerWave.default,
            ),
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
                assertTrue(tracker.hasDeclaredNpForm(TeamSlot.A))
                assertEquals(1, tracker.checkImages.getValue(TeamSlot.A).checkImage.size)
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
            assertTrue(!tracker.hasDeclaredNpForm(TeamSlot.A))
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

    @Test
    fun delayedHandAndDelayedExchangeMarkAreRetriedBeforeAnyAttackCardIsTapped() {
        for (fault in listOf(Fault.HAND_DELAY, Fault.MARK_DELAY)) {
            val replay = Replay()
            replay.screen.startRun(fault)
            replay.battle.performBattle()
            assertEquals(listOf("skill:a", "target:1", "attack", "np", "face:5", "face:2"), replay.screen.taps)
            assertEquals(if (fault == Fault.HAND_DELAY) 3 else 2, replay.screen.handsRead.distinct().size)
            assertEquals(setOf(replay.screen.handsRead.last()), replay.screen.npFrames)
            assertTrue(replay.tracker.awaitingNp)
            assertEquals(0, replay.state.turn)
        }
    }

    @Test
    fun incompleteHandsFromDifferentFramesAreNeverJoined() {
        val replay = Replay()
        replay.screen.startRun(Fault.HAND_ALTERNATES)
        assertFailsWith<AutoBattle.BattleExitException> { replay.battle.performBattle() }
        assertEquals(listOf("skill:a", "target:1", "attack"), replay.screen.taps)
        assertEquals(3, replay.screen.handsRead.distinct().size)
        assertTrue(replay.screen.npFrames.isEmpty())
        assertTrue(!replay.tracker.awaitingNp)
    }

    @Test
    fun retryingAnUnreadableNpAlwaysRereadsTheWholeHandAndUsesTheLatestPositions() {
        val replay = Replay()
        replay.screen.startRun(Fault.NP_DELAY)
        replay.battle.performBattle()
        assertEquals(listOf("skill:a", "target:1", "attack", "np", "face:5", "face:2"), replay.screen.taps)
        assertEquals(2, replay.screen.handsRead.distinct().size)
        assertEquals(replay.screen.handsRead.toSet(), replay.screen.npFrames)
    }

    @Test
    fun readableHandAndReadableNpOnDifferentFramesDoNotAuthorizeAnyAttackCard() {
        val replay = Replay()
        replay.screen.startRun(Fault.NP_ALTERNATES)
        val error = assertFailsWith<AutoBattle.BattleExitException> { replay.battle.performBattle() }
        assertEquals("^1:NP_FACE", assertIs<AutoBattle.ExitReason.NpTransformationUnverified>(error.reason).expected)
        assertEquals(listOf("skill:a", "target:1", "attack"), replay.screen.taps)
        assertEquals(3, replay.screen.handsRead.distinct().size)
        assertEquals(setOf(replay.screen.handsRead.first(), replay.screen.handsRead.last()), replay.screen.npFrames)
        assertTrue(!replay.tracker.awaitingNp)
    }

    @Test
    fun knownOtherNpOwnerIsNotRetriedEvenWhenTheHandIsFullyReadable() {
        val replay = Replay()
        replay.screen.startRun(Fault.WRONG_NP)
        val error = assertFailsWith<AutoBattle.BattleExitException> { replay.battle.performBattle() }
        assertEquals("^1:NP_FACE", assertIs<AutoBattle.ExitReason.NpTransformationUnverified>(error.reason).expected)
        assertEquals(listOf("skill:a", "target:1", "attack"), replay.screen.taps)
        assertEquals(1, replay.screen.handsRead.size)
        assertEquals(replay.screen.handsRead.toSet(), replay.screen.npFrames)
        assertTrue(!replay.tracker.awaitingNp)
    }

    @Test
    fun transformingNpWithoutQbUsesOneSharedSnapshotToo() {
        val replay = Replay("a14^1")
        replay.screen.startRun(Fault.NP_DELAY)
        replay.battle.performBattle()
        // The configured ordinary Q > A > B priority now selects Q5 and A1 from the second hand.
        assertEquals(listOf("skill:a", "target:1", "attack", "np", "face:5", "face:1"), replay.screen.taps)
        assertEquals(2, replay.screen.handsRead.distinct().size)
        assertEquals(replay.screen.handsRead.toSet(), replay.screen.npFrames)
        assertTrue(replay.tracker.awaitingNp)
    }

    @Test
    fun anInputFailureOrCancellationCannotReplayTheSequenceOrTapAnyLaterChoice() {
        for (cancelled in listOf(false, true)) {
            for (rejected in listOf("skill:a", "attack", "np", "face:1")) {
                val replay = Replay()
                replay.screen.cancelled = cancelled
                replay.screen.failTap = rejected
                if (cancelled) {
                    assertFailsWith<ScriptAbortException> { replay.battle.performBattle() }
                } else {
                    assertFailsWith<InputRejected> { replay.battle.performBattle() }
                }
                val plan = listOf("skill:a", "target:1", "attack", "np", "face:1", "face:5")
                assertEquals(plan.take(plan.indexOf(rejected) + 1), replay.screen.taps)
                assertTrue(!replay.tracker.awaitingNp)
                assertEquals(0, replay.state.turn)
            }
        }
    }

    @Test
    fun ordinaryStrictQabRetainsItsNormalSingleReadAndDoesNotVerifyAnNp() {
        val replay = Replay("&1qab")
        replay.battle.performBattle()
        assertEquals(listOf("attack", "face:1", "face:2", "face:4"), replay.screen.taps)
        assertEquals(1, replay.screen.handsRead.size)
        assertTrue(replay.screen.npFrames.isEmpty())
    }

    private fun provisionalAfterTwoTurns(): Replay = Replay().apply {
        battle.performBattle()
        screen.transformed = true
        screen.duringCards = false
        battle.performBattle()
        assertTrue(tracker.hasDeclaredNpForm(TeamSlot.A))
        assertEquals(1, tracker.checkImages.getValue(TeamSlot.A).checkImage.size)
        assertEquals(
            listOf(
                "skill:a", "target:1", "attack", "np", "face:1", "face:5",
                "attack", "face:1", "face:2", "face:5",
            ),
            screen.taps,
        )
        screen.duringCards = false
        screen.taps.clear()
    }

    @Test
    fun observedReversionOrKnownAllyDisplacementInvalidatesProvisionalOwnershipBeforeNextAttack() {
        for (revert in listOf(false, true)) {
            val replay = provisionalAfterTwoTurns()
            if (revert) {
                replay.screen.transformed = false
            } else {
                replay.screen.fault = Fault.ALLY_KNOWN_REPLACEMENT
            }
            assertFailsWith<AutoBattle.BattleExitException> { replay.battle.performBattle() }
            assertTrue(replay.screen.taps.isEmpty())
            assertTrue(!replay.tracker.hasDeclaredNpForm(TeamSlot.A))
            assertTrue(TeamSlot.A !in replay.tracker.faceCardsGroupedByServant(true))
        }
    }

    @Test
    fun orderChangeAfterProvisionalLearningCannotRetainItForAnotherRoster() {
        val replay = provisionalAfterTwoTurns()
        val before = replay.tracker.deployed.toMap()
        val infoReads = replay.screen.opened.toList()
        assertFailsWith<AutoBattle.BattleExitException> {
            replay.tracker.orderChanged(OrderChangeMember.Starting.B, OrderChangeMember.Sub.A)
        }
        assertTrue(!replay.tracker.hasDeclaredNpForm(TeamSlot.A))
        assertEquals(before, replay.tracker.deployed)
        assertEquals(infoReads, replay.screen.opened)
        assertTrue(replay.screen.taps.isEmpty())
        assertTrue(TeamSlot.A !in replay.tracker.faceCardsGroupedByServant(true))
    }

    @Test
    fun observedTargetDepartureCannotTeachAnUnseenReplacementAsTheNewForm() {
        val replay = Replay()
        replay.battle.performBattle()
        replay.screen.transformed = true
        replay.screen.duringCards = false
        replay.screen.fault = Fault.TARGET_DEPARTURE
        replay.tracker.notePossibleNpDeparture()
        replay.screen.fault = Fault.NONE
        replay.screen.taps.clear()
        val before = replay.screen.opened.toList()
        assertFailsWith<AutoBattle.BattleExitException> { replay.battle.performBattle() }
        assertTrue(!replay.tracker.hasDeclaredNpForm(TeamSlot.A))
        assertEquals(before, replay.screen.opened)
        assertTrue(replay.screen.taps.isEmpty())
        assertEquals(1, replay.tracker.checkImages.getValue(TeamSlot.A).checkImage.size)
    }

    @Test
    fun provisionalFormSurvivesWaveChangesAndDeathCuesWithoutOwnerDeparture() {
        val replay = Replay("a14^1!qb,#,&1qab,#,&1qab")
        replay.battle.performBattle()
        replay.screen.transformed = true
        replay.screen.duringCards = false
        replay.screen.wave = 2
        replay.battle.performBattle()
        assertTrue(replay.tracker.hasDeclaredNpForm(TeamSlot.A))
        assertEquals(1, replay.state.stage)
        replay.screen.duringCards = false
        // The cue may be an enemy's death: first all allies visible, then all HUD is absent.
        replay.tracker.notePossibleNpDeparture()
        replay.screen.fault = Fault.PROVISIONAL_ALLY_HIDDEN
        replay.tracker.notePossibleNpDeparture()
        assertTrue(replay.tracker.hasDeclaredNpForm(TeamSlot.A))
        replay.screen.fault = Fault.ALL_HUD_GONE
        replay.tracker.notePossibleNpDeparture()
        assertTrue(replay.tracker.hasDeclaredNpForm(TeamSlot.A))
        replay.screen.fault = Fault.NONE
        replay.screen.wave = 3
        replay.battle.performBattle()
        assertEquals(2, replay.state.stage)
        assertTrue(replay.tracker.hasDeclaredNpForm(TeamSlot.A))
        assertEquals(
            listOf(
                "skill:a", "target:1", "attack", "np", "face:1", "face:5",
                "attack", "face:1", "face:2", "face:5",
                "attack", "face:1", "face:2", "face:5",
            ),
            replay.screen.taps,
        )
        replay.battle.resetState()
        assertTrue(!replay.tracker.hasDeclaredNpForm(TeamSlot.A))
    }

    @Test
    fun attackTransitionFailureCannotAuthorizeANpOrFollowUpCard() {
        for (command in listOf("a14^1!qb", "a14^1")) {
            val replay = Replay(command)
            replay.screen.startRun(Fault.ATTACK_NOT_OPEN)
            val error = assertFailsWith<AutoBattle.BattleExitException> { replay.battle.performBattle() }
            val reason = assertIs<AutoBattle.ExitReason.NpTransformationUnverified>(error.reason)
            assertEquals("^1:ATTACK_SCREEN", reason.expected)
            assertEquals(listOf("skill:a", "target:1", "attack"), replay.screen.taps)
            assertEquals(3, replay.screen.handsRead.distinct().size)
            assertTrue(replay.screen.npFrames.isEmpty())
            assertTrue(!replay.tracker.awaitingNp)
        }
    }

    private fun checkContradictoryAttack(command: String) {
        val replay = Replay(command, realParser = true)
        val screen = replay.screen
        screen.startRun(Fault.ATTACK_NOT_OPEN)
        val error = assertFailsWith<AutoBattle.BattleExitException> { replay.battle.performBattle() }
        val reason = assertIs<AutoBattle.ExitReason.NpTransformationUnverified>(error.reason)
        assertEquals("^1:ATTACK_SCREEN", reason.expected)
        assertEquals(3, screen.snapshotsAfterTimeout.distinct().size)
        assertEquals(listOf("skill:a", "target:1", "attack"), screen.taps)
        assertTrue(screen.rawClicksAfterTimeout.isEmpty()) // Includes the unlabelled NP warning-close tap.
        assertTrue(!replay.tracker.awaitingNp)
        assertEquals(0, replay.state.turn)
    }

    @Test
    fun explicitQbRejectsCompleteHandWhileBattleMenuPersists() = checkContradictoryAttack("a14^1!qb")

    @Test
    fun plainTransformRejectsCompleteHandWhileBattleMenuPersists() = checkContradictoryAttack("a14^1")

    private fun checkRecoveredAttack(command: String, secondFace: String) {
        val replay = Replay(command, realParser = true)
        val screen = replay.screen
        screen.startRun(Fault.ATTACK_NOT_OPEN)
        screen.idleSnapshotsAfterTimeout = 1
        // Q moves from face 5 to face 4 in the new snapshot; reusing the old plan is invalid.
        screen.secondAttackHand = "BBAQA"
        replay.battle.performBattle()
        assertEquals(2, screen.snapshotsAfterTimeout.distinct().size)
        val healthy = screen.snapshotsAfterTimeout.last()
        assertEquals(setOf(healthy), screen.npFrames)
        assertEquals(List(4) { healthy }, screen.rawClicksAfterTimeout) // NP, warning-close, two face cards.
        assertEquals(listOf("skill:a", "target:1", "attack", "np", "face:4", secondFace), screen.taps)
        assertTrue(replay.tracker.awaitingNp)
    }

    @Test
    fun explicitQbResumesOnceFromFreshHandAfterBattleMenuClears() = checkRecoveredAttack("a14^1!qb", "face:2")

    @Test
    fun plainTransformResumesOnceFromFreshHandAfterBattleMenuClears() = checkRecoveredAttack("a14^1", "face:3")

    @Test
    fun healthyAttackKeepsRealParserCardOrderForBothTransformCommands() {
        for ((command, secondFace) in listOf("a14^1!qb" to "face:2", "a14^1" to "face:3")) {
            val replay = Replay(command, realParser = true)
            replay.battle.performBattle()
            assertEquals(listOf("skill:a", "target:1", "attack", "np", "face:5", secondFace), replay.screen.taps)
            assertTrue(replay.tracker.awaitingNp)
        }
    }

    @Test
    fun failingInfoCloseReleasesTheCapturedNewFaceAndNpImageWithoutAnotherCloseOrAttack() {
        for (transformed in listOf(false, true)) {
            val replay = Replay()
            if (transformed) replay.battle.performBattle()
            val initialPatterns = replay.screen.capturedPatterns.size
            replay.screen.transformed = transformed
            replay.screen.duringCards = false
            replay.screen.failInfoClose = true
            replay.screen.taps.clear()
            assertFailsWith<InputRejected> { replay.battle.performBattle() }
            val newCaptures = replay.screen.capturedPatterns.drop(initialPatterns)
            val form = if (transformed) "new-form" else "old-form"
            val face = newCaptures.single { it.first == "face:$form" }.second
            val type = newCaptures.single { it.first == Images.NpArts.name }.second
            verify(exactly = 1) { face.close() }
            verify(exactly = 1) { type.close() }
            assertEquals(1, replay.screen.failedInfoCloses)
            assertTrue(replay.screen.taps.isEmpty())
            assertTrue(!replay.tracker.hasDeclaredNpForm(TeamSlot.A))
        }
    }

    @Test
    fun realParserAndMarkerClassifierRetakeSyntheticHandBeforeArmingOnOneFrame() {
        val replay = Replay(realParser = true)
        replay.screen.startRun(Fault.REAL_PARSER_MARK_DELAY)
        replay.battle.performBattle()
        // Production color parsing, owner matching and rim decision execute. Optical inputs
        // are synthesized by the fake Pattern/Region API, not actual OpenCV or game pixels.
        assertEquals(listOf("skill:a", "target:1", "attack", "np", "face:5", "face:2"), replay.screen.taps)
        assertEquals(2, replay.screen.markerFrames.distinct().size)
        assertEquals(4, replay.screen.markerFrames.size)
        assertEquals(setOf(replay.screen.markerFrames.last()), replay.screen.npFrames)
    }

    @Test
    fun namedAlliesStillPresentWhileProvisionalTargetStaysAbsentRevokesEvenIfTheFaceReturnsLater() {
        val replay = provisionalAfterTwoTurns()
        replay.screen.fault = Fault.TARGET_DEPARTURE
        replay.tracker.notePossibleNpDeparture()
        assertTrue(!replay.tracker.hasDeclaredNpForm(TeamSlot.A))
        // Once a real continuity gap is seen, later matching pixels cannot silently repair ownership.
        replay.screen.fault = Fault.NONE
        assertFailsWith<AutoBattle.BattleExitException> { replay.battle.performBattle() }
        assertTrue(replay.screen.taps.isEmpty())
        assertTrue(TeamSlot.A !in replay.tracker.faceCardsGroupedByServant(true))
    }
}
