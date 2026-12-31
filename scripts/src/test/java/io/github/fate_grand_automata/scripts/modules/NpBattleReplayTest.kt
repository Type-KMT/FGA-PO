package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.Images
import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.scripts.models.CardPriorityPerWave
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.fate_grand_automata.scripts.models.SpamConfigPerTeamSlot
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.fate_grand_automata.scripts.prefs.IBattleConfig
import io.github.lib_automata.Location
import io.github.lib_automata.Match
import io.github.lib_automata.Pattern
import io.github.lib_automata.Region
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration

/** Script-component replay, not an Android/OpenCV test. Only screen observations and taps are simulated. */
class NpBattleReplayTest {
    private class Screen : IFgoAutomataApi by mockk<IFgoAutomataApi>(relaxed = true) {
        private val keys = mutableMapOf<Pattern, String>()
        private val regions = mutableMapOf<Region, () -> String>()
        private val hudSlots = mutableMapOf<Region, FieldSlot>()
        private val openers = mutableMapOf<Location, FieldSlot>()
        var party = mutableMapOf(FieldSlot.A to "base", FieldSlot.B to "second", FieldSlot.C to "third")
        var faces = listOf("second", "super", "super", "third", "super")
        var colors = listOf(Images.Quick, Images.Arts, Images.Quick, Images.Buster, Images.Buster)
        var support: FieldSlot? = null
        var battleVisible = true
        val extraHudMatches = mutableMapOf<FieldSlot, Set<String>>()
        val infoOpened = mutableListOf<FieldSlot>()
        private var info: FieldSlot? = null
        var onCapture: () -> Unit = {}

        private fun key(pattern: Pattern) = keys[pattern]
        private fun pattern(key: String): Pattern = mockk<Pattern>(relaxed = true).also { keys[it] = key }

        private fun region(read: () -> String): Region = Region(0, 20 + regions.size, 1, 1).also { regions[it] = read }

        init {
            every { prefs.npCardTypeSimilarity } returns 0.8
            every { prefs.platformPrefs.minSimilarity } returns 0.8
            every { prefs.npCardDetectionSimilarity } returns 0.8
            for (id in Images.entries) {
                val template = pattern(id.name)
                every { images[id] } returns template
            }
            val idle = region { if (battleVisible) Images.BattleScreen.name else "" }
            every { locations.battle.screenCheckRegion } returns idle
            val infoFace = region { "face:" + party[info] }
            every { locations.battle.servantDetailsFaceCardRegion } returns infoFace
            val infoColor = region { Images.NpArts.name }
            every { locations.battle.servantNpCardTypeRegion } returns infoColor
            every { locations.battle.servantDetailsInfoClick } returns Location(0, 1)
            every { locations.battle.extraInfoWindowCloseClick } returns Location(0, 2)
            for (slot in FieldSlot.list) {
                val portrait = region { "hud:" + party[slot] }
                hudSlots[portrait] = slot
                every { locations.battle.servantChangeCheckRegion(slot) } returns portrait
                val present = region { if (slot in party) Images.ServantExist.name else "" }
                every { locations.battle.servantPresentRegion(slot) } returns present
                val badge = region { if (slot == support) Images.ServantCheckSupport.name else "" }
                every { locations.battle.servantChangeSupportCheckRegion(slot) } returns badge
                val open = Location(slot.position, 900)
                openers[open] = slot
                every { locations.battle.servantOpenDetailsClick(slot) } returns open
            }
            val np = region { "face:" + party[FieldSlot.A] }
            every { locations.attack.servantNPMatchRegion(CommandCard.NP.A) } returns np
            for (card in CommandCard.Face.list) {
                val face = region { "face:" + faces[card.index - 1] }
                every { locations.attack.servantMatchRegion(card) } returns face
                val label = region { colors[card.index - 1].name }
                every { locations.attack.typeRegion(card) } returns label
            }
        }

        override fun <T> useSameSnapIn(block: () -> T): T {
            onCapture()
            return block()
        }
        override fun Duration.wait(applyMultiplier: Boolean) = Unit
        override fun Location.click(times: Int) {
            openers[this]?.let {
                info = it
                infoOpened += it
            }
        }

        override fun Region.getPattern(tag: String): Pattern = pattern(regions[this]?.invoke() ?: "skill")
        override fun Region.contains(image: Pattern): Boolean {
            val expected = key(image)
            val extras = extraHudMatches[hudSlots[this]].orEmpty()
            return expected == regions[this]?.invoke() ||
                (expected?.startsWith("hud:") == true && expected.removePrefix("hud:") in extras)
        }
        override fun Region.contains(images: Collection<Pattern>): Boolean = images.any { it in this }
        override fun Region.exists(image: Pattern, timeout: Duration, similarity: Double?): Boolean = image in this
        override fun Region.find(pattern: Pattern, similarity: Double?): Match? =
            if (pattern in this) Match(this, 1.0) else null

        override fun Pattern.find(pattern: Pattern, similarity: Double?): Match? =
            if (key(this) == key(pattern)) Match(Region(0, 0, 1, 1), 1.0) else null
    }

    private val command = AutoSkillCommand.parse("4^1,&1qab")
    private fun usage(turn: Int) = (command[0, turn].last() as AutoSkillAction.Atk).toNPUsage()

    @Test
    fun repeatedRunsRefreshFromInfoAndTapOnlyDeclaredMembersQabWithoutLauncherInput() {
        val screen = Screen()
        val tracker = ServantTracker(screen, mockk(relaxed = true), command)
        val caster = mockk<Caster>(relaxed = true)
        val taps = mutableListOf<CommandCard>()
        every { caster.use(any<CommandCard.Face>()) } answers { taps += firstArg<CommandCard.Face>() }
        every { caster.use(any<CommandCard.NP>()) } answers { taps += firstArg<CommandCard.NP>() }
        val config = mockk<IBattleConfig>().apply {
            every { useServantPriority } returns emptyList()
            every { useChainPriority } returns emptyList()
            every { braveChains } returns emptyList()
            every { rearrangeCards } returns emptyList()
        }
        val card = Card(
            screen,
            tracker,
            mockk(relaxed = true),
            SpamConfigPerTeamSlot(emptyList()),
            caster,
            CardParser(screen, tracker),
            FaceCardPriority(CardPriorityPerWave.default, mockk()),
            config,
        )
        repeat(2) { round ->
            screen.support = if (round == 0) null else FieldSlot.A
            screen.party[FieldSlot.A] = "base"
            tracker.beginTurn()
            tracker.prepareNpTransformation(usage(0))
            screen.faces = listOf("second", "base", "base", "third", "base")
            card.clickTransformingAttack(usage(0))
            screen.party[FieldSlot.A] = "super"
            screen.faces = listOf("second", "super", "super", "third", "super")
            tracker.resolvePendingNpTransformation()
            tracker.beginTurn()
            val hand = card.readCommandCards(strictOwner = true, strictColors = true)
            assertEquals(listOf(TeamSlot.B, TeamSlot.A, TeamSlot.A, TeamSlot.C, TeamSlot.A), hand.map { it.servant })
            card.clickCommandCards(hand, usage(1))
            tracker.nextRun()
        }
        assertEquals(listOf(FieldSlot.A, FieldSlot.B, FieldSlot.C, FieldSlot.A).let { it + it }, screen.infoOpened)
        val oneRun = listOf(
            CommandCard.NP.A,
            CommandCard.Face.D,
            CommandCard.Face.E,
            CommandCard.Face.C,
            CommandCard.Face.B,
            CommandCard.Face.E,
        )
        assertEquals(oneRun + oneRun, taps)
        tracker.close()
    }

    @Test
    fun explicitQbThenTwoQabTurnsRelearnsTheTransformedMemberEveryRun() {
        val screen = Screen()
        val route = AutoSkillCommand.parse("4^1!qb,&1qab,&1qab")
        fun turn(index: Int) = (route[0, index].last() as AutoSkillAction.Atk).toNPUsage()
        val tracker = ServantTracker(screen, mockk(relaxed = true), route)
        val caster = mockk<Caster>(relaxed = true)
        val taps = mutableListOf<CommandCard>()
        every { caster.use(any<CommandCard.Face>()) } answers { taps += firstArg<CommandCard.Face>() }
        every { caster.use(any<CommandCard.NP>()) } answers { taps += firstArg<CommandCard.NP>() }
        val screenParser = CardParser(screen, tracker)
        var marked = 0
        val parser = spyk(screenParser)
        every { parser.parse(true, true, TeamSlot.A, false) } answers {
            // Only the marker is supplied. All five face/color/owner measurements use this attempt's frame.
            screenParser.parse(true, true, reportFailure = false).mapIndexed { i, c ->
                c.copy(swapMarked = if (screen.colors[i] == Images.Buster) i == marked else null)
            }
        }
        val card = Card(
            screen,
            tracker,
            mockk(relaxed = true),
            SpamConfigPerTeamSlot(emptyList()),
            caster,
            parser,
            mockk(),
            mockk(),
        )
        val a = Images.Arts
        val b = Images.Buster
        val q = Images.Quick
        val face = CommandCard.Face.list
        val expected = mutableListOf<CommandCard>()
        repeat(2) { round ->
            screen.support = if (round == 0) null else FieldSlot.A
            screen.party[FieldSlot.A] = "base"
            screen.faces = List(5) { "base" }
            screen.colors = if (round == 0) listOf(b, q, a, a, b) else listOf(a, b, q, a, b)
            tracker.beginTurn()
            tracker.prepareNpTransformation(turn(0))
            marked = if (round == 0) 0 else 4
            card.clickTransformingAttack(turn(0))
            expected += CommandCard.NP.A
            expected += if (round == 0) listOf(face[1], face[4]) else listOf(face[2], face[1])
            assertEquals(expected, taps)

            screen.party[FieldSlot.A] = "super"
            screen.faces = List(5) { "super" }
            listOf(listOf(a, q, a, a, b), listOf(a, b, q, a, a)).forEachIndexed { i, colors ->
                tracker.resolvePendingNpTransformation()
                tracker.beginTurn()
                screen.colors = colors
                val hand = card.readCommandCards(strictOwner = true, strictColors = true)
                assertEquals(List(5) { TeamSlot.A }, hand.map { it.servant })
                card.clickCommandCards(hand, turn(i + 1))
                expected += if (i == 0) listOf(face[1], face[0], face[4]) else listOf(face[2], face[0], face[1])
                assertEquals(expected, taps)
            }
            tracker.nextRun()
        }
        val infoPerRun = listOf(FieldSlot.A, FieldSlot.B, FieldSlot.C, FieldSlot.A)
        assertEquals(infoPerRun + infoPerRun, screen.infoOpened)
        tracker.close()
    }

    @Test
    fun observedDepartureIsNotLearnedAsAnNpForm() {
        val screen = Screen()
        val tracker = ServantTracker(screen, mockk(relaxed = true), command)
        tracker.beginTurn()
        tracker.prepareNpTransformation(usage(0))
        tracker.armNpTransformation(usage(0), setOf(CommandCard.NP.A))
        screen.party.remove(FieldSlot.A)
        tracker.notePossibleNpDeparture()
        screen.party[FieldSlot.A] = "replacement"
        assertFailsWith<AutoBattle.BattleExitException> { tracker.resolvePendingNpTransformation() }
        assertEquals(listOf(FieldSlot.A, FieldSlot.B, FieldSlot.C), screen.infoOpened)
        tracker.close()
    }

    @Test
    fun knownOtherInPendingNpSlotPreventsLearningALaterUnknownFace() {
        val screen = Screen()
        val tracker = ServantTracker(screen, mockk(relaxed = true), command)
        tracker.beginTurn()
        val roster = tracker.deployed.toMap()
        tracker.prepareNpTransformation(usage(0))
        tracker.armNpTransformation(usage(0), setOf(CommandCard.NP.A))
        assertTrue(tracker.awaitingNp)

        // A and C are visible during the animation; A's HUD positively matches the known B.
        screen.battleVisible = false
        screen.party[FieldSlot.A] = "second"
        screen.party.remove(FieldSlot.B)
        screen.useSameSnapIn { tracker.notePossibleNpDeparture() }

        // A now contains a present but unknown face. Two stable observations alone are not proof.
        screen.battleVisible = true
        screen.party[FieldSlot.A] = "unknown reserve"
        screen.party[FieldSlot.B] = "second"
        val failure = assertFailsWith<AutoBattle.BattleExitException> { tracker.resolvePendingNpTransformation() }
        assertEquals("^1:DEPARTURE", (failure.reason as AutoBattle.ExitReason.NpTransformationUnverified).expected)
        assertFalse(tracker.hasDeclaredNpForm(TeamSlot.A))
        assertEquals(1, tracker.checkImages.getValue(TeamSlot.A).checkImage.size)
        assertEquals(roster, tracker.deployed)
        assertEquals(listOf(FieldSlot.A, FieldSlot.B, FieldSlot.C), screen.infoOpened)
        tracker.close()
        assertFalse(tracker.awaitingNp)
    }

    private fun replayPendingPortraitConflict(
        targetPortrait: String,
        extraPortrait: String,
        ownerReturns: Boolean,
        insideRefresh: Boolean,
    ) {
        val screen = Screen()
        val tracker = ServantTracker(screen, mockk(relaxed = true), command)
        tracker.beginTurn()
        val roster = tracker.deployed.toMap()
        tracker.prepareNpTransformation(usage(0))
        tracker.armNpTransformation(usage(0), setOf(CommandCard.NP.A))
        assertTrue(tracker.awaitingNp)

        var captures = 0
        screen.onCapture = {
            val observation = captures++
            screen.extraHudMatches.clear()
            when (observation) {
                0 -> {
                    // Two visible HUDs and no idle screen: the target has two positive known matches.
                    screen.battleVisible = false
                    screen.party[FieldSlot.A] = targetPortrait
                    screen.party.remove(FieldSlot.B)
                    screen.extraHudMatches[FieldSlot.A] = setOf(extraPortrait)
                }

                1 -> {
                    // Either a positively identified return or an unresolved new face.
                    screen.battleVisible = !ownerReturns
                    screen.party[FieldSlot.A] = if (ownerReturns) "base" else "unknown reserve"
                    screen.party[FieldSlot.B] = "second"
                }

                else -> {
                    screen.battleVisible = true
                    screen.party[FieldSlot.A] = if (ownerReturns) "super" else "unknown reserve"
                }
            }
        }
        if (!insideRefresh) {
            screen.useSameSnapIn { tracker.notePossibleNpDeparture() }
        }

        if (ownerReturns) {
            tracker.resolvePendingNpTransformation()
            assertTrue(tracker.hasDeclaredNpForm(TeamSlot.A))
            assertFalse(tracker.awaitingNp)
            assertEquals(listOf(FieldSlot.A, FieldSlot.B, FieldSlot.C, FieldSlot.A), screen.infoOpened)
        } else {
            val failure = assertFailsWith<AutoBattle.BattleExitException> { tracker.resolvePendingNpTransformation() }
            assertEquals("^1:DEPARTURE", (failure.reason as AutoBattle.ExitReason.NpTransformationUnverified).expected)
            assertFalse(tracker.hasDeclaredNpForm(TeamSlot.A))
            assertEquals(listOf(FieldSlot.A, FieldSlot.B, FieldSlot.C), screen.infoOpened)
        }
        assertEquals(1, tracker.checkImages.getValue(TeamSlot.A).checkImage.size)
        assertEquals(roster, tracker.deployed)
        tracker.close()
        assertFalse(tracker.awaitingNp)
    }

    @Test
    fun twoKnownNonOwnersObservedDuringAnimationPreventUnknownFormRegistration() {
        replayPendingPortraitConflict("second", "third", ownerReturns = false, insideRefresh = false)
    }

    @Test
    fun ambiguousOwnerObservedDuringAnimationRequiresUniqueReturn() {
        replayPendingPortraitConflict("base", "second", ownerReturns = false, insideRefresh = false)
    }

    @Test
    fun uniqueOwnerReturnAfterAnimationAmbiguityAllowsActualTransformation() {
        replayPendingPortraitConflict("base", "second", ownerReturns = true, insideRefresh = false)
    }

    @Test
    fun twoKnownNonOwnersInNonIdleRefreshPreventUnknownFormRegistration() {
        replayPendingPortraitConflict("second", "third", ownerReturns = false, insideRefresh = true)
    }

    @Test
    fun ambiguousOwnerInNonIdleRefreshRequiresUniqueReturn() {
        replayPendingPortraitConflict("base", "second", ownerReturns = false, insideRefresh = true)
    }

    @Test
    fun uniqueOwnerReturnDuringRefreshAfterAmbiguityAllowsActualTransformation() {
        replayPendingPortraitConflict("base", "second", ownerReturns = true, insideRefresh = true)
    }

    @Test
    fun aMissingCompanionOrEntirelyHiddenHudIsNotAPositiveReplacement() {
        val screen = Screen()
        val tracker = ServantTracker(screen, mockk(relaxed = true), command)
        tracker.beginTurn()
        tracker.prepareNpTransformation(usage(0))
        tracker.armNpTransformation(usage(0), setOf(CommandCard.NP.A))
        screen.battleVisible = false
        screen.party.remove(FieldSlot.B)
        screen.useSameSnapIn { tracker.notePossibleNpDeparture() }
        screen.party.clear()
        screen.useSameSnapIn { tracker.notePossibleNpDeparture() }

        screen.battleVisible = true
        screen.party.putAll(mapOf(FieldSlot.A to "super", FieldSlot.B to "second", FieldSlot.C to "third"))
        tracker.resolvePendingNpTransformation()
        assertTrue(tracker.hasDeclaredNpForm(TeamSlot.A))
        assertFalse(tracker.awaitingNp)
        assertEquals(listOf(FieldSlot.A, FieldSlot.B, FieldSlot.C, FieldSlot.A), screen.infoOpened)
        assertEquals(1, tracker.checkImages.getValue(TeamSlot.A).checkImage.size)
        tracker.close()
    }

    @Test
    fun anObservedGapInsideRefreshDoesNotEnrollAnUnknownReplacement() {
        val screen = Screen()
        val tracker = ServantTracker(screen, mockk(relaxed = true), command)
        tracker.beginTurn()
        tracker.prepareNpTransformation(usage(0))
        tracker.armNpTransformation(usage(0), setOf(CommandCard.NP.A))
        var captures = 0
        screen.onCapture = {
            when (captures++) {
                0 -> screen.party.remove(FieldSlot.A)
                else -> screen.party[FieldSlot.A] = "unknown reserve"
            }
        }
        val error = assertFailsWith<AutoBattle.BattleExitException> { tracker.resolvePendingNpTransformation() }
        assertEquals(AutoBattle.ExitReason.NpTransformationUnverified::class, error.reason::class)
        assertEquals(2, captures)
        assertEquals(listOf(FieldSlot.A, FieldSlot.B, FieldSlot.C), screen.infoOpened)
        assertEquals(1, tracker.checkImages.getValue(TeamSlot.A).checkImage.size)
        tracker.close()
    }

    @Test
    fun positiveReturnOfOriginalOwnerAfterOneMissingFrameAllowsTheActualChange() {
        val screen = Screen()
        val tracker = ServantTracker(screen, mockk(relaxed = true), command)
        tracker.beginTurn()
        tracker.prepareNpTransformation(usage(0))
        tracker.armNpTransformation(usage(0), setOf(CommandCard.NP.A))
        var captures = 0
        screen.onCapture = {
            when (captures++) {
                0 -> screen.party.remove(FieldSlot.A)
                1 -> screen.party[FieldSlot.A] = "base"
                else -> screen.party[FieldSlot.A] = "super"
            }
        }
        tracker.resolvePendingNpTransformation()
        assertEquals(listOf(FieldSlot.A, FieldSlot.B, FieldSlot.C, FieldSlot.A), screen.infoOpened)
        assertEquals(1, tracker.checkImages.getValue(TeamSlot.A).checkImage.size)
        assertTrue(tracker.hasDeclaredNpForm(TeamSlot.A))
        tracker.close()
        assertFalse(tracker.hasDeclaredNpForm(TeamSlot.A))
    }

    @Test
    fun aDeclaredFormLivesOutsideTheOrdinaryCacheAndCannotReturnAfterAnObservedDeath() {
        val screen = Screen()
        val tracker = ServantTracker(screen, mockk(relaxed = true), command)
        tracker.beginTurn()
        tracker.prepareNpTransformation(usage(0))
        tracker.armNpTransformation(usage(0), setOf(CommandCard.NP.A))
        screen.party[FieldSlot.A] = "super"
        screen.faces = List(5) { "super" }
        tracker.resolvePendingNpTransformation()
        assertTrue(tracker.hasDeclaredNpForm(TeamSlot.A))
        assertEquals(1, tracker.checkImages.getValue(TeamSlot.A).checkImage.size)
        assertEquals(CommandCard.Face.list.toSet(), tracker.faceCardsGroupedByServant(true)[TeamSlot.A]?.toSet())

        // Missing companion with the provisional target still positively visible is not death.
        screen.party.remove(FieldSlot.B)
        tracker.notePossibleNpDeparture()
        assertTrue(tracker.hasDeclaredNpForm(TeamSlot.A))
        screen.party[FieldSlot.B] = "second"
        screen.party.remove(FieldSlot.A)
        tracker.notePossibleNpDeparture()
        assertFalse(tracker.hasDeclaredNpForm(TeamSlot.A))
        screen.party[FieldSlot.A] = "super"
        assertTrue(tracker.faceCardsGroupedByServant(true)[TeamSlot.A].isNullOrEmpty())
        screen.faces = List(5) { "base" }
        assertTrue(tracker.faceCardsGroupedByServant(false)[TeamSlot.A].isNullOrEmpty())
        assertTrue(tracker.npCardsDetectedUsingServantFaces().isEmpty())
        assertFailsWith<AutoBattle.BattleExitException> { tracker.beginTurn() }
        assertEquals(1, tracker.checkImages.getValue(TeamSlot.A).checkImage.size)
        assertEquals(listOf(FieldSlot.A, FieldSlot.B, FieldSlot.C, FieldSlot.A), screen.infoOpened)
        tracker.close()
    }

    @Test
    fun unobservedReplacementIsStillAnObservationNotAConfirmedOrdinaryIdentity() {
        // No observed departure: these mock observations are deliberately indistinguishable
        // from a true new form. The implementation contains the provisional entry, it does
        // not claim to distinguish the replacement from a transformation.
        val screen = Screen()
        val tracker = ServantTracker(screen, mockk(relaxed = true), command)
        tracker.beginTurn()
        tracker.prepareNpTransformation(usage(0))
        tracker.armNpTransformation(usage(0), setOf(CommandCard.NP.A))
        screen.party[FieldSlot.A] = "unknown reserve"
        tracker.resolvePendingNpTransformation()
        assertTrue(tracker.hasDeclaredNpForm(TeamSlot.A))
        assertEquals(1, tracker.checkImages.getValue(TeamSlot.A).checkImage.size)

        tracker.nextRun()
        assertFalse(tracker.hasDeclaredNpForm(TeamSlot.A))
        assertTrue(tracker.checkImages.isEmpty())
        tracker.close()
    }
}
