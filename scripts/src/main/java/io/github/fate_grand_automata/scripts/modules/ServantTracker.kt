package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.Images
import io.github.fate_grand_automata.scripts.ScriptLog
import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.enums.SpamEnum
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.fate_grand_automata.scripts.models.NPUsage
import io.github.fate_grand_automata.scripts.models.OrderChangeMember
import io.github.fate_grand_automata.scripts.models.ServantTarget
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.fate_grand_automata.scripts.models.skills
import io.github.fate_grand_automata.scripts.models.toFieldSlot
import io.github.fate_grand_automata.scripts.prefs.IBattleConfig
import io.github.lib_automata.Pattern
import io.github.lib_automata.Region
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

    private val declaredOwners = skillCommand.stages.flatten().flatten()
        .filterIsInstance<AutoSkillAction.Atk>().mapNotNull { it.npTransformOwner }.toSet()

    private val servantQueue = mutableListOf<TeamSlot>()
    private val _deployed = mutableMapOf<FieldSlot, TeamSlot>()
    val deployed: Map<FieldSlot, TeamSlot> = _deployed

    // A changed portrait can mean a transformation or a replacement. Never certify an inferred identity.
    private val strictUnverifiedTeamSlots = mutableSetOf<TeamSlot>()

    private data class PendingNpTransformation(
        val ticket: NpTransformationTicket,
        var sawDeparture: Boolean = false,
        var unresolvedGap: Boolean = false,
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

    private val npRefreshedForms = mutableSetOf<TeamSlot>()

    /**
     * An explicitly declared NP and stable changed HUD can support same-run continuation,
     * but cannot prove that an unseen substitute is the same person. Keep that observation
     * out of the ordinary identity cache and tie it to the exact recorded roster/field slot.
     * Any observed departure or lineup change invalidates it; never transfer it to a reserve.
     */
    private data class DeclaredNpForm(
        val ticket: NpTransformationTicket,
        val portrait: Pattern,
        val face: Pattern,
        var unresolvedGap: Boolean = false,
    ) : AutoCloseable {
        override fun close() {
            portrait.close()
            face.close()
        }
    }

    private val declaredNpForms = mutableMapOf<TeamSlot, DeclaredNpForm>()

    private fun declaredForm(owner: TeamSlot): DeclaredNpForm? = declaredNpForms[owner]?.takeIf { form ->
        form.ticket.roster == deployed && deployed[form.ticket.slot] == owner &&
            owner !in strictUnverifiedTeamSlots
    }

    internal fun hasDeclaredNpForm(owner: TeamSlot): Boolean = declaredForm(owner) != null

    private fun revokeDeclaredForms() {
        declaredNpForms.forEach { (owner, form) ->
            strictUnverifiedTeamSlots += owner
            transformedNpCardTypes.remove(owner)
            changedNpCardTypes.remove(owner)
            npCardTypesToReadAgain.remove(owner)
            form.close()
        }
        declaredNpForms.clear()
    }

    private fun portraitsFor(owner: TeamSlot): List<Pattern> =
        checkImages[owner]?.checkImage.orEmpty() + listOfNotNull(declaredForm(owner)?.portrait)

    private fun facesFor(owner: TeamSlot): List<Pattern> =
        faceCardImages[owner].orEmpty() + listOfNotNull(declaredForm(owner)?.face)

    private fun currentFaces(owner: TeamSlot): List<Pattern> {
        val faces = facesFor(owner)
        return if (owner in npRefreshedForms) {
            listOfNotNull(faces.getOrNull(if (owner in transformedServants) 1 else 0))
        } else {
            faces
        }
    }

    private fun matchingPortraits(region: Region, minimum: Double): Set<TeamSlot> =
        checkImages.keys.filterTo(mutableSetOf()) { owner ->
            portraitsFor(owner).any { region.exists(it, similarity = minimum) }
        }

    fun nextRun() {
        npRefreshedForms.clear()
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
        if (teamSlot in declaredNpForms) revokeDeclaredForms()
        npRefreshedForms -= teamSlot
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

        var face: Pattern? = null
        var npImage: Pattern? = null
        var published = false
        try {
            readDetailsDialog(slot) {
                face = locations.battle.servantDetailsFaceCardRegion.getPattern("Face $teamSlot")
                npImage = locations.battle.servantNpCardTypeRegion.getPattern("NP type $teamSlot")
            }

            val npCardType = detectNpCardType(teamSlot, requireNotNull(npImage))
            faceCardImages.getOrPut(teamSlot) { mutableListOf() }.add(requireNotNull(face))
            published = true

            // Give the battle screen time to settle after the dialog closes.
            250.milliseconds.wait()
            return npCardType
        } finally {
            npImage?.close()
            if (!published) face?.close()
        }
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
        if (declaredOwners.isNotEmpty()) {
            checkDeclaredSlot(slot)
            return
        }
        // If a servant is not present, that means none are left in the backline
        if (!locations.battle.servantPresentRegion(slot)
                .exists(images[Images.ServantExist], similarity = 0.70)
        ) {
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
        val isDifferentServant = if (teamSlot in npRefreshedForms) {
            // A later, undeclared reversion is not the same as another witnessed NP. It may be a replacement.
            val currentForm = if (teamSlot in transformedServants) 1 else 0
            checkImage.getOrNull(currentForm)?.let {
                !region.exists(it, similarity = maxOf(0.8, prefs.platformPrefs.minSimilarity))
            }
                ?: true
        } else {
            checkImage.none { it in region }
        }
        val isSupport = isSupport(slot)
        val wasSupport = supportSlot == teamSlot

        // New run with different support
        if (wasSupport && isSupport && isDifferentServant) {
            // Marker configurations capture a fresh roster each run; this change is within a quest.
            if (skillCommand.usesNpTransformation) strictUnverifiedTeamSlots += teamSlot
            forgetFaceCard(teamSlot)
            init(teamSlot, slot)
        } else if (isDifferentServant || (!skillCommand.usesNpTransformation && wasSupport != isSupport)) {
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

    /** In a marked quest never pop a reserve, forget a contender, or record a replacement
     * on a blurred HUD. Explicit order changes still update the tracked roster themselves.
     */
    private fun checkDeclaredSlot(slot: FieldSlot) {
        val owner = deployed[slot] ?: return
        val known = portraitsFor(owner).takeIf { it.isNotEmpty() }
        val activeTarget = owner in declaredOwners
        if (activeTarget && owner in strictUnverifiedTeamSlots) lineupFailure(slot)
        var replacement: TeamSlot? = null
        var sawReplacement = false
        val seen = observeFrames {
            if (images[Images.BattleScreen] !in locations.battle.screenCheckRegion ||
                !locations.battle.servantPresentRegion(slot).exists(images[Images.ServantExist], similarity = 0.70)
            ) {
                replacement = null
                return@observeFrames null
            }
            val region = locations.battle.servantChangeCheckRegion(slot)
            val minimum = maxOf(0.8, prefs.platformPrefs.minSimilarity)
            val matches = matchingPortraits(region, minimum)
            val provisional = declaredForm(owner)
            if (provisional?.unresolvedGap == true) {
                if (matches != setOf(owner)) lineupFailure(slot)
                provisional.unresolvedGap = false
            }
            val different = matches.filter { it != owner }
            if (different.isNotEmpty()) {
                // A previously observed reserve at the head of the upstream queue can positively
                // identify a replacement ally. Never consume the queue just because no face matched.
                val next = servantQueue.firstOrNull()
                if (activeTarget || next == null || next in declaredOwners || matches != setOf(next)) {
                    lineupFailure(slot)
                }
                sawReplacement = true
                if (replacement != next) {
                    replacement = next
                    return@observeFrames null
                }
                return@observeFrames next
            }
            if (sawReplacement) lineupFailure(slot)
            val eligible = if (owner in npRefreshedForms) {
                listOfNotNull(known?.getOrNull(if (owner in transformedServants) 1 else 0))
            } else {
                known
            }
            // Upstream skills address current field positions. A physically present,
            // non-target ally need not match a small HUD portrait after every animation.
            owner.takeIf {
                !activeTarget || eligible == null || eligible.any { region.exists(it, similarity = minimum) }
            }
        }
        if (seen == null) {
            if (known == null || activeTarget || sawReplacement) lineupFailure(slot)
            // An unreadable ally is still on our candidate list: do not erase their face or
            // relabel anyone. A never-acquired contender must still be enrolled before Attack.
            return
        }
        if (seen != owner) {
            // The old provisional forms cannot survive a new lineup even when this reserve is known.
            if (declaredNpForms.isNotEmpty()) lineupFailure(slot)
            servantQueue.removeAt(0)
            _deployed[slot] = seen
            strictUnverifiedTeamSlots += owner
            init(seen, slot)
        } else if (known == null) {
            init(owner, slot)
        }
    }

    private fun lineupFailure(slot: FieldSlot): Nothing {
        revokeDeclaredForms()
        throw AutoBattle.BattleExitException(
            AutoBattle.ExitReason.NpTransformationUnverified(
                declaredOwners.joinToString("/") { "^${it.position}" } + ":ROSTER[P${slot.position}]",
            ),
        )
    }

    /** Only observations may be retried. Request a snapshot each time; never replay an actor/turn/command. */
    private fun <T : Any> observeFrames(read: () -> T?): T? {
        repeat(3) { attempt ->
            if (attempt != 0) 250.milliseconds.wait()
            useSameSnapIn(read)?.let { return it }
        }
        return null
    }

    private fun <T : Any> observeNp(owner: TeamSlot, stage: NpCheckStage, read: () -> T?): T =
        observeFrames(read) ?: npTransformFailure(owner, stage)

    /** FGO repositions target buttons with the number of deployed servants. Resolve the
     * physical layout on ONE idle frame before executing any command, not inside its tap loop.
     * No extra delay on a readable frame. Portrait ambiguity and an empty slot are distinct.
     */
    private fun verifySkillLayout(stage: Int, turn: Int) {
        val all = deployed.keys
        val required = mutableSetOf<FieldSlot>()
        fun target(t: ServantTarget?) {
            if (t == ServantTarget.A || t == ServantTarget.B || t == ServantTarget.C ||
                t == ServantTarget.Left || t == ServantTarget.Right
            ) {
                required += all
            }
        }
        for (action in skillCommand[stage, turn]) {
            when (action) {
                is AutoSkillAction.ServantSkill -> {
                    required += FieldSlot.list.first { action.skill in it.skills() }
                    action.targets.forEach(::target)
                }

                is AutoSkillAction.MasterSkill -> target(action.target)

                is AutoSkillAction.CommandSpell -> target(action.target)

                is AutoSkillAction.OrderChange -> required += all

                else -> Unit
            }
        }
        // Dynamic skill spam may select a target after the scripted actions.
        if (battleConfig.spam.any { member ->
                member.skills.any { it.spam != SpamEnum.None && stage + 1 in it.waves }
            }
        ) {
            required += all
        }
        if (required.isEmpty()) return
        var missing = required.first()
        observeFrames {
            if (images[Images.BattleScreen] !in locations.battle.screenCheckRegion) return@observeFrames null
            val absent = required.firstOrNull {
                !locations.battle.servantPresentRegion(it).exists(images[Images.ServantExist], similarity = 0.70)
            }
            if (absent != null) missing = absent
            Unit.takeIf { absent == null }
        } ?: lineupFailure(missing)
    }

    fun beginTurn(stage: Int = 0, turn: Int = 0) {
        npCardTypesToReadAgain.beginTurn()
        FieldSlot.list.forEach {
            check(it)
        }

        if (declaredOwners.isNotEmpty()) verifySkillLayout(stage, turn)

        // An NP type changed by a skill reverts when the skill's effect ends
        FieldSlot.list
            .filter { needsNpCardTypeRead(it) }
            .forEach { refreshNpCardType(it) }
    }

    private fun npTransformFailure(owner: TeamSlot, stage: NpCheckStage): Nothing {
        revokeDeclaredForms()
        throw AutoBattle.BattleExitException(
            AutoBattle.ExitReason.NpTransformationUnverified("^${owner.position}:${stage.name}"),
        )
    }

    val awaitingNp: Boolean get() = pendingNpTransformation?.armedAt != null
    val needsNpDepartureCheck: Boolean get() = awaitingNp || declaredNpForms.isNotEmpty()

    fun abandonNpTransformation() {
        pendingNpTransformation = null
        revokeDeclaredForms()
    }

    /** Limit this opt-in wait even if an NP tap never initiated the turn. Never fill with a third face card. */
    fun checkNpTransformationTimeout() {
        val pending = pendingNpTransformation ?: return
        val armedAt = pending.armedAt ?: return
        if (armedAt.elapsedNow() > 120.seconds) {
            val owner = pending.ticket.owner
            abandonNpTransformation()
            npTransformFailure(owner, NpCheckStage.TIMEOUT)
        }
    }

    // One screenshot. A known reserve reappearing in the target slot is a replacement, not a new form.
    private fun readNpField(): NpField = FieldSlot.list.filter { slot ->
        locations.battle.servantPresentRegion(slot).exists(images[Images.ServantExist], similarity = 0.70)
    }.associateWith { slot ->
        val region = locations.battle.servantChangeCheckRegion(slot)
        val minimum = maxOf(0.8, prefs.platformPrefs.minSimilarity)
        matchingPortraits(region, minimum)
    }

    /** Ordinary battle screen, after skills/order changes and before pressing Attack. */
    fun prepareNpTransformation(npUsage: NPUsage) {
        val owner = npUsage.npTransformOwner ?: return
        if (pendingNpTransformation != null || prefs.useRootForScreenshots || prefs.useShizuku ||
            prefs.skipServantFaceCardCheck || owner in strictUnverifiedTeamSlots ||
            currentFaces(owner).isEmpty()
        ) {
            npTransformFailure(owner, NpCheckStage.ROSTER)
        }
        val slot = npUsage.nps.single().toFieldSlot()
        val ticket =
            NpTransformationTicket.fromRoster(slot, owner, deployed) ?: npTransformFailure(owner, NpCheckStage.ROSTER)
        // Never exclude a missing contender to make the NP/face winner appear unique.
        if (deployed != ticket.roster || deployed.values.any { currentFaces(it).isEmpty() }) {
            npTransformFailure(owner, NpCheckStage.ROSTER)
        }
        observeNp(owner, NpCheckStage.BEFORE_ATTACK) {
            if (images[Images.BattleScreen] !in locations.battle.screenCheckRegion) return@observeNp null
            val field = readNpField()
            if (ticket.contradicts(field)) npTransformFailure(owner, NpCheckStage.ROSTER)
            Unit.takeIf { ticket.canPrepare(field, strictQb = npUsage.aokoNpQb) }
        }
        pendingNpTransformation = PendingNpTransformation(ticket)
    }

    /** Confirm the expected NP portrait on the command screen before selecting any face cards or NPs. */
    fun armNpTransformation(npUsage: NPUsage, actualNps: Set<CommandCard.NP>) {
        val owner = npUsage.npTransformOwner ?: return
        if (!useSameSnapIn { tryArmNpOnCurrentFrame(npUsage, actualNps) }) {
            npTransformFailure(owner, NpCheckStage.NP_FACE)
        }
    }

    /** Caller owns the same snapshot as the accepted hand. Only an optical miss is retryable. */
    internal fun tryArmNpOnCurrentFrame(npUsage: NPUsage, actualNps: Set<CommandCard.NP>): Boolean {
        val owner = requireNotNull(npUsage.npTransformOwner)
        val pending = pendingNpTransformation ?: npTransformFailure(owner, NpCheckStage.NP_FACE)
        val np = npUsage.nps.single()
        if (pending.armedAt != null || pending.ticket.owner != owner || pending.ticket.slot != np.toFieldSlot() ||
            deployed != pending.ticket.roster || actualNps != setOf(np)
        ) {
            npTransformFailure(owner, NpCheckStage.NP_FACE)
        }
        val scores = deployed.values.associateWith { servant ->
            currentFaces(servant).maxOfOrNull { pattern ->
                locations.attack.servantNPMatchRegion(np).find(pattern, 0.5)?.score ?: 0.0
            } ?: 0.0
        }
        val winner = strictOwnerFromScores(scores, maxOf(0.8, prefs.npCardDetectionSimilarity))
        if (winner == null) return false
        if (winner != owner) npTransformFailure(owner, NpCheckStage.NP_FACE)
        pending.armedAt = TimeSource.Monotonic.markNow()
        return true
    }

    /** A gap beside a named ally or an ambiguous target needs a continuity check. A new,
     * unknown face is not proof of the old owner's return. Frames with no visible ally
     * cannot by themselves imply death. Called during bounded recovery and the outer battle loop.
     */
    private fun observeDeparture(pending: PendingNpTransformation, field: NpField) {
        val ticket = pending.ticket
        val target = field[ticket.slot]
        // Conflicting identities during animation must not be erased by a later unknown face.
        // An owner among the matches still needs a unique, roster-consistent return.
        if (target != null && target.any { it != ticket.owner }) {
            if (ticket.owner in target) {
                pending.unresolvedGap = true
            } else {
                pending.sawDeparture = true
            }
            return
        }
        if (target == null) {
            if (field.any { (pos, matches) -> matches == setOf(ticket.roster[pos]) }) {
                if (pending.unresolvedGap) pending.sawDeparture = true
                pending.unresolvedGap = true
            }
        } else if (pending.unresolvedGap) {
            if (target != setOf(ticket.owner) || ticket.contradicts(field)) pending.sawDeparture = true
            pending.unresolvedGap = false
        }
    }

    /** A reduced count of visible HUDs is only a cue to observe, not a death determination. */
    private fun observeDeclaredDeparture(field: NpField): Boolean {
        for ((owner, form) in declaredNpForms) {
            val ticket = form.ticket
            if (ticket.roster != deployed || ticket.contradicts(field)) return true
            val target = field[ticket.slot]
            if (target == null) {
                // All HUDs may be invisible during a transition. Require a visible known ally
                // beside the missing target, not merely an animation or another hidden ally.
                if (field.any { (pos, matches) -> pos != ticket.slot && matches == setOf(ticket.roster[pos]) }) {
                    if (form.unresolvedGap) return true
                    form.unresolvedGap = true
                }
            } else if (form.unresolvedGap) {
                if (target != setOf(owner)) return true
                form.unresolvedGap = false
            }
        }
        return false
    }

    fun notePossibleNpDeparture() {
        val pending = pendingNpTransformation
        fun observe(field: NpField) {
            if (observeDeclaredDeparture(field)) {
                revokeDeclaredForms()
                // No resolving a now-invalid provisional owner's pending transformation.
                if (pending != null) pending.sawDeparture = true
            }
            if (pending != null) observeDeparture(pending, field)
        }
        // Use the caller's accepted observation first. Only unresolved target continuity warrants
        // one additional snapshot; losing every HUD or an ally alone does not prove retirement.
        observe(readNpField())
        if ((pending?.unresolvedGap == true && !pending.sawDeparture) ||
            declaredNpForms.values.any { it.unresolvedGap }
        ) {
            250.milliseconds.wait()
            useSameSnapIn { observe(readNpField()) }
        }
    }

    /** The first stable battle screen after the explicit NP, before ordinary replacement detection. */
    fun resolvePendingNpTransformation() {
        val pending = pendingNpTransformation ?: return
        val ticket = pending.ticket
        val owner = ticket.owner
        val slot = ticket.slot
        if (deployed != ticket.roster || owner in strictUnverifiedTeamSlots || pending.sawDeparture ||
            pending.armedAt == null
        ) {
            npTransformFailure(owner, NpCheckStage.DEPARTURE)
        }
        val portraits = portraitsFor(owner)
        if (portraits.isEmpty()) npTransformFailure(owner, NpCheckStage.ROSTER)
        val oldForm = if (owner in transformedServants) 1 else 0
        val newForm = 1 - oldForm
        val region = locations.battle.servantChangeCheckRegion(slot)
        val minimum = maxOf(0.8, prefs.platformPrefs.minSimilarity)
        fun validScreen(): Boolean {
            val field = readNpField()
            observeDeparture(pending, field)
            if (pending.sawDeparture) npTransformFailure(owner, NpCheckStage.DEPARTURE)
            if (images[Images.BattleScreen] !in locations.battle.screenCheckRegion) return false
            if (ticket.contradicts(field)) npTransformFailure(owner, NpCheckStage.DEPARTURE)
            if (!ticket.canRefresh(
                    field,
                    true,
                    pending.sawDeparture,
                    learning = portraits.getOrNull(newForm) == null,
                )
            ) {
                return false
            }
            val old = portraits.getOrNull(oldForm) ?: return false
            if (region.exists(old, similarity = minimum)) return false
            return portraits.getOrNull(newForm)?.let { region.exists(it, similarity = minimum) } != false
        }
        val portrait = stableNpPortrait(owner, region, minimum, ::validScreen)
        var published = false
        try {
            if (portraits.getOrNull(newForm) == null) {
                // Open INFO once. Keep captures local until a positive NP type and the same HUD return.
                var capturedFace: Pattern? = null
                var capturedNp: Pattern? = null
                try {
                    readDetailsDialog(slot) {
                        useSameSnapIn {
                            capturedFace = locations.battle.servantDetailsFaceCardRegion.getPattern("Face $owner")
                            capturedNp = locations.battle.servantNpCardTypeRegion.getPattern("NP type $owner")
                        }
                    }
                    val type = detectNpCardType(owner, requireNotNull(capturedNp))
                        ?: npTransformFailure(owner, NpCheckStage.INFO)
                    250.milliseconds.wait()
                    observeNp(owner, NpCheckStage.INFO) {
                        Unit.takeIf { validScreen() && region.exists(portrait, similarity = minimum) }
                    }
                    declaredNpForms[owner] = DeclaredNpForm(ticket, portrait, requireNotNull(capturedFace))
                    transformedNpCardTypes[owner] = type
                    published = true
                } finally {
                    capturedNp?.close()
                    if (!published) capturedFace?.close()
                }
            } else if (facesFor(owner).size <= newForm ||
                (if (newForm == 1) transformedNpCardTypes else npCardTypes)[owner] == null
            ) {
                npTransformFailure(owner, NpCheckStage.INFO)
            }
            if (newForm == 1) transformedServants += owner else transformedServants -= owner
        } finally {
            if (!published) portrait.close()
        }
        pendingNpTransformation = null
        npRefreshedForms += owner
        changedNpCardTypes.remove(owner)
        npCardTypesToReadAgain.remove(owner)
    }

    /** Require consecutive qualifying frames; a transient overlay cannot become a permanent anchor.
     * Each attempt requests a new snapshot, and never taps or mutates the roster.
     */
    private fun stableNpPortrait(
        owner: TeamSlot,
        region: Region,
        minimum: Double,
        validScreen: () -> Boolean,
    ): Pattern {
        var candidate: Pattern? = null
        try {
            repeat(4) { index ->
                if (index != 0) 250.milliseconds.wait()
                val matches = useSameSnapIn {
                    val valid = validScreen()
                    val previous = candidate
                    if (valid && previous != null && region.exists(previous, similarity = minimum)) {
                        true
                    } else {
                        previous?.close()
                        candidate = null
                        if (valid) candidate = region.getPattern("NP transition")
                        false
                    }
                }
                if (matches) return requireNotNull(candidate).also { candidate = null }
            }
        } finally {
            candidate?.close()
        }
        npTransformFailure(owner, NpCheckStage.AFTER_NP)
    }

    fun orderChanged(starting: OrderChangeMember.Starting, sub: OrderChangeMember.Sub) {
        val hadProvisionalForm = declaredNpForms.isNotEmpty()
        abandonNpTransformation()
        val startingSlot = when (starting) {
            OrderChangeMember.Starting.A -> FieldSlot.A
            OrderChangeMember.Starting.B -> FieldSlot.B
            OrderChangeMember.Starting.C -> FieldSlot.C
        }
        if (hadProvisionalForm) lineupFailure(startingSlot)
        val subIndex = sub.autoSkillCode - OrderChangeMember.Sub.A.autoSkillCode

        if (declaredOwners.isNotEmpty() && (subIndex !in servantQueue.indices || deployed[startingSlot] == null)) {
            lineupFailure(startingSlot)
        }
        if (subIndex in servantQueue.indices) {
            deployed[startingSlot]?.let { swapOut ->
                val incoming = servantQueue[subIndex]
                // Only used as evidence for strict mode. Do not alter upstream normal order-change behavior.
                if (declaredOwners.isNotEmpty()) {
                    val known = checkImages[incoming]?.checkImage
                    if (known.isNullOrEmpty() || swapOut in strictUnverifiedTeamSlots ||
                        incoming in strictUnverifiedTeamSlots
                    ) {
                        lineupFailure(startingSlot)
                    }
                    // A skill sequence can continue as soon as this returns. Verify before touching
                    // either roster or opening INFO; a future prepare() would be too late.
                    val minimum = maxOf(0.8, prefs.platformPrefs.minSimilarity)
                    observeFrames {
                        if (images[Images.BattleScreen] !in locations.battle.screenCheckRegion ||
                            !locations.battle.servantPresentRegion(
                                startingSlot,
                            ).exists(images[Images.ServantExist], similarity = 0.70)
                        ) {
                            return@observeFrames null
                        }
                        val region = locations.battle.servantChangeCheckRegion(startingSlot)
                        val matches = checkImages.filterValues { data ->
                            data.checkImage.any { region.exists(it, similarity = minimum) }
                        }.keys
                        Unit.takeIf { matches == setOf(incoming) }
                    } ?: lineupFailure(startingSlot)
                } else if (skillCommand.usesStrictOwner || skillCommand.usesServantColors) {
                    val region = locations.battle.servantChangeCheckRegion(startingSlot)
                    val outgoingKnown = checkImages[swapOut]?.checkImage.orEmpty()
                    val incomingKnown = checkImages[incoming]?.checkImage.orEmpty()
                    val verified = useSameSnapIn {
                        val changed = outgoingKnown.isNotEmpty() && outgoingKnown.none { it in region }
                        val conflicts = checkImages.any { (other, info) ->
                            other != incoming && info.checkImage.any { it in region }
                        }
                        changed && !conflicts && (incomingKnown.isEmpty() || incomingKnown.any { it in region })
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
        // Provisional faces may not escape via the ordinary best-of-weak-matches or support-label path.
        if (strictOwner || declaredNpForms.isNotEmpty() ||
            npRefreshedForms.any { it in strictUnverifiedTeamSlots }
        ) {
            return strictFaceCardsGroupedByServant()
        }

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
        if (candidates.size != deployed.size || candidates.any { currentFaces(it).isEmpty() }) return emptyMap()
        val minimum = maxOf(0.8, prefs.platformPrefs.minSimilarity)
        return CommandCard.Face.list.mapNotNull { card ->
            // Match the support portrait as well; a support label alone is not ownership evidence.
            val scores = candidates.associateWith { servant ->
                currentFaces(servant).maxOfOrNull { image ->
                    locations.attack.servantMatchRegion(card).find(image, 0.5)?.score ?: 0.0
                } ?: 0.0
            }
            val winner = strictOwnerFromScores(scores, minimum)
            if (winner == null && declaredNpForms.keys.any { (scores[it] ?: 0.0) >= minimum }) {
                // A positive provisional match with no unique winner is ambiguity, not a transient absent face.
                val provisional = declaredNpForms.values.first()
                lineupFailure(provisional.ticket.slot)
            }
            if (winner == null) return@mapNotNull null
            if (winner in strictUnverifiedTeamSlots) return@mapNotNull null
            winner to card
        }.groupBy({ it.first }, { it.second })
    }

    fun npCardsDetectedUsingServantFaces(): Set<CommandCard.NP> {
        if (prefs.skipServantFaceCardCheck || npRefreshedForms.any { it in strictUnverifiedTeamSlots }) {
            return emptySet()
        }

        val npCards = CommandCard.NP.list.toSet()
        val deployedServants = if (declaredNpForms.isEmpty()) {
            faceCardImages.filterKeys { it in deployed.values }
        } else {
            deployed.values.associateWith(::currentFaces).filterValues { it.isNotEmpty() }
        }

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
        val provisional = declaredForm(teamSlot)
        if (provisional != null) {
            // A known positive old or provisional form may be selected, but do not turn the
            // provisional face into an unrestricted normal registration via the skill path.
            val region = locations.battle.servantChangeCheckRegion(fieldSlot)
            val minimum = maxOf(0.8, prefs.platformPrefs.minSimilarity)
            useSameSnapIn {
                if (matchingPortraits(region, minimum) != setOf(teamSlot)) lineupFailure(fieldSlot)
                val original = checkImages[teamSlot]?.checkImage?.firstOrNull() ?: lineupFailure(fieldSlot)
                val base = region.exists(original, similarity = minimum)
                val alternate = region.exists(provisional.portrait, similarity = minimum)
                if (base == alternate) lineupFailure(fieldSlot)
                if (alternate) transformedServants += teamSlot else transformedServants -= teamSlot
            }
            return
        }
        val checkImage = checkImages[teamSlot]?.checkImage ?: return
        val portraitRegion = locations.battle.servantChangeCheckRegion(fieldSlot)

        // checkImage[0] is the form the Servant entered the field in, checkImage[1] the other form once known
        val originalForm = checkImage.first()
        val otherForm = checkImage.getOrNull(1)

        if (otherForm == null) {
            if (portraitRegion.exists(originalForm)) return

            checkImage.add(portraitRegion.getPattern("Servant $teamSlot transformed"))
            transformedServants += teamSlot

            initFaceCard(teamSlot, fieldSlot, addAnotherImage = true)
                ?.let { transformedNpCardTypes[teamSlot] = it }
            return
        }

        useSameSnapIn {
            when {
                portraitRegion.exists(otherForm) -> transformedServants += teamSlot
                portraitRegion.exists(originalForm) -> transformedServants -= teamSlot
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
