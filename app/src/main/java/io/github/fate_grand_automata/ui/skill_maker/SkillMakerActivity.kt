package io.github.fate_grand_automata.ui.skill_maker

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import dagger.hilt.android.AndroidEntryPoint
import io.github.fate_grand_automata.R
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.scripts.models.ServantTarget
import io.github.fate_grand_automata.ui.FgaScreen
import io.github.fate_grand_automata.ui.OnPause
import io.github.fate_grand_automata.ui.PreventRtl
import io.github.fate_grand_automata.ui.dialog.FgaDialog
import io.github.fate_grand_automata.ui.main.Route
import io.github.fate_grand_automata.ui.skillCommandErrorText
import io.github.fate_grand_automata.ui.skill_maker.special.SkillMakerChangeNpType2
import io.github.fate_grand_automata.ui.skill_maker.special.SkillMakerChangeNpType3
import io.github.fate_grand_automata.ui.skill_maker.special.SkillMakerChoice2
import io.github.fate_grand_automata.ui.skill_maker.special.SkillMakerChoice2Target
import io.github.fate_grand_automata.ui.skill_maker.special.SkillMakerChoice3

@AndroidEntryPoint
class SkillMakerActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)

        val configId = intent.getStringExtra(Route.BattleConfig.ID_ARG)!!

        setContent {
            FgaScreen {
                PreventRtl {
                    SkillMakerUI(
                        vm = hiltViewModel<SkillMakerViewModel, SkillMakerViewModel.Factory>(
                            creationCallback = { it.create(configId) },
                        ),
                        exit = { finish() },
                    )
                }
            }
        }
    }
}

@Composable
fun SkillMakerUI(vm: SkillMakerViewModel, exit: () -> Unit) {
    OnPause {
        vm.saveState()
    }

    var saveError by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    if (vm.restoreWarning.value) {
        AlertDialog(
            onDismissRequest = vm::dismissRestoreWarning,
            text = { Text(stringResource(R.string.fga_po_editor_restore_failed)) },
            confirmButton = {
                TextButton(onClick = vm::dismissRestoreWarning) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }

    saveError?.let { message ->
        AlertDialog(
            onDismissRequest = { saveError = null },
            title = { Text(stringResource(R.string.fga_po_repair_title)) },
            text = { Text(message, modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                TextButton(onClick = { saveError = null }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }

    val exitConfirmDialog = FgaDialog()
    exitConfirmDialog.build {
        title(stringResource(R.string.skill_maker_confirm_exit_title))
        message(stringResource(R.string.skill_maker_confirm_exit_message))

        buttons(
            onSubmit = exit,
        )
    }

    val clearConfirmDialog = FgaDialog()
    clearConfirmDialog.build {
        title(stringResource(R.string.skill_maker_confirm_clear_title))
        message(stringResource(R.string.skill_maker_confirm_clear_message))

        buttons(
            onSubmit = { vm.clearAll() },
        )
    }

    BackHandler {
        if (vm.navigation.value is SkillMakerNav.Main) {
            exitConfirmDialog.show()
        } else {
            vm.back()
        }
    }

    val (current, navigate) = vm.navigation

    val attackNavigation = remember { SkillMakerAttackNavigation() }
    val doubleTapTimeoutMs = LocalViewConfiguration.current.doubleTapTimeoutMillis

    Crossfade(
        current,
        animationSpec = tween(durationMillis = 120),
    ) { nav ->
        when (nav) {
            SkillMakerNav.Atk -> {
                val editIndex by vm.editingAttackIndex
                val currentIdx by vm.currentIndex
                val activeEditIndex = editIndex
                if (activeEditIndex != null) {
                    val roster = vm.rosterBefore(activeEditIndex)
                    val (displayWave, displayTurn) = vm.waveAndTurnAt(activeEditIndex)
                    val initialAtk = vm.attackAt(activeEditIndex) ?: AutoSkillAction.Atk.noOp()
                    SkillMakerAtk(
                        wave = displayWave,
                        turn = displayTurn,
                        editKey = "edit-$activeEditIndex",
                        initialDraft = AttackDraft.fromAtk(initialAtk, roster.frontSlots),
                        roster = roster,
                        isEditing = true,
                        canInsertTransformAttack = vm::canInsertTransformAttack,
                        canReplaceAttack = { vm.canReplaceAttackAt(activeEditIndex, it) },
                        hasCompetingNpSpam = vm::hasCompetingNpSpam,
                        onCancel = { vm.back() },
                        onApply = { vm.replaceAttackAt(activeEditIndex, it) },
                        onNextWave = {},
                        onNextTurn = {},
                    )
                } else {
                    val insertIndex = currentIdx + 1
                    val roster = vm.rosterBefore(insertIndex)
                    val (displayWave, displayTurn) = vm.waveAndTurnAt(insertIndex)
                    SkillMakerAtk(
                        wave = displayWave,
                        turn = displayTurn,
                        editKey = "new-$currentIdx",
                        initialDraft = AttackDraft(),
                        roster = roster,
                        isEditing = false,
                        canInsertTransformAttack = vm::canInsertTransformAttack,
                        canReplaceAttack = { true },
                        hasCompetingNpSpam = vm::hasCompetingNpSpam,
                        onCancel = { vm.back() },
                        onApply = {},
                        onNextWave = { attackNavigation.submit(vm, it, vm::nextWave) },
                        onNextTurn = { attackNavigation.submit(vm, it, vm::nextTurn) },
                    )
                }
            }

            is SkillMakerNav.ChangeNpType2 -> {
                SkillMakerChangeNpType2(
                    onTargetLeft = { vm.targetSkill(ServantTarget.Left) },
                    onTargetRight = { vm.targetSkill(ServantTarget.Right) },
                )
            }

            SkillMakerNav.Main -> {
                SkillMakerMain(
                    vm = vm,
                    onCommandSpell = { vm.initCommandSpell() },
                    onMasterSkills = { navigate(SkillMakerNav.MasterSkills) },
                    onAtk = { attackNavigation.open(vm, doubleTapTimeoutMs) },
                    onEditAttack = { vm.openEditAttack() },
                    onSkill = { vm.initSkill(it) },
                    onSkillNoTarget = { vm.noTargetSkill(it) },
                    onClear = { clearConfirmDialog.show() },
                    onDone = {
                        val command = vm.finish()
                        runCatching { AutoSkillCommand.parse(command) }
                            .onSuccess {
                                vm.battleConfig.skillCommand = command
                                exit()
                            }
                            .onFailure { error ->
                                saveError = skillCommandErrorText(context, error.cause ?: error, command)
                            }
                    },
                )
            }

            SkillMakerNav.MasterSkills -> {
                SkillMakerMasterSkills(
                    onMasterSkill = { vm.initSkill(it) },
                    onMasterSkillNoTarget = { vm.noTargetSkill(it) },
                    onOrderChange = { navigate(SkillMakerNav.OrderChange) },
                )
            }

            SkillMakerNav.CommandSpellUnavailable -> {
                SkillMakerCommandSpellUnavailable(
                    onBack = { navigate(SkillMakerNav.Main) },
                )
            }

            SkillMakerNav.CommandSpellTarget -> {
                SkillMakerCommandSpellTarget(
                    onServantTarget = { vm.targetSkill(it) },
                )
            }

            SkillMakerNav.OrderChange -> {
                SkillMakerOrderChange(
                    onCommit = { starting, sub ->
                        vm.commitOrderChange(starting, sub)
                    },
                    onCancel = { vm.back() },
                )
            }

            is SkillMakerNav.SkillTarget -> {
                SkillMakerTarget(
                    slot = nav.skill.slot(),
                    onSkillTarget = { vm.targetSkill(it) },
                    onNpType2 = {
                        navigate(SkillMakerNav.ChangeNpType2(nav.skill))
                    },
                    onNpType3 = {
                        navigate(SkillMakerNav.ChangeNpType3(nav.skill))
                    },
                    onChoice2 = { slot ->
                        navigate(SkillMakerNav.Choice2(nav.skill, slot))
                    },
                    onTransform = {
                        vm.targetSkill(ServantTarget.Transform)
                    },
                    onChoice3 = { slot ->
                        navigate(SkillMakerNav.Choice3(nav.skill, slot))
                    },
                )
            }

            is SkillMakerNav.ChangeNpType3 -> {
                SkillMakerChangeNpType3(
                    onSkillTarget = { vm.targetSkill(it) },
                )
            }

            is SkillMakerNav.Choice2 -> {
                SkillMakerChoice2(
                    slot = nav.slot,
                    onOption1 = { vm.targetSkill(ServantTarget.SpecialTarget.Choice2OptionA) },
                    onOption2 = { vm.targetSkill(ServantTarget.SpecialTarget.Choice2OptionB) },
                    onTarget = { firstTarget -> navigate(SkillMakerNav.Choice2Target(nav.skill, firstTarget)) },
                )
            }

            is SkillMakerNav.Choice2Target -> {
                SkillMakerChoice2Target(onSkillTarget = { vm.targetSkill(listOf(nav.firstTarget, it)) })
            }

            is SkillMakerNav.Choice3 -> {
                SkillMakerChoice3(
                    slot = nav.slot,
                    onSkillTarget = { servantTarget ->
                        vm.targetSkill(servantTarget)
                    },
                )
            }
        }
    }
}

// A second physical tap can land on Main's Attack button after the first tap closed Attack.
internal class SkillMakerAttackNavigation(private val nowNanos: () -> Long = System::nanoTime) {
    private var specialAttackSubmittedAt: Long? = null

    fun submit(vm: SkillMakerViewModel, attack: AutoSkillAction.Atk, next: (AutoSkillAction.Atk) -> Unit) {
        if (vm.navigation.value != SkillMakerNav.Atk) return
        next(attack)
        if ((attack.npTransformOwner != null || attack.strictCards != null) &&
            vm.navigation.value == SkillMakerNav.Main
        ) {
            specialAttackSubmittedAt = nowNanos()
        }
    }

    fun open(vm: SkillMakerViewModel, doubleTapTimeoutMs: Long) {
        if (vm.navigation.value != SkillMakerNav.Main) return
        val last = specialAttackSubmittedAt
        if (last != null && nowNanos() - last < doubleTapTimeoutMs * 1_000_000L) return
        specialAttackSubmittedAt = null
        vm.openNewAttack()
    }
}
