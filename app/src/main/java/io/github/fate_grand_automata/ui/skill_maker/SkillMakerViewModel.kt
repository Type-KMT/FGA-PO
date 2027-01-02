package io.github.fate_grand_automata.ui.skill_maker

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.fate_grand_automata.scripts.enums.SpamEnum
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.EnemyTarget
import io.github.fate_grand_automata.scripts.models.OrderChangeMember
import io.github.fate_grand_automata.scripts.models.ServantTarget
import io.github.fate_grand_automata.scripts.models.Skill
import io.github.fate_grand_automata.scripts.prefs.IPreferences

@HiltViewModel(assistedFactory = SkillMakerViewModel.Factory::class)
class SkillMakerViewModel @AssistedInject constructor(
    val prefs: IPreferences,
    val savedState: SavedStateHandle,
    @Assisted id: String,
) : ViewModel() {
    val battleConfig = prefs.forBattleConfig(id)

    @AssistedFactory
    interface Factory {
        fun create(id: String): SkillMakerViewModel
    }

    val navigation = mutableStateOf<SkillMakerNav>(SkillMakerNav.Main)

    private val storedState = savedState[::savedState.name] ?: SkillMakerSavedState()
    private val hasEditorSnapshot = storedState.skillString != null || savedState.contains(EDITOR_ENTRIES_KEY)

    // Keep the existing Parcelable layout compatible with older saved-state data. Reparse each
    // entry on its own so adjacent attacks and temporarily invalid combinations remain editable.
    private val restoredModel = if (hasEditorSnapshot) {
        try {
            val snapshot = savedState.get<ArrayList<String>>(EDITOR_ENTRIES_KEY)
            val restored = if (snapshot != null) {
                SkillMakerModel.restoreEditorEntries(snapshot).also {
                    check(it.editorSnapshot() == storedState.skillString)
                }
            } else {
                SkillMakerModel(checkNotNull(storedState.skillString))
            }
            check(storedState.currentIndex in restored.skillCommand.indices)
            restored
        } catch (_: Exception) {
            null
        }
    } else {
        null
    }

    private val state = if (restoredModel != null) storedState else SkillMakerSavedState()

    private val _restoreWarning = mutableStateOf(
        (hasEditorSnapshot && restoredModel == null) || savedState.get<Boolean>(RESTORE_WARNING_KEY) == true,
    )
    val restoreWarning: State<Boolean> = _restoreWarning

    fun dismissRestoreWarning() {
        _restoreWarning.value = false
        savedState[RESTORE_WARNING_KEY] = false
    }

    private val model: SkillMakerModel = restoredModel ?: run {
        val skillString = battleConfig.skillCommand
        val m = try {
            SkillMakerModel(skillString)
        } catch (e: Exception) {
            SkillMakerModel("")
        }

        if (skillString.isNotEmpty()) {
            m.skillCommand.last().let { l ->
                if (l is SkillMakerEntry.Action && l.action is AutoSkillAction.Atk) {
                    // openjdk problem with android 15
                    // https://developer.android.com/about/versions/15/behavior-changes-15#openjdk-api-changes
                    if (l.action == AutoSkillAction.Atk.noOp() &&
                        hasPrecedingNonNoOpAtkInSameTurn(m.skillCommand, m.skillCommand.lastIndex)
                    ) {
                        m.skillCommand.add(SkillMakerEntry.Next.Wave(AutoSkillAction.Atk.noOp()))
                    } else {
                        m.skillCommand.removeAt(m.skillCommand.lastIndex)
                        m.skillCommand.add(SkillMakerEntry.Next.Wave(l.action))
                    }
                }
            }
        }

        m
    }

    private val _editingAttackIndex = mutableStateOf<Int?>(
        run {
            val idx = savedState.get<Int>(EDITING_ATTACK_INDEX_KEY)
            if (restoredModel != null && idx != null && idx in model.skillCommand.indices && isEditableAttack(idx)) {
                idx
            } else {
                null
            }
        },
    )
    val editingAttackIndex: State<Int?> = _editingAttackIndex

    // A hand-edited skill command can contain more command spells than a quest actually grants.
    private val _commandSpellRemaining = mutableIntStateOf(
        (
            MAX_COMMAND_SPELLS - model.skillCommand.count {
                it is SkillMakerEntry.Action && it.action is AutoSkillAction.CommandSpell
            }
            ).coerceIn(0..MAX_COMMAND_SPELLS),
    )
    val commandSpellRemaining: State<Int> = _commandSpellRemaining

    /**
     * The only command spell FGA supports is the NP charge, so the button on the main screen goes
     * straight to picking the servant to charge instead of offering a list of one.
     */
    fun initCommandSpell() {
        if (_commandSpellRemaining.intValue <= 0) {
            navigation.value = SkillMakerNav.CommandSpellUnavailable
            return
        }

        currentSkill = Skill.CommandSpell.NpCharge.autoSkillCode

        navigation.value = SkillMakerNav.CommandSpellTarget
    }

    private val _wave = mutableIntStateOf(
        if (state.skillString != null) {
            state.wave
        } else {
            model.skillCommand.count { it is SkillMakerEntry.Next.Wave } + 1
        },
    )
    private val _turn = mutableIntStateOf(
        if (state.skillString != null) {
            state.turn
        } else {
            model.skillCommand.count { it is SkillMakerEntry.Next } + 1
        },
    )

    private val _currentIndex = mutableIntStateOf(
        if (state.skillString != null) {
            state.currentIndex
        } else {
            model.skillCommand.lastIndex
        },
    )
    val currentIndex: State<Int> = _currentIndex

    private var currentSkill = state.currentSkill

    fun saveState() {
        val saveState = SkillMakerSavedState(
            skillString = model.editorSnapshot(),
            enemyTarget = enemyTarget.value,
            wave = wave.value,
            turn = turn.value,
            currentSkill = currentSkill,
            currentIndex = currentIndex.value,
        )

        savedState[::savedState.name] = saveState
        savedState[EDITOR_ENTRIES_KEY] = model.editorEntries()
        savedState[RESTORE_WARNING_KEY] = _restoreWarning.value
        savedState[EDITING_ATTACK_INDEX_KEY] = _editingAttackIndex.value
    }

    override fun onCleared() {
        saveState()
    }

    val skillCommand get() = model.skillCommand

    fun setCurrentIndex(index: Int) {
        _editingAttackIndex.value = null
        _currentIndex.intValue = index

        revertToPreviousEnemyTarget()
    }

    private fun add(entry: SkillMakerEntry) {
        model.skillCommand.add(currentIndex.value + 1, entry)
        ++_currentIndex.intValue
    }

    private fun deleteSelected() {
        model.skillCommand.removeAt(currentIndex.value)
        --_currentIndex.intValue
    }

    private fun isEmpty() = currentIndex.value == 0

    private var last: SkillMakerEntry
        get() = model.skillCommand[currentIndex.value]
        set(value) {
            model.skillCommand[currentIndex.value] = value
        }

    private fun reverseIterate(): List<SkillMakerEntry> = model.skillCommand
        .take(currentIndex.value + 1)
        .reversed()

    private val _enemyTarget = mutableStateOf(state.enemyTarget)

    val enemyTarget: State<Int?> = _enemyTarget

    fun setEnemyTarget(target: Int?) {
        _enemyTarget.value = target

        if (target == null) {
            return
        }

        val targetCmd = SkillMakerEntry.Action(
            AutoSkillAction.TargetEnemy(
                EnemyTarget.list[target - 1],
            ),
        )

        val l = last

        // Merge consecutive target changes
        if (!isEmpty() && l is SkillMakerEntry.Action && l.action is AutoSkillAction.TargetEnemy) {
            last = targetCmd
        } else {
            add(targetCmd)
        }
    }

    fun unSelectTargets() = setEnemyTarget(null)

    val wave: State<Int> = _wave
    private fun prevStage() = --_wave.intValue

    val turn: State<Int> = _turn

    private fun prevTurn() = --_turn.intValue

    fun initSkill(skill: Skill) {
        currentSkill = skill.autoSkillCode

        navigation.value = SkillMakerNav.SkillTarget(skill)
    }

    fun noTargetSkill(skill: Skill) {
        currentSkill = skill.autoSkillCode

        targetSkill(null)
    }

    fun back() {
        _editingAttackIndex.value = null
        navigation.value = SkillMakerNav.Main
    }

    fun isEditableAttack(index: Int = currentIndex.value): Boolean {
        if (index !in model.skillCommand.indices) return false
        return when (val entry = model.skillCommand[index]) {
            is SkillMakerEntry.Next -> true
            is SkillMakerEntry.Action -> entry.action is AutoSkillAction.Atk
            is SkillMakerEntry.Start -> false
        }
    }

    fun attackAt(index: Int): AutoSkillAction.Atk? = when (val entry = model.skillCommand.getOrNull(index)) {
        is SkillMakerEntry.Next -> entry.action
        is SkillMakerEntry.Action -> entry.action as? AutoSkillAction.Atk
        else -> null
    }

    fun openNewAttack() {
        _editingAttackIndex.value = null
        navigation.value = SkillMakerNav.Atk
    }

    fun openEditAttack(index: Int = currentIndex.value): Boolean {
        if (!isEditableAttack(index)) return false
        setCurrentIndex(index)
        _editingAttackIndex.value = index
        navigation.value = SkillMakerNav.Atk
        return true
    }

    fun rosterBefore(index: Int): OrderChangeRoster = OrderChangeRoster.fromEntries(model.skillCommand, index)

    fun waveAndTurnAt(index: Int): Pair<Int, Int> {
        var wave = 1
        var turn = 1
        for (i in 0 until index.coerceAtMost(model.skillCommand.size)) {
            when (model.skillCommand[i]) {
                is SkillMakerEntry.Next.Wave -> {
                    wave++
                    turn++
                }

                is SkillMakerEntry.Next.Turn -> turn++

                else -> Unit
            }
        }
        return wave to turn
    }

    fun hasCompetingNpSpam(waveNumber: Int, ownerPosition: Int): Boolean =
        battleConfig.spam.withIndex().any { (i, member) ->
            val position = i + 1
            position != ownerPosition &&
                member.np.spam != SpamEnum.None &&
                waveNumber in member.np.waves
        }

    fun canReplaceAttackAt(editIndex: Int, newAtk: AutoSkillAction.Atk): Boolean {
        if (editIndex !in model.skillCommand.indices || !isEditableAttack(editIndex)) return false

        val isTerminal = newAtk.npTransformOwner != null || newAtk.strictCards != null || newAtk.servantColors != null
        if (isTerminal) {
            if (hasPrecedingNonNoOpAtkInSameTurn(model.skillCommand, editIndex)) return false
            if (model.skillCommand[editIndex] is SkillMakerEntry.Action) {
                val next = model.skillCommand.getOrNull(editIndex + 1)
                if (next != null && (next !is SkillMakerEntry.Next || next.action != AutoSkillAction.Atk.noOp())) {
                    return false
                }
            }
        }
        return true
    }

    fun replaceAttackAt(editIndex: Int, newAtk: AutoSkillAction.Atk): Boolean {
        if (!canReplaceAttackAt(editIndex, newAtk)) return false

        val entry = model.skillCommand[editIndex]
        val replacement = when (entry) {
            is SkillMakerEntry.Next.Turn -> SkillMakerEntry.Next.Turn(newAtk)
            is SkillMakerEntry.Next.Wave -> SkillMakerEntry.Next.Wave(newAtk)
            is SkillMakerEntry.Action -> SkillMakerEntry.Action(newAtk)
            is SkillMakerEntry.Start -> return false
        }

        // An unchanged empty boundary must not turn "4a,5" into "4a0,5".
        // Only clearing a real attack may need an explicit zero to override an earlier NP.
        model.skillCommand[editIndex] = replacement
        if (entry is SkillMakerEntry.Next && entry.action != AutoSkillAction.Atk.noOp() &&
            newAtk == AutoSkillAction.Atk.noOp() &&
            hasPrecedingNonNoOpAtkInSameTurn(model.skillCommand, editIndex)
        ) {
            model.skillCommand.add(editIndex, SkillMakerEntry.Action(newAtk))
            if (_currentIndex.intValue >= editIndex) ++_currentIndex.intValue
        }

        back()
        return true
    }

    fun targetSkill(target: ServantTarget?) {
        targetSkill(listOfNotNull(target))
    }

    fun targetSkill(targets: List<ServantTarget>) {
        val skill = (Skill.Servant.list + Skill.Master.list + Skill.CommandSpell.list)
            .first { it.autoSkillCode == currentSkill }

        add(
            SkillMakerEntry.Action(
                when (skill) {
                    is Skill.Servant -> AutoSkillAction.ServantSkill(skill, targets)

                    is Skill.Master -> AutoSkillAction.MasterSkill(skill, targets.firstOrNull())

                    is Skill.CommandSpell -> {
                        --_commandSpellRemaining.intValue
                        AutoSkillAction.CommandSpell(skill, targets.firstOrNull())
                    }
                },
            ),
        )

        back()
    }

    // Validation may reject this command; do not change the cursor or remove editable rows.
    fun finish(): String = model.completedCommand()

    /** Transform and exact-order attacks must not absorb or conflict with an earlier attack. */
    internal fun canInsertTransformAttack(): Boolean = reverseIterate()
        .takeWhile { it !is SkillMakerEntry.Next }
        .none { it is SkillMakerEntry.Action && it.action is AutoSkillAction.Atk }

    fun nextTurn(atk: AutoSkillAction.Atk) {
        if ((atk.npTransformOwner != null || atk.strictCards != null) && !canInsertTransformAttack()) return

        ++_turn.intValue

        add(SkillMakerEntry.Next.Turn(atk))

        back()
    }

    fun nextWave(atk: AutoSkillAction.Atk) {
        if ((atk.npTransformOwner != null || atk.strictCards != null) && !canInsertTransformAttack()) return

        ++_wave.intValue
        ++_turn.intValue

        // Uncheck selected targets
        unSelectTargets()

        add(SkillMakerEntry.Next.Wave(atk))

        back()
    }

    fun commitOrderChange(starting: OrderChangeMember.Starting, sub: OrderChangeMember.Sub) {
        // some users first click on l and then on order change
        // removes the last action if it was l
        if (_currentIndex.intValue > 0) {
            val lastAction = model.skillCommand[_currentIndex.intValue]
            if (lastAction is SkillMakerEntry.Action &&
                lastAction.action is AutoSkillAction.MasterSkill &&
                lastAction.action.skill == Skill.Master.C
            ) {
                deleteSelected()
            }
        }

        add(
            SkillMakerEntry.Action(
                AutoSkillAction.OrderChange(
                    starting,
                    sub,
                ),
            ),
        )

        back()
    }

    private fun revertToPreviousEnemyTarget() {
        // Find the previous target, but within the same wave
        val previousTarget = reverseIterate()
            .asSequence()
            .takeWhile { it !is SkillMakerEntry.Next.Wave }
            .filterIsInstance<SkillMakerEntry.Action>()
            .map { it.action }
            .filterIsInstance<AutoSkillAction.TargetEnemy>()
            .firstOrNull()

        if (previousTarget == null) {
            unSelectTargets()
            return
        }

        val target = when (previousTarget.enemy.autoSkillCode) {
            '1' -> 1
            '2' -> 2
            '3' -> 3
            else -> return
        }

        _enemyTarget.value = target
    }

    private fun deleteStageOrTurn() {
        // Decrement Battle/Turn count
        if (last is SkillMakerEntry.Next.Wave) {
            prevStage()
            prevTurn()
        }
        if (last is SkillMakerEntry.Next.Turn) {
            prevTurn()
        }

        // Undo the Battle/Turn change
        deleteSelected()

        revertToPreviousEnemyTarget()
    }

    fun clearAll() {
        _editingAttackIndex.value = null
        _currentIndex.intValue = model.skillCommand.lastIndex

        while (!isEmpty()) {
            onDeleteSelected()
        }
    }

    fun onDeleteSelected() {
        val editing = _editingAttackIndex.value
        if (editing != null && editing >= currentIndex.value) {
            _editingAttackIndex.value = null
        }
        if (!isEmpty()) {
            // Un-select target
            when (val last = last) {
                // Battle/Turn change
                is SkillMakerEntry.Next -> {
                    deleteStageOrTurn()
                }

                is SkillMakerEntry.Action -> {
                    when (last.action) {
                        is AutoSkillAction.TargetEnemy -> {
                            deleteSelected()
                            revertToPreviousEnemyTarget()
                        }

                        is AutoSkillAction.CommandSpell -> {
                            ++_commandSpellRemaining.intValue
                            deleteSelected()
                        }

                        else -> deleteSelected()
                    }
                }

                is SkillMakerEntry.Start -> {
                    // Do nothing
                }
            }
        }
    }

    init {
        if (_editingAttackIndex.value != null) {
            navigation.value = SkillMakerNav.Atk
        }
        revertToPreviousEnemyTarget()
    }

    companion object {
        private const val MAX_COMMAND_SPELLS = 3
        internal const val EDITOR_ENTRIES_KEY = "skillMakerEditorEntriesV1"
        internal const val EDITING_ATTACK_INDEX_KEY = "skillMakerEditingAttackIndexV1"
        private const val RESTORE_WARNING_KEY = "skillMakerRestoreWarning"
    }
}
