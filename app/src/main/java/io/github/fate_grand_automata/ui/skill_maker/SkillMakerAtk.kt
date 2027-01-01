package io.github.fate_grand_automata.ui.skill_maker

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.fate_grand_automata.R
import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.StrictCardOrder
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.fate_grand_automata.ui.VectorIcon
import io.github.fate_grand_automata.ui.icon

private fun servantSlotColor(position: Int): Int = when (position) {
    1 -> R.color.colorServant1
    2 -> R.color.colorServant2
    3 -> R.color.colorServant3
    else -> R.color.colorAccent
}

// Pick the higher-contrast foreground for FGA's red, blue and orange slot colors.
private fun Color.slotText() = if (luminance() > 0.179f) Color.Black else Color.White

@Composable
private fun SelectNps(
    numberOfCardsSelected: Int,
    npSequence: String,
    onNpSequenceChange: (String) -> Unit,
    singleSelect: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        for (servantNumber in 1..3) {
            val position = npSequence.indexOf(servantNumber.toString())
            val isSelected = position >= 0
            val description = stringResource(R.string.fga_po_aoko_np_field_a11y, servantNumber)
            val selectedColor = servantSlotColor(if (singleSelect) servantNumber else position + 1)

            val animatedColorState by animateColorAsState(
                targetValue = if (isSelected) {
                    colorResource(
                        selectedColor,
                    )
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                label = "NP position",
            )

            Surface(
                tonalElevation = 5.dp,
                shape = MaterialTheme.shapes.medium,
                color = animatedColorState,
                modifier = Modifier.weight(1f)
                    .semantics {
                        selected = isSelected
                        contentDescription = description
                    }
                    .padding(horizontal = 5.dp, vertical = 2.dp)
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                onClick = {
                    val newNpSequence = when {
                        isSelected -> npSequence.removeRange(position, position + 1)
                        singleSelect -> servantNumber.toString()
                        numberOfCardsSelected + npSequence.length < 3 -> npSequence + servantNumber
                        else -> npSequence.dropLast(1) + servantNumber
                    }
                    onNpSequenceChange(newNpSequence)
                },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        servantNumber.toString(),
                        color = if (isSelected) {
                            animatedColorState.slotText()
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CardsBeforeNp(
    modifier: Modifier = Modifier,
    numberOfNpSelected: Int,
    cardsBeforeNp: Int,
    onCardsBeforeNpChange: (Int) -> Unit,
) {
    Column(
        modifier = modifier,
    ) {
        Text(
            stringResource(R.string.skill_maker_atk_cards_before_np),
            style = MaterialTheme.typography.labelMedium,
        )

        FlowRow {
            for (cardNumber in 0..2) {
                val isSelected = cardsBeforeNp == cardNumber

                val canSelect = numberOfNpSelected + cardNumber <= 3

                val animatedColorState by animateColorAsState(
                    targetValue = when {
                        isSelected -> colorResource(R.color.colorAccent)
                        !canSelect -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    label = "Add animation to the changing of color",
                )

                Surface(
                    tonalElevation = 5.dp,
                    shape = MaterialTheme.shapes.medium,
                    color = animatedColorState,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .sizeIn(minHeight = 48.dp, minWidth = 48.dp)
                        .semantics { selected = isSelected },
                    enabled = canSelect,
                    onClick = {
                        if (canSelect) {
                            onCardsBeforeNpChange(cardNumber)
                        }
                    },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            cardNumber.toString(),
                            color = when {
                                isSelected -> animatedColorState.slotText()
                                !canSelect -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
}

internal enum class AttackMode(@StringRes val label: Int) {
    Normal(R.string.fga_po_aoko_np_normal),
    Transform(R.string.fga_po_aoko_np_entry),
    NoNp(R.string.fga_po_no_np),
    Strict(R.string.fga_po_strict_order),
}

@Composable
fun SkillMakerAtk(
    wave: Int,
    turn: Int,
    canInsertTransformAttack: () -> Boolean,
    onNextWave: (AutoSkillAction.Atk) -> Unit,
    onNextTurn: (AutoSkillAction.Atk) -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(AttackMode.Normal) }
    var npSequence by rememberSaveable { mutableStateOf("") }
    var cardsBeforeNp by rememberSaveable { mutableIntStateOf(0) }
    var chosenOwner by rememberSaveable { mutableStateOf<Int?>(null) }
    var aokoNpQb by rememberSaveable { mutableStateOf(false) }
    var showTransformHelp by rememberSaveable { mutableStateOf(false) }
    var strictSequence by rememberSaveable { mutableStateOf("") }
    var strictOwner by rememberSaveable { mutableIntStateOf(0) }
    val transforming = mode == AttackMode.Transform
    val selectedField = npSequence.singleOrNull()?.digitToIntOrNull()

    fun currentAttack() = resolveAtkAction(
        mode,
        npSequence,
        if (mode == AttackMode.Transform && aokoNpQb) 0 else cardsBeforeNp,
        chosenOwner,
        aokoNpQb,
        strictSequence,
        strictOwner,
    )
    val attack = currentAttack()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.skill_maker_main_wave, wave))
            Text(stringResource(R.string.skill_maker_atk_header))
            Text(stringResource(R.string.skill_maker_main_turn, turn))
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            AttackMode.entries.forEach { option ->
                FilterChip(
                    selected = mode == option,
                    enabled = option != AttackMode.Transform || npSequence.length <= 1,
                    onClick = {
                        if (option == AttackMode.NoNp && mode != option) {
                            npSequence = ""
                            cardsBeforeNp = 0
                        }
                        mode = option
                    },
                    label = { Text(stringResource(option.label)) },
                )
            }
        }
        if (npSequence.length > 1) {
            Text(stringResource(R.string.fga_po_aoko_np_chain_limit), style = MaterialTheme.typography.bodySmall)
        }
        var submitted by remember { mutableStateOf(false) }
        var insertionConflict by rememberSaveable { mutableStateOf(false) }
        if (insertionConflict) {
            AlertDialog(
                onDismissRequest = { insertionConflict = false },
                title = { Text(stringResource(R.string.fga_po_aoko_np_entry)) },
                text = { Text(stringResource(R.string.fga_po_aoko_np_insertion_conflict)) },
                confirmButton = {
                    TextButton(onClick = { insertionConflict = false }) {
                        Text(stringResource(android.R.string.ok))
                    }
                },
            )
        }

        if (showTransformHelp) {
            AokoTransformHelpDialog(onDismiss = { showTransformHelp = false })
        }

        fun proceed(next: (AutoSkillAction.Atk) -> Unit) {
            if (submitted) return
            val current = currentAttack() ?: return
            if (current.npTransformOwner != null && !canInsertTransformAttack()) {
                insertionConflict = true
                return
            }
            submitted = current.npTransformOwner != null
            next(current)
        }

        if (mode == AttackMode.Strict) {
            StrictCardPanel(
                strictOwner = strictOwner,
                strictSequence = strictSequence,
                order = attack?.strictCards,
                onOwnerChange = { strictOwner = it },
                onSequenceChange = { strictSequence = it },
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val selection: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (mode != AttackMode.NoNp) {
                            Text(
                                stringResource(
                                    if (npSequence.isEmpty()) {
                                        R.string.fga_po_aoko_np_choose_field
                                    } else {
                                        R.string.fga_po_aoko_np_field
                                    },
                                ),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            SelectNps(
                                numberOfCardsSelected = cardsBeforeNp,
                                npSequence = npSequence,
                                onNpSequenceChange = { npSequence = it },
                                singleSelect = transforming,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (npSequence.length > 1) {
                                Text(
                                    npSequence.toList().joinToString(" → "),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                        } else {
                            Text(stringResource(R.string.fga_po_normal_priority))
                        }
                        if (!transforming || !aokoNpQb) {
                            CardsBeforeNp(
                                numberOfNpSelected = if (mode == AttackMode.NoNp) 0 else npSequence.length,
                                cardsBeforeNp = cardsBeforeNp,
                                onCardsBeforeNpChange = { cardsBeforeNp = it },
                            )
                        }
                        if (attack != null && attack.npTransformOwner != null) {
                            Text(
                                stringResource(
                                    R.string.fga_po_aoko_np_preview,
                                    requireNotNull(selectedField),
                                    requireNotNull(attack.npTransformOwner).position,
                                    SkillMakerEntry.Action(attack).toString(),
                                ),
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        if (transforming) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    stringResource(R.string.fga_po_aoko_np_deck),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = { showTransformHelp = true }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Default.Help,
                                        contentDescription = stringResource(R.string.help),
                                    )
                                }
                            }
                        }
                    }
                }
                val panel: @Composable () -> Unit = {
                    AokoTransformPanel(
                        selectedOwner = chosenOwner ?: selectedField,
                        onSelectOwner = { chosenOwner = it },
                        aokoNpQb = aokoNpQb,
                        onSelectQb = { aokoNpQb = it },
                    )
                }
                if (transforming && maxWidth >= 620.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.weight(0.4f)) { selection() }
                        Box(Modifier.weight(0.6f)) { panel() }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        selection()
                        if (transforming) panel()
                    }
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(modifier = Modifier.align(Alignment.CenterVertically)) {
                Text(stringResource(R.string.fga_po_aoko_np_add), style = MaterialTheme.typography.labelLarge)
                Text(
                    stringResource(R.string.fga_po_aoko_np_save_hint, stringResource(R.string.skill_maker_atk_done)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Button(enabled = attack != null, onClick = { proceed(onNextTurn) }) {
                Text(stringResource(R.string.skill_maker_atk_next_turn), textAlign = TextAlign.Center)
            }
            ButtonWithIcon(
                text = R.string.skill_maker_atk_next_wave,
                icon = icon(Icons.Default.FastForward),
                iconDescription = null,
                enabled = attack != null,
                onClick = { proceed(onNextWave) },
            )
        }
    }
}

@Composable
private fun StrictCardPanel(
    strictOwner: Int,
    strictSequence: String,
    order: StrictCardOrder?,
    onOwnerChange: (Int) -> Unit,
    onSequenceChange: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(R.string.fga_po_strict_help),
            style = MaterialTheme.typography.bodySmall,
        )
        Text(stringResource(R.string.fga_po_strict_owner))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            (0..6).forEach { position ->
                FilterChip(
                    selected = strictOwner == position,
                    onClick = { onOwnerChange(position) },
                    label = {
                        Text(
                            if (position == 0) {
                                stringResource(R.string.fga_po_strict_any_owner)
                            } else {
                                position.toString()
                            },
                        )
                    },
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                Triple("Q", R.string.skill_maker_quick, R.color.colorQuickResist),
                Triple("A", R.string.skill_maker_arts, R.color.colorArtsResist),
                Triple("B", R.string.skill_maker_buster, R.color.colorBuster),
            ).forEach { (code, label, color) ->
                Button(
                    enabled = strictSequence.length < 3,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorResource(color),
                        contentColor = Color.Black,
                    ),
                    onClick = { onSequenceChange(strictSequence + code) },
                ) {
                    Text(stringResource(label))
                }
            }
            TextButton(
                enabled = strictSequence.isNotEmpty(),
                onClick = { onSequenceChange(strictSequence.dropLast(1)) },
            ) {
                Text(stringResource(R.string.fga_po_strict_undo))
            }
            Text(
                text = strictSequence.padEnd(3, '–').toList().joinToString(" → "),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        if (order != null) {
            Text(
                stringResource(R.string.fga_po_strict_command_preview, order.toString()),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

internal fun resolveAtkAction(
    mode: AttackMode,
    npSequence: String,
    cardsBeforeNp: Int,
    chosenOwner: Int?,
    aokoNpQb: Boolean,
    strictSequence: String = "",
    strictOwner: Int = 0,
): AutoSkillAction.Atk? = when (mode) {
    AttackMode.Normal -> if (npSequence.isEmpty()) null else makeAtkAction(npSequence, cardsBeforeNp)

    AttackMode.NoNp -> makeAtkAction("", cardsBeforeNp)

    AttackMode.Transform -> {
        // Follow the field until the user explicitly pins a battle-start slot.
        val field = npSequence.singleOrNull()?.digitToIntOrNull()
        if (field == null) null else makeAtkAction(npSequence, cardsBeforeNp, chosenOwner ?: field, aokoNpQb)
    }

    AttackMode.Strict -> {
        if (strictSequence.length == 3 && strictSequence.all { it in "QAB" } && strictOwner in 0..6) {
            val order = StrictCardOrder(
                colors = strictSequence.map {
                    when (it) {
                        'Q' -> CardTypeEnum.Quick
                        'A' -> CardTypeEnum.Arts
                        else -> CardTypeEnum.Buster
                    }
                },
                owner = TeamSlot.list.firstOrNull { it.position == strictOwner },
            )
            AutoSkillAction.Atk(emptySet(), 0, strictCards = order)
        } else {
            null
        }
    }
}

internal fun makeAtkAction(
    npSequence: String,
    cardsBeforeNp: Int,
    transformOwner: Int? = null,
    aokoNpQb: Boolean = false,
): AutoSkillAction.Atk? {
    if (cardsBeforeNp !in 0..2 || cardsBeforeNp + npSequence.length > 3) return null
    if (aokoNpQb && (transformOwner == null || cardsBeforeNp != 0)) return null
    val owner = transformOwner?.let { position ->
        if (npSequence.length != 1) return null
        TeamSlot.list.firstOrNull { it.position == position } ?: return null
    }
    val npSet = npSequence
        .map {
            when (it) {
                '1' -> CommandCard.NP.A
                '2' -> CommandCard.NP.B
                '3' -> CommandCard.NP.C
                else -> return null
            }
        }
        .toSet()
    if (npSet.size != npSequence.length) return null
    return AutoSkillAction.Atk(npSet, cardsBeforeNp, npTransformOwner = owner, aokoNpQb = aokoNpQb)
}

@Composable
private fun AokoTransformPanel(
    selectedOwner: Int?,
    onSelectOwner: (Int) -> Unit,
    aokoNpQb: Boolean,
    onSelectQb: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                stringResource(R.string.fga_po_aoko_np_owner),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AokoPartySlotGroup(
                    label = R.string.skill_maker_order_change_starting_member,
                    positions = 1..3,
                    selectedPosition = selectedOwner,
                    onSelect = onSelectOwner,
                )
                AokoPartySlotGroup(
                    label = R.string.skill_maker_order_change_sub_member,
                    positions = 4..6,
                    selectedPosition = selectedOwner,
                    onSelect = onSelectOwner,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = !aokoNpQb,
                    onClick = { onSelectQb(false) },
                    label = { Text(stringResource(R.string.fga_po_aoko_np_plain)) },
                    modifier = Modifier.sizeIn(minHeight = 48.dp),
                )
                FilterChip(
                    selected = aokoNpQb,
                    onClick = { onSelectQb(true) },
                    label = { Text(stringResource(R.string.fga_po_aoko_np_qb)) },
                    modifier = Modifier.sizeIn(minHeight = 48.dp),
                )
            }
            Text(
                stringResource(if (aokoNpQb) R.string.fga_po_aoko_np_qb_help else R.string.fga_po_aoko_np_plain_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AokoPartySlotGroup(
    @StringRes label: Int,
    positions: IntRange,
    selectedPosition: Int?,
    onSelect: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (position in positions) {
                val isSelected = selectedPosition == position
                val description = stringResource(R.string.fga_po_aoko_np_owner_a11y, position)
                val backgroundColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        colorResource(servantSlotColor(position))
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    label = "Aoko starting slot color",
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = backgroundColor,
                    tonalElevation = if (isSelected) 0.dp else 2.dp,
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .semantics {
                            contentDescription = description
                            selected = isSelected
                        },
                    onClick = { onSelect(position) },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            position.toString(),
                            textAlign = TextAlign.Center,
                            color = if (isSelected) {
                                backgroundColor.slotText()
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AokoTransformHelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.fga_po_aoko_np_entry)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.fga_po_np_transform_help))
                Text(
                    stringResource(R.string.fga_po_strict_requires_accessibility),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.ok))
            }
        },
    )
}

@Composable
fun ButtonWithIcon(
    @StringRes text: Int,
    icon: VectorIcon,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconDescription: String? = "button icon",
) {
    Button(
        enabled = enabled,
        onClick = onClick,
        modifier = modifier,
    ) {
        Icon(
            icon.asPainter(),
            contentDescription = iconDescription,
            modifier = Modifier
                .padding(end = 16.dp)
                .size(20.dp),
        )

        Text(stringResource(text))
    }
}
