package io.github.fate_grand_automata.ui.skill_maker

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import dagger.hilt.android.AndroidEntryPoint
import io.github.fate_grand_automata.R
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.scripts.models.ServantTarget
import io.github.fate_grand_automata.ui.FgaScreen
import io.github.fate_grand_automata.ui.OnPause
import io.github.fate_grand_automata.ui.PreventRtl
import io.github.fate_grand_automata.ui.dialog.FgaDialog
import io.github.fate_grand_automata.ui.main.Route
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
    val invalidCommandMessage = stringResource(R.string.battle_config_cmd_invalid)
    val strictSyntaxHelp = stringResource(R.string.fga_po_strict_syntax_help)
    val servantColorHelp = stringResource(R.string.fga_po_servant_color_help)
    val transformationHelp = stringResource(R.string.fga_po_np_transform_help)

    saveError?.let { message ->
        AlertDialog(
            onDismissRequest = { saveError = null },
            title = { Text(stringResource(R.string.fga_po_repair_title)) },
            text = { Text(message) },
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
            vm.navigation.value = SkillMakerNav.Main
        }
    }

    val (current, navigate) = vm.navigation

    val turn by vm.turn
    val wave by vm.wave

    Crossfade(
        current,
        animationSpec = tween(durationMillis = 120),
    ) { nav ->
        when (nav) {
            SkillMakerNav.Atk -> {
                SkillMakerAtk(
                    wave = wave,
                    turn = turn,
                    onNextWave = { vm.nextWave(it) },
                    onNextTurn = { vm.nextTurn(it) },
                )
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
                    onAtk = { navigate(SkillMakerNav.Atk) },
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
                                val reason = error.cause?.message ?: error.message.orEmpty()
                                val help = buildString {
                                    if ('&' in command) append("\n$strictSyntaxHelp")
                                    if ('~' in command) append("\n$servantColorHelp")
                                    if ('^' in command) append("\n$transformationHelp")
                                }
                                saveError = invalidCommandMessage.format(reason) + help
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
