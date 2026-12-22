package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.Images
import io.github.fate_grand_automata.scripts.ScriptLog
import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.fate_grand_automata.scripts.models.NPUsage
import io.github.fate_grand_automata.scripts.models.OrderChangeMember
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.fate_grand_automata.scripts.models.skills
import io.github.fate_grand_automata.scripts.models.toFieldSlot
import io.github.fate_grand_automata.scripts.prefs.IBattleConfig
import io.github.lib_automata.Pattern
import io.github.lib_automata.dagger.ScriptScope
import javax.inject.Inject
import kotlin.collections.mapValues
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

@ScriptScope
class ServantTracker @Inject constructor(
    api: IFgoAutomataApi,
    private val battleConfig: IBattleConfig,
    private val skillCommand: AutoSkillCommand,
) : IFgoAutomataApi by api,
    AutoCloseable {

    private val servantQueue = mutableListOf<TeamSlot>()
    private val _deployed = mutableMapOf<FieldSlot, TeamSlot>()
    val deployed: Map<FieldSlot, TeamSlot> = _deployed

    // A changed portrait can mean a transformation or a replacement. Never certify an inferred identity.
    private val strictUnverifiedTeamSlots = mutableSetOf<TeamSlot>()

    private data class PendingNpTransformation(
        val ticket: NpTransformationTicket,
        val alternate: Pattern?,
        var armedAt: TimeMark? = null,
    )
    private var pendingNpTransformation: PendingNpTransformation? = null

    /**
     * Servants like Mélusine and Ptolemaios change their NP type when they transform with their skill,
     * so the NP type is tracked per form: [npCardTypes] for the form the Servant entered the field in,
     * [transformedNpCardTypes] for the other form, and [transformedServants] for who is currently in the other form.
     */
    private val npCardTypes = mutableMapOf<TeamSlot, CardTypeEnum>()
    private val transformedNpCardTypes = mutableMapOf<TeamSlot, CardTypeEnum>()
    private val transformedServants = mutableSetOf<TeamSlot>()

    /**
     * NP types changed by a skill for a limited time (e.g. Emiya's or BB Dubai's skill with a choice).
     * They take precedence over the type of the form until a read confirms the form's type again.
     */
    private val changedNpCardTypes = mutableMapOf<TeamSlot, CardTypeEnum>()

    /**
     * Tracks when to reopen each Servant's details. A readable counter delays the next check
     * until the banner should expire. While waiting, planning continues to use the last known type.
     */
    private val npCardTypesToReadAgain = NpCardTypeRechecks()

    private val currentNpLineup = CurrentNpLineup()
    private val verifiedNpAlternates = mutableSetOf<TeamSlot>()

    fun confirmCurrentNpLineup() = currentNpLineup.confirm()

    fun expireNpLineupConfirmation() = currentNpLineup.clear()

    fun nextRun() {
        expireNpLineupConfirmation()
        verifiedNpAlternates.clear()
        // A prior run's INFO face or learned alternate is not current identity evidence.
        // Leave upstream caching unchanged for configurations without an explicit NP marker.
        if (skillCommand.usesNpTransformation) {
            close()
            supportSlot = null
            npCardTypes.clear()
            transformedNpCardTypes.clear()
        }
        abandonNpTransformation()
        strictUnverifiedTeamSlots.clear()
        servantQueue.clear()
        servantQueue.addAll(
            listOf(TeamSlot.D, TeamSlot.E, TeamSlot.F),
        )

        _deployed.clear()
        _deployed.putAll(
            mapOf(
                FieldSlot.A to TeamSlot.A,
                FieldSlot.B to TeamSlot.B,
                FieldSlot.C to TeamSlot.C,
            ),
        )

        // Every run starts with all Servants in the form they entered the field in
        transformedServants.clear()
        changedNpCardTypes.clear()
        npCardTypesToReadAgain.clear()
    }

    data class TeamSlotData(val checkImage: MutableList<Pattern>, val skills: List<Pattern>) : AutoCloseable {
        override fun close() {
            checkImage.forEach { it.close() }
            skills.forEach { it.close() }
        }
    }

    val checkImages = mutableMapOf<TeamSlot, TeamSlotData>()
    private var supportSlot: TeamSlot? = null

    private val faceCardImages = mutableMapOf<TeamSlot, MutableList<Pattern>>()

    private val npSplashImages = mapOf(
        CardTypeEnum.Buster to images[Images.NpBuster],
        CardTypeEnum.Arts to images[Images.NpArts],
        CardTypeEnum.Quick to images[Images.NpQuick],
    )

    init {
        nextRun()
    }

    fun getNpCardType(teamSlot: TeamSlot): CardTypeEnum =
        changedNpCardTypes[teamSlot] ?: formNpCardType(teamSlot) ?: CardTypeEnum.Unknown

    private fun formNpCardType(teamSlot: TeamSlot): CardTypeEnum? = formNpCardTypes(teamSlot)[teamSlot]

    private fun formNpCardTypes(teamSlot: TeamSlot) =
        if (teamSlot in transformedServants) transformedNpCardTypes else npCardTypes

    override fun close() {
        abandonNpTransformation()
        checkImages.values.forEach { it.close() }
        faceCardImages.values.flatten().forEach { it.close() }
        checkImages.clear()
        faceCardImages.clear()
    }

    private fun init(teamSlot: TeamSlot, slot: FieldSlot) {
        messages.log(
            ScriptLog.ServantEnteredSlot(
                servant = teamSlot,
                slot = slot,
            ),
        )

        var isSupport = false
        // use same screenshot for support + face detection
        useSameSnapIn {
            isSupport = isSupport(slot)

            if (teamSlot !in checkImages || isSupport) {
                checkImages[teamSlot]?.close()
                checkImages[teamSlot] = TeamSlotData(
                    checkImage = mutableListOf(
                        locations.battle.servantChangeCheckRegion(slot)
                            .getPattern("Servant $teamSlot"),
                    ),
                    skills = slot.skills().mapIndexed { index, it ->
                        locations.battle.imageRegion(it)
                            .getPattern("Servant $teamSlot S${index + 1}")
                    },
                )
            }
        }

        if (supportSlot == null && isSupport) {
            supportSlot = teamSlot
        }

        // Supports also get a face card, so that their NP type is known
        // Don't useSameSnapIn here, since we open a dialog
        initFaceCard(teamSlot, slot)?.let { npCardTypes[teamSlot] = it }
    }

    /**
     * Compares the NP area of the Servant details dialog with the Buster/Arts/Quick splash images.
     * Logs a warning with all scores if no type matches.
     *
     * @return The best matching type, or null if none matches.
     */
    private fun detectNpCardType(teamSlot: TeamSlot, npImage: Pattern): CardTypeEnum? {
        // Similarity 0 returns the best score even when it is too low, so the warning can show it
        val scores = npSplashImages
            .mapValues { (_, splashImage) -> npImage.find(splashImage, 0.0)?.score ?: 0.0 }

        val npCardType = scores
            .filterValues { it >= prefs.npCardTypeSimilarity }
            .maxByOrNull { it.value }
            ?.key

        if (npCardType == null) {
            messages.log(ScriptLog.NpCardTypeNotDetected(teamSlot, scores, prefs.npCardTypeSimilarity))
        }

        return npCardType
    }

    /**
     * Drops the cached face card and NP types of [teamSlot], so that the next [initFaceCard] captures them again.
     */
    private fun forgetFaceCard(teamSlot: TeamSlot) {
        verifiedNpAlternates -= teamSlot
        faceCardImages.remove(teamSlot)?.forEach { it.close() }
        npCardTypes.remove(teamSlot)
        transformedNpCardTypes.remove(teamSlot)
        transformedServants.remove(teamSlot)
        changedNpCardTypes.remove(teamSlot)
        npCardTypesToReadAgain.remove(teamSlot)
    }

    /**
     * Captures the face card of the Servant in [slot] from their details dialog.
     *
     * @param addAnotherImage Capture even if [teamSlot] already has a face card, for a second form.
     * @return The NP type shown in the details dialog, or null if nothing was captured or no type matched.
     */
    private fun initFaceCard(teamSlot: TeamSlot, slot: FieldSlot, addAnotherImage: Boolean = false): CardTypeEnum? {
        if (prefs.skipServantFaceCardCheck || (!addAnotherImage && teamSlot in faceCardImages)) {
            return null
        }

        val (image, npImage) = readDetailsDialog(slot) {
            locations.battle.servantDetailsFaceCardRegion.getPattern("Face $teamSlot") to
                locations.battle.servantNpCardTypeRegion.getPattern("NP type $teamSlot")
        }

        faceCardImages.getOrPut(teamSlot) { mutableListOf() }
            .add(image)

        val npCardType = npImage.use { detectNpCardType(teamSlot, it) }

        // Give the battle screen time to settle after the dialog closes.
        250.milliseconds.wait()

        return npCardType
    }

    /**
     * Opens the details dialog of the Servant in [slot] on its INFO tab, runs [read] and closes the dialog again.
     * Waits for the INFO tab to render before [read] captures the screen.
     */
    private fun <T> readDetailsDialog(slot: FieldSlot, read: () -> T): T {
        locations.battle.servantOpenDetailsClick(slot).click()
        locations.battle.servantDetailsInfoClick.click()

        prefs.servantDetailsWait.wait()

        val result = read()

        locations.battle.extraInfoWindowCloseClick.click()

        return result
    }

    /**
     * Reads the NP type of the Servant in [fieldSlot] again from their details dialog, after a skill that lets
     * the player choose an option, such as Emiya's or BB Dubai's, which can change the NP type without changing the portrait.
     *
     * A type that differs from the form's is kept in [changedNpCardTypes] and checked next turn.
     * If the banner hides the type, its turn counter schedules the next read. An unreadable
     * counter means retry next turn. Checks end when a read confirms or establishes the form's type.
     */
    fun refreshNpCardType(fieldSlot: FieldSlot) {
        // Only Chain Priority plans around the NP type. Any wave may use it, so the type has to stay current.
        if (prefs.skipServantFaceCardCheck || battleConfig.useChainPriority.none { it }) return
        // An unrecognized Servant has no NP type to plan around
        val teamSlot = _deployed[fieldSlot]?.takeUnless { it is TeamSlot.Unknown } ?: return

        val (npCardType, remainingTurns) = readDetailsDialog(fieldSlot) {
            useSameSnapIn {
                val type = locations.battle.servantNpCardTypeRegion.getPattern("NP type $teamSlot")
                    .use { detectNpCardType(teamSlot, it) }
                // Read the small banner digit on the same frame only if the splash was unreadable.
                val turns = if (type == null) {
                    parseNpChangeTurns(
                        locations.battle.servantNpChangeTurnsRegion.detectText(upscale = true),
                    )
                } else {
                    null
                }
                type to turns
            }
        }

        // Give the battle screen time to settle after the dialog closes.
        250.milliseconds.wait()

        val formTypes = formNpCardTypes(teamSlot)
        val formType = formTypes[teamSlot]
        // The change banner covers the NP read region during the effect, so a readable type
        // can fill in a missing baseline for the current form.
        val confirmedType = confirmedFormNpCardType(npCardType, formType)
        if (confirmedType != null) {
            if (formType == null) formTypes[teamSlot] = confirmedType
            changedNpCardTypes.remove(teamSlot)
            npCardTypesToReadAgain.remove(teamSlot)
        } else {
            if (npCardType != null) changedNpCardTypes[teamSlot] = npCardType
            npCardTypesToReadAgain.schedule(teamSlot, remainingTurns ?: 1)
        }
    }

    /**
     * Marks the NP type of the Servant in [fieldSlot] to be read again (see [npCardTypesToReadAgain]),
     * when it may have changed but couldn't be read now. The last known type is used until then.
     */
    fun npCardTypeMayHaveChanged(fieldSlot: FieldSlot) {
        if (prefs.skipServantFaceCardCheck || battleConfig.useChainPriority.none { it }) return
        val teamSlot = _deployed[fieldSlot]?.takeUnless { it is TeamSlot.Unknown } ?: return

        // No dialog was available after the skill. Read at the next opportunity, including Order Change.
        npCardTypesToReadAgain.schedule(teamSlot, 0)
    }

    private fun needsNpCardTypeRead(fieldSlot: FieldSlot): Boolean {
        val teamSlot = _deployed[fieldSlot] ?: return false
        return npCardTypesToReadAgain.isDue(teamSlot)
    }

    private fun check(slot: FieldSlot) {
        // If a servant is not present, that means none are left in the backline
        if (!locations.battle.servantPresentRegion(slot)
                .exists(images[Images.ServantExist], similarity = 0.70)
        ) {
            expireNpLineupConfirmation()
            _deployed.remove(slot)
            servantQueue.clear()
            return
        }

        val teamSlot = deployed[slot] ?: return
        if (teamSlot is TeamSlot.Unknown) return

        val checkImage = checkImages[teamSlot]?.checkImage

        if (checkImage == null) {
            init(teamSlot, slot)
            return
        }

        val region = locations.battle.servantChangeCheckRegion(slot)
        val isDifferentServant = if (teamSlot in verifiedNpAlternates) {
            // A later, undeclared reversion is not the same as another witnessed NP. It may be a replacement.
            val candidates = checkImage.mapIndexed { index, image ->
                KnownPortraitForm(teamSlot, index) to (region.find(image, 0.5)?.score ?: 0.0)
            }.toMap()
            val currentForm = if (teamSlot in transformedServants) 1 else 0
            classifyPortrait(candidates, maxOf(0.8, prefs.platformPrefs.minSimilarity)) !=
                PortraitEvidence.Known(KnownPortraitForm(teamSlot, currentForm))
        } else {
            checkImage.none { it in region }
        }
        val isSupport = isSupport(slot)
        val wasSupport = supportSlot == teamSlot

        // New run with different support
        if (isDifferentServant || wasSupport != isSupport) expireNpLineupConfirmation()
        if (wasSupport && isSupport && isDifferentServant) {
            // Marker configurations capture a fresh roster each run; this change is within a quest.
            if (skillCommand.usesNpTransformation) strictUnverifiedTeamSlots += teamSlot
            forgetFaceCard(teamSlot)
            init(teamSlot, slot)
        } else if (isDifferentServant || (wasSupport != isSupport)) {
            strictUnverifiedTeamSlots += teamSlot
            val newTeamSlot = servantQueue.removeFirstOrNull()
            if (newTeamSlot != null) strictUnverifiedTeamSlots += newTeamSlot

            if (newTeamSlot != null) {
                _deployed[slot] = newTeamSlot
                init(newTeamSlot, slot)
            } else {
                // Something has gone wrong with matching servants, a servant is present but we don't know which one
                _deployed[slot] = TeamSlot.Unknown

                messages.log(
                    ScriptLog.ServantEnteredSlot(
                        servant = TeamSlot.Unknown,
                        slot = slot,
                    ),
                )
            }
        }
    }

    fun beginTurn() {
        currentNpLineup.beginTurn()
        resolvePendingNpTransformation()
        npCardTypesToReadAgain.beginTurn()
        FieldSlot.list.forEach {
            check(it)
        }

        // An NP type changed by a skill reverts when the skill's effect ends
        FieldSlot.list
            .filter { needsNpCardTypeRead(it) }
            .forEach { refreshNpCardType(it) }
    }

    private fun npTransformFailure(owner: TeamSlot): Nothing = throw AutoBattle.BattleExitException(
        AutoBattle.ExitReason.NpTransformationUnverified("^${owner.position}"),
    )

    val awaitingNpTransformation: Boolean get() = pendingNpTransformation?.armedAt != null

    fun abandonNpTransformation() {
        pendingNpTransformation?.alternate?.close()
        pendingNpTransformation = null
    }

    /** Limit this opt-in wait even if an NP tap never initiated the turn. Never fill with a third face card. */
    fun checkNpTransformationTimeout() {
        val pending = pendingNpTransformation ?: return
        val armedAt = pending.armedAt ?: return
        if (armedAt.elapsedNow() > 120.seconds) {
            val owner = pending.ticket.owner
            abandonNpTransformation()
            npTransformFailure(owner)
        }
    }

    // All reads for a single observation use one screenshot, never a mix of animation frames.
    private fun readNpIdentityFrame(
        alternate: Pair<TeamSlot, Pattern>? = null,
        beforeTemplate: Pattern? = null,
        expectedSlot: FieldSlot? = null,
    ): NpIdentityFrame {
        if (images[Images.BattleScreen] !in locations.battle.screenCheckRegion) {
            return NpIdentityFrame(false, emptyMap(), emptySet())
        }
        val minimum = maxOf(0.8, prefs.platformPrefs.minSimilarity)
        val present = FieldSlot.list.filter {
            locations.battle.servantPresentRegion(it).exists(images[Images.ServantExist], similarity = 0.70)
        }
        if (beforeTemplate != null) {
            val ranks = present.map { slot ->
                slot to (locations.battle.servantChangeCheckRegion(slot).find(beforeTemplate, 0.5)?.score ?: 0.0)
            }.sortedByDescending { it.second }
            val top = ranks.firstOrNull()
            if (top?.first != expectedSlot || top == null || top.second < minimum ||
                ranks.any { !it.second.isFinite() } ||
                (ranks.size > 1 && top.second - ranks[1].second <= 0.05)
            ) {
                return NpIdentityFrame(false, emptyMap(), emptySet())
            }
        }
        val portraits = present.associateWith { slot ->
            val region = locations.battle.servantChangeCheckRegion(slot)
            val scores = checkImages.entries.flatMap { (owner, images) ->
                images.checkImage.mapIndexed { index, image ->
                    KnownPortraitForm(owner, index) to (region.find(image, 0.5)?.score ?: 0.0)
                }
            }.toMap().toMutableMap()
            alternate?.let { (owner, pattern) ->
                scores[KnownPortraitForm(owner, 1)] = region.find(pattern, 0.5)?.score ?: 0.0
            }
            classifyPortrait(scores, minimum)
        }
        return NpIdentityFrame(true, portraits, present.filter { isSupport(it) }.toSet())
    }

    /** Runs on the ordinary battle screen, after skills/order change but before the Attack button. */
    fun prepareNpTransformation(npUsage: NPUsage) {
        val owner = npUsage.npTransformOwner ?: return
        if (pendingNpTransformation != null || prefs.useRootForScreenshots || prefs.useShizuku ||
            prefs.skipServantFaceCardCheck || prefs.treatSupportLikeOwnServant
        ) {
            npTransformFailure(owner)
        }
        val slot = npUsage.nps.single().toFieldSlot()
        val knownForms = checkImages[owner]?.checkImage?.size ?: npTransformFailure(owner)
        if (knownForms !in 1..2 || faceCardImages[owner].orEmpty().size != knownForms ||
            (knownForms == 2 && owner !in verifiedNpAlternates)
        ) {
            npTransformFailure(owner)
        }
        // The user explicitly pairs two local portrait crops. First confirm the supplied pre-form
        // against the actual declared owner, and keep the alternate provisional until observed.
        val pair = if (knownForms == 1) images.loadLocalNpFormTemplates(owner) ?: npTransformFailure(owner) else null
        val alternate = pair?.second
        var retained = false
        try {
            val roster = deployed.toMap()
            val expectedSupport = roster.filterValues { it == supportSlot }.keys
            val provisional = alternate?.let { owner to it }
            val first = useSameSnapIn { readNpIdentityFrame(provisional, pair?.first, slot) }
            250.milliseconds.wait()
            val second = useSameSnapIn { readNpIdentityFrame(provisional, pair?.first, slot) }
            val ticket = prepareTransformation(
                owner,
                slot,
                roster,
                strictUnverifiedTeamSlots,
                expectedSupport,
                listOf(first, second),
                2,
                confirmedUniqueLineup = currentNpLineup.take() && pair != null,
            ) ?: npTransformFailure(owner)
            pendingNpTransformation = PendingNpTransformation(ticket, alternate)
            retained = true
        } finally {
            pair?.first?.close()
            if (!retained) alternate?.close()
        }
    }

    /** Confirm the expected NP portrait on the command screen before selecting any face cards or NPs. */
    fun armNpTransformation(npUsage: NPUsage, actualNps: Set<CommandCard.NP>) {
        val owner = npUsage.npTransformOwner ?: return
        val pending = pendingNpTransformation ?: npTransformFailure(owner)
        val np = npUsage.nps.single()
        if (pending.armedAt != null || pending.ticket.owner != owner || pending.ticket.slot != np.toFieldSlot() ||
            deployed[pending.ticket.slot] != owner || actualNps != setOf(np)
        ) {
            npTransformFailure(owner)
        }
        val winner = useSameSnapIn {
            val scores = faceCardImages.mapValues { (_, patterns) ->
                patterns.maxOfOrNull { pattern ->
                    locations.attack.servantNPMatchRegion(np).find(pattern, 0.5)?.score ?: 0.0
                } ?: 0.0
            }
            strictOwnerFromScores(scores, maxOf(0.8, prefs.npCardDetectionSimilarity))
        }
        if (winner != owner) npTransformFailure(owner)
        pending.armedAt = TimeSource.Monotonic.markNow()
    }

    fun resolvePendingNpTransformation() {
        val pending = pendingNpTransformation ?: return
        pendingNpTransformation = null
        val ticket = pending.ticket
        val owner = ticket.owner
        var retained = false
        try {
            if (prefs.useRootForScreenshots || prefs.useShizuku || prefs.skipServantFaceCardCheck ||
                prefs.treatSupportLikeOwnServant || deployed[ticket.slot] != owner || owner in strictUnverifiedTeamSlots
            ) {
                npTransformFailure(owner)
            }
            val alternate = pending.alternate?.let { owner to it }
            val first = useSameSnapIn { readNpIdentityFrame(alternate) }
            250.milliseconds.wait()
            val second = useSameSnapIn { readNpIdentityFrame(alternate) }
            val decision = resolveTransformation(ticket, listOf(first, second), pending.armedAt != null)
            if (decision !is NpTransformationDecision.Known) npTransformFailure(owner)
            if (decision.index == 1 && pending.alternate != null) {
                // The local alternate is now positively matched. Capture the live INFO face to
                // associate it with cards, and recheck the battle portrait after closing INFO.
                var face: Pattern? = null
                try {
                    val (newFace, npImage) = readDetailsDialog(ticket.slot) {
                        useSameSnapIn {
                            locations.battle.servantDetailsFaceCardRegion.getPattern("NP form face $owner") to
                                locations.battle.servantNpCardTypeRegion.getPattern("NP form color $owner")
                        }
                    }
                    face = newFace
                    val type = npImage.use { detectNpCardType(owner, it) } ?: npTransformFailure(owner)
                    val known = checkImages[owner]?.checkImage ?: npTransformFailure(owner)
                    val faces = faceCardImages[owner] ?: npTransformFailure(owner)
                    if (known.size != 1 || faces.size != 1) npTransformFailure(owner)
                    if (faceCardImages.filterKeys { it != owner }.values.flatten().any {
                            newFace.findBestMatch(it, maxOf(0.8, prefs.platformPrefs.minSimilarity)) != null
                        }
                    ) {
                        npTransformFailure(owner)
                    }
                    250.milliseconds.wait()
                    val recheck = useSameSnapIn { readNpIdentityFrame(alternate) }
                    if (recheck != second) npTransformFailure(owner)
                    known.add(pending.alternate)
                    faces.add(newFace)
                    transformedNpCardTypes[owner] = type
                    verifiedNpAlternates += owner
                    retained = true
                } finally {
                    if (!retained) face?.close()
                }
            }
            if (decision.index == 0) transformedServants -= owner else transformedServants += owner
            changedNpCardTypes.remove(owner)
            npCardTypesToReadAgain.remove(owner)
        } finally {
            if (!retained) pending.alternate?.close()
        }
    }

    fun orderChanged(starting: OrderChangeMember.Starting, sub: OrderChangeMember.Sub) {
        expireNpLineupConfirmation()
        val startingSlot = when (starting) {
            OrderChangeMember.Starting.A -> FieldSlot.A
            OrderChangeMember.Starting.B -> FieldSlot.B
            OrderChangeMember.Starting.C -> FieldSlot.C
        }
        val subIndex = sub.autoSkillCode - OrderChangeMember.Sub.A.autoSkillCode

        if (subIndex in servantQueue.indices) {
            deployed[startingSlot]?.let { swapOut ->
                val incoming = servantQueue[subIndex]
                // Only used as evidence for strict mode. Do not alter upstream normal order-change behavior.
                if (skillCommand.usesStrictOwner || skillCommand.usesServantColors ||
                    skillCommand.usesNpTransformation
                ) {
                    val region = locations.battle.servantChangeCheckRegion(startingSlot)
                    val outgoingKnown = checkImages[swapOut]?.checkImage.orEmpty()
                    val incomingKnown = checkImages[incoming]?.checkImage.orEmpty()
                    val verified = useSameSnapIn {
                        outgoingKnown.isNotEmpty() && outgoingKnown.none { it in region } &&
                            incomingKnown.isNotEmpty() && incomingKnown.any { it in region }
                    }
                    if (!verified) {
                        strictUnverifiedTeamSlots += swapOut
                        strictUnverifiedTeamSlots += incoming
                    }
                }
                _deployed[startingSlot] = incoming
                servantQueue[subIndex] = swapOut

                check(startingSlot)

                // beginTurn() only runs NP type re-checks for the Servants on the field at that time,
                // so a Servant brought in here with a changed type or a due re-check is read now
                if (needsNpCardTypeRead(startingSlot)) {
                    refreshNpCardType(startingSlot)
                }
            }
        }
    }

    fun faceCardsGroupedByServant(strictOwner: Boolean = false): Map<TeamSlot, Collection<CommandCard.Face>> {
        if (strictOwner) return strictFaceCardsGroupedByServant()

        if (prefs.skipServantFaceCardCheck) {
            return emptyMap()
        }

        val cardsRemaining = CommandCard.Face.list.toMutableSet()
        val result = mutableMapOf<TeamSlot, Set<CommandCard.Face>>()

        supportSlot?.let { supportSlot ->
            if (supportSlot in deployed.values) {
                val matched = cardsRemaining.filter { card ->
                    images[Images.Support] in locations.attack.supportCheckRegion(card)
                }.toSet()

                cardsRemaining -= matched
                result[supportSlot] = matched
            }
        }

        // If no card has the support label (e.g. hidden by too many buffs), match the support by its face instead
        val isSupportFound = result[supportSlot].orEmpty().isNotEmpty()

        val ownedServants = faceCardImages
            .filterKeys { (!isSupportFound || it != supportSlot) && it in deployed.values }
        cardsRemaining
            .groupBy { card ->
                // find the best matching Servant which isn't the support
                ownedServants
                    .mapValues { (_, images) ->
                        images.maxOf { image ->
                            locations.attack.servantMatchRegion(card)
                                .find(image, 0.5)?.score ?: 0.0
                        }
                    }
                    .filterValues { it > 0.0 }
                    .maxByOrNull { it.value }
                    ?.key
            }
            .filterKeys { it != null }
            .entries
            .associateTo(result) { (key, value) -> key!! to value.toSet() }

        result.forEach { (servant, cards) ->
            messages.log(
                ScriptLog.CardsBelongToServant(
                    cards,
                    servant,
                    isSupport = servant == supportSlot,
                ),
            )
        }

        return result
    }

    /** No inherited best-of-weak-matches fallback for an explicitly owner-restricted attack. */
    private fun strictFaceCardsGroupedByServant(): Map<TeamSlot, Collection<CommandCard.Face>> {
        if (prefs.skipServantFaceCardCheck || TeamSlot.Unknown in deployed.values) return emptyMap()
        val candidates = deployed.values.toSet()
        if (candidates.size != deployed.size || candidates.any { faceCardImages[it].isNullOrEmpty() }) return emptyMap()
        val minimum = maxOf(0.8, prefs.platformPrefs.minSimilarity)
        return CommandCard.Face.list.mapNotNull { card ->
            // Match the support portrait as well; a support label alone is not ownership evidence.
            val scores = candidates.associateWith { servant ->
                val faces = faceCardImages.getValue(servant)
                val eligible = if (servant in verifiedNpAlternates) {
                    listOfNotNull(faces.getOrNull(if (servant in transformedServants) 1 else 0))
                } else {
                    faces
                }
                eligible.maxOfOrNull { image ->
                    locations.attack.servantMatchRegion(card).find(image, 0.5)?.score ?: 0.0
                } ?: 0.0
            }
            val winner = strictOwnerFromScores(scores, minimum) ?: return@mapNotNull null
            if (winner in strictUnverifiedTeamSlots) return@mapNotNull null
            val supportTagged = locations.attack.supportCheckRegion(card).exists(images[Images.Support])
            if (supportTagged && winner != supportSlot) return@mapNotNull null
            winner to card
        }.groupBy({ it.first }, { it.second })
    }

    fun npCardsDetectedUsingServantFaces(): Set<CommandCard.NP> {
        if (prefs.skipServantFaceCardCheck) {
            return emptySet()
        }

        val npCards = CommandCard.NP.list.toSet()
        val deployedServants = faceCardImages
            .filterKeys { it in deployed.values }

        val scores = npCards
            .map { npCard ->
                npCard to deployedServants
                    .filterKeys { it.toFieldSlot() == npCard.toFieldSlot() }
                    .mapValues { (_, images) ->
                        images.maxOf { image ->
                            // Searching at the configured similarity makes every value of the setting take effect
                            locations.attack.servantNPMatchRegion(npCard)
                                .find(image, prefs.npCardDetectionSimilarity)?.score ?: 0.0
                        }
                    }
                    .values
            }
        val result = scores
            .filter { (_, values) ->
                values.filter { it >= prefs.npCardDetectionSimilarity }.maxByOrNull { it } != null
            }
            .map { it.first }
            .toSet()

        return result
    }

    /**
     * Updates the form of the Servant in [fieldSlot] after a skill like Mélusine's or Ptolemaios's 3rd skill.
     * The form is read from the portrait, so a skill that was rejected (e.g. on cooldown) changes nothing.
     *
     * The first time the portrait changes, the other form's image is added to the existing one so both are
     * detected as the same Servant, and that form's face card and NP type are captured.
     */
    fun servantTransformed(fieldSlot: FieldSlot) {
        val teamSlot = _deployed[fieldSlot] ?: return
        val checkImage = checkImages[teamSlot]?.checkImage ?: return
        val portraitRegion = locations.battle.servantChangeCheckRegion(fieldSlot)

        // checkImage[0] is the form the Servant entered the field in, checkImage[1] the other form once known
        val originalForm = checkImage.first()
        val otherForm = checkImage.getOrNull(1)

        if (otherForm == null) {
            if (originalForm in portraitRegion) return

            // Upstream's skill path can observe an arbitrary new portrait. Preserve it for ordinary
            // planning, but never upgrade it to verified identity evidence in a marked NP configuration.
            if (skillCommand.usesNpTransformation) strictUnverifiedTeamSlots += teamSlot
            checkImage.add(portraitRegion.getPattern("Servant $teamSlot transformed"))
            transformedServants += teamSlot

            initFaceCard(teamSlot, fieldSlot, addAnotherImage = true)
                ?.let { transformedNpCardTypes[teamSlot] = it }
            return
        }

        useSameSnapIn {
            when {
                otherForm in portraitRegion -> transformedServants += teamSlot
                originalForm in portraitRegion -> transformedServants -= teamSlot
            }
        }
    }

    /**
     * Checks if the given [slot] is a Support Servant. Will always return `false` if "Treat Support like own Servant" is enabled.
     */
    private fun isSupport(slot: FieldSlot) = !prefs.treatSupportLikeOwnServant &&
        images[Images.ServantCheckSupport] in locations.battle.servantChangeSupportCheckRegion(slot)

    fun TeamSlot.toFieldSlot(): FieldSlot? = deployed
        .entries
        .firstOrNull { (_, teamSlot) -> teamSlot == this }
        ?.key
}
