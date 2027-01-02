package io.github.fate_grand_automata.ui.battle_config_item

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults.cardColors
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.fate_grand_automata.R
import io.github.fate_grand_automata.prefs.core.BattleConfigCore
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.ui.DimmedIcon
import io.github.fate_grand_automata.ui.icon
import io.github.fate_grand_automata.ui.prefs.Preference
import io.github.fate_grand_automata.ui.prefs.PreferenceTextEditor
import io.github.fate_grand_automata.ui.prefs.remember
import io.github.fate_grand_automata.ui.skillCommandErrorText
import io.github.fate_grand_automata.ui.skill_maker.SkillMakerEntry
import io.github.fate_grand_automata.ui.skill_maker.colorRes
import io.github.fate_grand_automata.ui.skill_maker.formatSpecialTurnSummaries

@Composable
fun SkillCommandGroup(config: BattleConfigCore, vm: BattleConfigScreenViewModel, openSkillMaker: () -> Unit) {
    var cmd by config.skillCommand.remember()
    val parsedCommand by vm.skillCommand.collectAsState(listOf())
    var editing by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    val clipboardLabel = stringResource(R.string.p_battle_config_cmd)
    val currentCommand = remember(cmd) {
        runCatching { AutoSkillCommand.parse(cmd) }.getOrNull()
    }

    if (editing) {
        var errorMessage by remember { mutableStateOf("") }
        var draftPrefill by remember { mutableStateOf(cmd) }
        var pasteRevision by remember { mutableIntStateOf(0) }
        val unavailablePaste = stringResource(R.string.fga_po_clipboard_no_text)
        var showHelp by remember { mutableStateOf(false) }

        Column {
            key(pasteRevision) {
                PreferenceTextEditor(
                    label = stringResource(R.string.p_battle_config_cmd),
                    prefill = draftPrefill,
                    onSubmit = {
                        try {
                            // Check if parses correctly before replacing the saved command.
                            AutoSkillCommand.parse(it)

                            cmd = it
                            editing = false
                            errorMessage = ""
                        } catch (e: Exception) {
                            errorMessage = skillCommandErrorText(context, e.cause ?: e, it)
                        }
                    },
                    onCancel = { editing = false },
                    keyboardOptions = KeyboardOptions(
                        imeAction = ImeAction.Done,
                    ),
                )
            }

            FlowRow(modifier = Modifier.padding(horizontal = 16.dp)) {
                FilterChip(
                    selected = showHelp,
                    onClick = { showHelp = !showHelp },
                    label = { Text(stringResource(R.string.help)) },
                )
                TextButton(
                    enabled = clipboard != null,
                    onClick = {
                        val text = clipboard?.primaryClip
                            ?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)
                            ?.text
                        if (text != null) {
                            draftPrefill = text.toString()
                            ++pasteRevision
                            errorMessage = ""
                        } else {
                            errorMessage = unavailablePaste
                        }
                    },
                ) {
                    Text(stringResource(R.string.fga_po_paste_draft))
                }
                TextButton(
                    enabled = clipboard != null && cmd.isNotEmpty(),
                    onClick = { clipboard?.setPrimaryClip(ClipData.newPlainText(clipboardLabel, cmd)) },
                ) {
                    Text(stringResource(R.string.fga_po_copy_saved))
                }
            }
            if (errorMessage.isNotBlank()) {
                PreferenceError(errorMessage)
            }
            if (showHelp) {
                listOf(
                    R.string.fga_po_np_transform_help,
                    R.string.fga_po_strict_syntax_help,
                    R.string.fga_po_servant_color_help,
                ).forEach { help ->
                    Text(
                        text = stringResource(help),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }
        }
    } else {
        Preference(
            title = { Text(stringResource(R.string.p_battle_config_cmd)) },
            summary = if (currentCommand == null) {
                {
                    Text(
                        stringResource(R.string.fga_po_repair_command),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            } else if (parsedCommand.isNotEmpty()) {
                {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SkillCommandSummary(parsedCommand)
                        if (currentCommand.usesPersonalCardSelection) {
                            val specialSummaries = remember(cmd, context) {
                                formatSpecialTurnSummaries(context, currentCommand)
                            }
                            specialSummaries.forEach { line ->
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (currentCommand.usesServantColors) {
                            Text(
                                stringResource(R.string.fga_po_servant_color_text_notice),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            } else {
                {
                    Text(
                        stringResource(R.string.battle_config_cmd_not_set),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            onClick = {
                // Preserve invalid imported commands: the graph editor cannot safely round-trip them.
                if (currentCommand != null) openSkillMaker() else editing = true
            },
        ) {
            IconButton(
                onClick = { editing = true },
            ) {
                DimmedIcon(
                    icon(R.drawable.ic_terminal),
                    contentDescription = stringResource(R.string.fga_po_edit_command_text),
                )
            }
        }
    }
}

/*
 * A plain scrolling Row rather than a LazyRow: this is the supporting content of a ListItem,
 * whose measure policy asks for the child's intrinsic height, and a LazyRow is a
 * SubcomposeLayout, which throws on any intrinsic measurement. A command is short enough that
 * composing every entry costs nothing.
 */
@Composable
fun SkillCommandSummary(skillCommand: List<SkillMakerEntry>) {
    Row(
        modifier = Modifier
            .padding(vertical = 2.dp)
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
    ) {
        skillCommand.forEach {
            Card(
                colors = cardColors(
                    containerColor = colorResource(it.colorRes),
                ),
                modifier = Modifier
                    .padding(horizontal = 2.dp),
            ) {
                Text(
                    it.toString(),
                    color = Color.White,
                    modifier = Modifier
                        .padding(2.dp, 1.dp),
                )
            }
        }
    }
}

@Composable
fun PreferenceError(error: String) {
    Text(
        error,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier
            .padding(16.dp, 2.dp)
            .padding(bottom = 5.dp),
    )
}
