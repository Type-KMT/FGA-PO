package io.github.fate_grand_automata.ui.skill_maker

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.fate_grand_automata.R
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.ServantColorPriority
import io.github.fate_grand_automata.ui.FGATitle
import io.github.fate_grand_automata.ui.VectorIcon
import io.github.fate_grand_automata.ui.icon

private fun servantSlotColor(position: Int): Int = when (position) {
    1 -> R.color.colorServant1
    2 -> R.color.colorServant2
    3 -> R.color.colorServant3
    else -> R.color.colorAccent
}

private fun cardColorRes(code: Char): Int = when (code) {
    'Q' -> R.color.colorQuick
    'A' -> R.color.colorArts
    else -> R.color.colorBuster
}

// Pick the higher-contrast foreground for FGA's red, blue, green and orange slot colors.
private fun Color.slotText() = if (luminance() > 0.179f) Color.Black else Color.White

internal fun resolveAttackDraft(draft: AttackDraft, inferredSlots: List<Int>): AutoSkillAction.Atk? =
    draft.toAtk(inferredSlots)

@Composable
private fun SelectNps(npSequence: String, onSelectServant: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        for (servantNumber in 1..3) {
            val position = npSequence.indexOf(servantNumber.toString())
            val isSelected = position >= 0
            val selectedColor = servantSlotColor(position + 1)
            val order = if (isSelected) stringResource(R.string.fga_po_atk_np_order, position + 1) else null

            val animatedColorState by animateColorAsState(
                targetValue = if (isSelected) {
                    colorResource(selectedColor)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                label = "NP position",
            )

            Surface(
                tonalElevation = 5.dp,
                shape = MaterialTheme.shapes.medium,
                color = animatedColorState,
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        selected = isSelected
                        if (order != null) stateDescription = order
                    }
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                onClick = { onSelectServant(servantNumber) },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.skill_maker_atk_servant_np, servantNumber),
                        textAlign = TextAlign.Center,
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
    numberOfNpSelected: Int,
    cardsBeforeNp: Int,
    enabled: Boolean,
    onCardsBeforeNpChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(R.string.skill_maker_atk_cards_before_np),
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            },
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (cardNumber in 0..2) {
                val isSelected = cardsBeforeNp == cardNumber
                val canSelect = enabled && numberOfNpSelected + cardNumber <= 3

                val animatedColorState by animateColorAsState(
                    targetValue = when {
                        isSelected && enabled -> colorResource(R.color.colorAccent)
                        isSelected -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        !canSelect -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    label = "Cards before NP color",
                )

                Surface(
                    tonalElevation = if (canSelect) 5.dp else 0.dp,
                    shape = MaterialTheme.shapes.medium,
                    color = animatedColorState,
                    modifier = Modifier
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
                                isSelected && enabled -> animatedColorState.slotText()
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

@Composable
fun SkillMakerAtk(
    wave: Int,
    turn: Int,
    editKey: String,
    initialDraft: AttackDraft,
    roster: OrderChangeRoster,
    isEditing: Boolean,
    canInsertTransformAttack: () -> Boolean,
    canReplaceAttack: (AutoSkillAction.Atk) -> Boolean,
    hasCompetingNpSpam: (Int, Int) -> Boolean,
    onCancel: () -> Unit,
    onApply: (AutoSkillAction.Atk) -> Unit,
    onNextWave: (AutoSkillAction.Atk) -> Unit,
    onNextTurn: (AutoSkillAction.Atk) -> Unit,
) {
    var npSequence by rememberSaveable(editKey) { mutableStateOf(initialDraft.npSequence) }
    var cardsBeforeNp by rememberSaveable(editKey) { mutableIntStateOf(initialDraft.cardsBeforeNp) }
    var transformEnabled by rememberSaveable(editKey) { mutableStateOf(initialDraft.transformEnabled) }
    var chosenOwner by rememberSaveable(editKey) { mutableStateOf(initialDraft.chosenOwner) }
    var aokoNpQb by rememberSaveable(editKey) { mutableStateOf(initialDraft.aokoNpQb) }
    var strictMode by rememberSaveable(editKey) { mutableStateOf(initialDraft.strictMode) }
    var strictSequence by rememberSaveable(editKey) { mutableStateOf(initialDraft.strictSequence) }
    var strictOwner by rememberSaveable(editKey) { mutableIntStateOf(initialDraft.strictOwner) }
    var preservedServantColorsToken by rememberSaveable(editKey) {
        mutableStateOf(initialDraft.preservedServantColors?.toString())
    }
    var showTransformHelp by rememberSaveable(editKey) { mutableStateOf(false) }
    var showStrictHelp by rememberSaveable(editKey) { mutableStateOf(false) }
    var showOwnerPicker by rememberSaveable(editKey) { mutableStateOf(false) }
    var showStrictOwnerPicker by rememberSaveable(editKey) { mutableStateOf(false) }
    var conflictDialog by rememberSaveable(editKey) { mutableStateOf(false) }
    var submitted by remember(editKey) { mutableStateOf(false) }

    val preservedServantColors = remember(preservedServantColorsToken) {
        preservedServantColorsToken?.let { token ->
            ServantColorPriority.parse(token)
        }
    }

    val draft = AttackDraft(
        npSequence = npSequence,
        cardsBeforeNp = if (transformEnabled && aokoNpQb) 0 else cardsBeforeNp,
        transformEnabled = transformEnabled,
        chosenOwner = chosenOwner,
        aokoNpQb = aokoNpQb,
        strictMode = strictMode,
        strictSequence = strictSequence,
        strictOwner = strictOwner,
        preservedServantColors = preservedServantColors,
    )
    val inferredSlots = roster.frontSlots
    val attack = resolveAttackDraft(draft, inferredSlots)
    val effectiveOwner = draft.effectiveTransformOwner(inferredSlots)
    val effectiveCardsBeforeNp = draft.effectiveCardsBeforeNp()

    if (conflictDialog) {
        AlertDialog(
            onDismissRequest = { conflictDialog = false },
            title = { Text(stringResource(R.string.skill_maker_atk_header)) },
            text = {
                Text(
                    stringResource(
                        if (isEditing) {
                            R.string.fga_po_atk_replace_conflict
                        } else {
                            R.string.fga_po_aoko_np_insertion_conflict
                        },
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = { conflictDialog = false }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }

    if (showTransformHelp) {
        NpTransformInfoDialog(onDismiss = { showTransformHelp = false })
    }

    if (showStrictHelp) {
        StrictOrderInfoDialog(onDismiss = { showStrictHelp = false })
    }

    if (showOwnerPicker) {
        PartySlotPickerDialog(
            title = stringResource(R.string.fga_po_atk_pick_start_slot),
            allowAny = false,
            selectedSlot = effectiveOwner ?: 1,
            roster = roster,
            onSelect = { slot ->
                chosenOwner = slot
                showOwnerPicker = false
            },
            onDismiss = { showOwnerPicker = false },
        )
    }

    if (showStrictOwnerPicker) {
        PartySlotPickerDialog(
            title = stringResource(R.string.fga_po_atk_pick_target_slot),
            allowAny = true,
            selectedSlot = strictOwner,
            roster = roster,
            onSelect = { slot ->
                strictOwner = slot
                showStrictOwnerPicker = false
            },
            onDismiss = { showStrictOwnerPicker = false },
        )
    }

    fun proceed(onSubmit: (AutoSkillAction.Atk) -> Unit) {
        if (submitted) return
        val current = resolveAttackDraft(draft, inferredSlots) ?: return
        if (isEditing) {
            if (!canReplaceAttack(current)) {
                conflictDialog = true
                return
            }
        } else {
            if ((current.npTransformOwner != null || current.strictCards != null) && !canInsertTransformAttack()) {
                conflictDialog = true
                return
            }
        }
        submitted = true
        onSubmit(current)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 1. Header
        Box(modifier = Modifier.fillMaxWidth()) {
            FGATitle(
                stringResource(R.string.skill_maker_atk_header),
                modifier = Modifier.align(Alignment.Center),
            )
            Column(
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.align(Alignment.CenterEnd),
            ) {
                Text(
                    stringResource(R.string.skill_maker_main_wave, wave),
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    stringResource(R.string.skill_maker_main_turn, turn),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }

        // 2. Primary NP row
        SelectNps(
            npSequence = npSequence,
            onSelectServant = { servantNumber ->
                if (strictMode) {
                    strictMode = false
                    strictSequence = ""
                    strictOwner = 0
                    npSequence = servantNumber.toString()
                    cardsBeforeNp = 0
                    transformEnabled = false
                    aokoNpQb = false
                    chosenOwner = null
                    return@SelectNps
                }

                val position = npSequence.indexOf(servantNumber.toString())
                val isSelected = position >= 0
                val newSeq = when {
                    isSelected -> npSequence.removeRange(position, position + 1)
                    transformEnabled -> npSequence + servantNumber
                    effectiveCardsBeforeNp + npSequence.length < 3 -> npSequence + servantNumber
                    else -> npSequence.dropLast(1) + servantNumber
                }
                npSequence = newSeq
                if (newSeq.length != 1) {
                    transformEnabled = false
                    aokoNpQb = false
                    chosenOwner = null
                }
                if (cardsBeforeNp + newSeq.length > 3) {
                    cardsBeforeNp = (3 - newSeq.length).coerceAtLeast(0)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        if (npSequence.length > 1) {
            Text(
                text = npSequence.toList().joinToString(" → "),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // 3. Context-sensitive single secondary strip
        val showTransformStrip = !strictMode && npSequence.length == 1
        val showStrictStrip = npSequence.isEmpty()
        val showPreservedChip = !strictMode && !transformEnabled && preservedServantColors != null

        if (showTransformStrip || showStrictStrip || showPreservedChip) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (showTransformStrip && !showPreservedChip) {
                    FilterChip(
                        selected = transformEnabled,
                        onClick = {
                            if (transformEnabled) {
                                transformEnabled = false
                                aokoNpQb = false
                                chosenOwner = null
                            } else {
                                transformEnabled = true
                            }
                        },
                        label = { Text(stringResource(R.string.fga_po_atk_np_transform)) },
                    )
                    IconButton(onClick = { showTransformHelp = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Default.Help,
                            contentDescription = stringResource(R.string.help),
                        )
                    }
                    if (transformEnabled) {
                        val field = npSequence[0].digitToInt()
                        val inferred = roster.inferredSlotForField(field)
                        val displayOwner = effectiveOwner ?: inferred
                        val isSwappedInferred = inferred != field && chosenOwner == null
                        AssistChip(
                            onClick = { showOwnerPicker = true },
                            modifier = Modifier.sizeIn(minHeight = 48.dp),
                            label = {
                                Text(
                                    stringResource(
                                        if (isSwappedInferred) {
                                            R.string.fga_po_atk_start_slot_swapped
                                        } else {
                                            R.string.fga_po_atk_start_slot
                                        },
                                        displayOwner,
                                    ),
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                )
                            },
                        )
                        FilterChip(
                            selected = !aokoNpQb,
                            onClick = { aokoNpQb = false },
                            label = { Text(stringResource(R.string.fga_po_atk_follow_up_priority)) },
                        )
                        FilterChip(
                            selected = aokoNpQb,
                            onClick = {
                                aokoNpQb = true
                                cardsBeforeNp = 0
                            },
                            label = { Text(stringResource(R.string.fga_po_atk_follow_up_qb)) },
                        )
                    }
                } else if (showStrictStrip && !showPreservedChip) {
                    FilterChip(
                        selected = strictMode,
                        onClick = {
                            if (strictMode) {
                                strictMode = false
                                strictSequence = ""
                                strictOwner = 0
                            } else {
                                strictMode = true
                                transformEnabled = false
                                aokoNpQb = false
                            }
                        },
                        label = { Text(stringResource(R.string.fga_po_atk_strict_order)) },
                    )
                    IconButton(onClick = { showStrictHelp = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = stringResource(R.string.help),
                        )
                    }
                    if (strictMode) {
                        val targetLabel = if (strictOwner == 0) {
                            stringResource(R.string.fga_po_strict_any_owner)
                        } else {
                            "#$strictOwner"
                        }
                        AssistChip(
                            onClick = { showStrictOwnerPicker = true },
                            modifier = Modifier.sizeIn(minHeight = 48.dp),
                            label = {
                                Text(stringResource(R.string.fga_po_atk_target_slot, targetLabel))
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                )
                            },
                        )
                        for (slotIndex in 0 until 3) {
                            val code = strictSequence.getOrNull(slotIndex)
                            StrictCardSlotBadge(
                                index = slotIndex,
                                code = code,
                                onRemove = {
                                    strictSequence = strictSequence.removeRange(slotIndex, slotIndex + 1)
                                },
                            )
                        }
                    }
                }

                if (showPreservedChip) {
                    InputChip(
                        selected = true,
                        onClick = { preservedServantColorsToken = null },
                        label = {
                            Text(
                                stringResource(
                                    R.string.fga_po_atk_color_priority_chip,
                                    preservedServantColors.summary(),
                                ),
                            )
                        },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
            }
        }

        if (showTransformStrip && transformEnabled && !aokoNpQb && effectiveOwner != null &&
            hasCompetingNpSpam(wave, effectiveOwner)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.fga_po_atk_competing_np_spam_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        // 4. Bottom Action Row
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (!strictMode) {
                CardsBeforeNp(
                    numberOfNpSelected = npSequence.length,
                    cardsBeforeNp = effectiveCardsBeforeNp,
                    enabled = !(transformEnabled && aokoNpQb),
                    onCardsBeforeNpChange = { cardsBeforeNp = it },
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(
                        Triple('Q', R.string.skill_maker_quick, R.color.colorQuick),
                        Triple('A', R.string.skill_maker_arts, R.color.colorArts),
                        Triple('B', R.string.skill_maker_buster, R.color.colorBuster),
                    ).forEach { (code, label, colorRes) ->
                        val bg = colorResource(colorRes)
                        Button(
                            enabled = strictSequence.length < 3,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = bg,
                                contentColor = bg.slotText(),
                            ),
                            modifier = Modifier.sizeIn(minHeight = 48.dp),
                            onClick = { strictSequence += code },
                        ) {
                            Text(stringResource(label))
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isEditing) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.sizeIn(minHeight = 48.dp),
                    ) {
                        Text(stringResource(android.R.string.cancel))
                    }
                    Button(
                        enabled = attack != null,
                        onClick = { proceed(onApply) },
                        modifier = Modifier.sizeIn(minHeight = 48.dp),
                    ) {
                        Text(stringResource(R.string.fga_po_atk_apply))
                    }
                } else {
                    Button(
                        enabled = attack != null,
                        onClick = { proceed(onNextTurn) },
                        modifier = Modifier.sizeIn(minHeight = 48.dp),
                    ) {
                        Text(
                            stringResource(R.string.skill_maker_atk_next_turn),
                            textAlign = TextAlign.Center,
                        )
                    }
                    ButtonWithIcon(
                        text = R.string.skill_maker_atk_next_wave,
                        icon = icon(Icons.Default.FastForward),
                        iconDescription = null,
                        enabled = attack != null,
                        onClick = { proceed(onNextWave) },
                        modifier = Modifier.sizeIn(minHeight = 48.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StrictCardSlotBadge(index: Int, code: Char?, onRemove: () -> Unit) {
    if (code != null) {
        val bg = colorResource(cardColorRes(code))
        val fg = bg.slotText()
        val description = stringResource(R.string.fga_po_atk_remove_card_a11y, index + 1, code.toString())
        Surface(
            shape = MaterialTheme.shapes.small,
            color = bg,
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .semantics { contentDescription = description },
            onClick = onRemove,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(text = code.toString(), color = fg, style = MaterialTheme.typography.labelLarge)
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    } else {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = (index + 1).toString(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun PartySlotPickerDialog(
    title: String,
    allowAny: Boolean,
    selectedSlot: Int,
    roster: OrderChangeRoster,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (allowAny) {
                    FilterChip(
                        selected = selectedSlot == 0,
                        onClick = { onSelect(0) },
                        label = { Text(stringResource(R.string.fga_po_strict_any_owner)) },
                        modifier = Modifier.sizeIn(minHeight = 48.dp),
                    )
                }
                PartySlotPickerGroup(
                    label = R.string.skill_maker_order_change_starting_member,
                    positions = 1..3,
                    selectedSlot = selectedSlot,
                    roster = roster,
                    onSelect = onSelect,
                )
                PartySlotPickerGroup(
                    label = R.string.skill_maker_order_change_sub_member,
                    positions = 4..6,
                    selectedSlot = selectedSlot,
                    roster = roster,
                    onSelect = onSelect,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
private fun PartySlotPickerGroup(
    @StringRes label: Int,
    positions: IntRange,
    selectedSlot: Int,
    roster: OrderChangeRoster,
    onSelect: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (position in positions) {
                val isSelected = selectedSlot == position
                val currentField = roster.currentFieldForParty(position)
                val backgroundColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        colorResource(servantSlotColor(position))
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    label = "Party slot picker color",
                )
                val contentColor = if (isSelected) {
                    backgroundColor.slotText()
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = backgroundColor,
                    tonalElevation = if (isSelected) 0.dp else 2.dp,
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .semantics { selected = isSelected },
                    onClick = { onSelect(position) },
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "#$position",
                            color = contentColor,
                            style = MaterialTheme.typography.labelLarge,
                        )
                        if (currentField != null && (roster.hasOrderChange || currentField != position)) {
                            Text(
                                text = stringResource(R.string.fga_po_atk_field_hint, currentField),
                                color = contentColor.copy(alpha = 0.85f),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NpTransformInfoDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.fga_po_atk_np_transform)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.fga_po_atk_np_transform_info))
                Text(stringResource(R.string.fga_po_aoko_np_plain_help))
                Text(
                    stringResource(R.string.fga_po_aoko_np_deck),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    stringResource(R.string.fga_po_aoko_np_qb_help),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    stringResource(R.string.fga_po_strict_requires_accessibility),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun StrictOrderInfoDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.fga_po_atk_strict_order)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.fga_po_atk_strict_order_info))
                Text(
                    stringResource(R.string.fga_po_strict_requires_accessibility),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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

internal fun makeAtkAction(
    npSequence: String,
    cardsBeforeNp: Int,
    transformOwner: Int? = null,
    aokoNpQb: Boolean = false,
): AutoSkillAction.Atk? {
    if (aokoNpQb && transformOwner == null) return null
    return AttackDraft(
        npSequence = npSequence,
        cardsBeforeNp = cardsBeforeNp,
        transformEnabled = transformOwner != null,
        chosenOwner = transformOwner,
        aokoNpQb = aokoNpQb,
    ).toAtk(emptyList())
}

@Composable
fun ButtonWithIcon(
    @StringRes text: Int,
    icon: VectorIcon,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconDescription: String? = "button icon",
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    iconSpacing: Dp = 12.dp,
) {
    Button(
        enabled = enabled,
        onClick = onClick,
        contentPadding = contentPadding,
        modifier = modifier,
    ) {
        Icon(
            icon.asPainter(),
            contentDescription = iconDescription,
            modifier = Modifier
                .padding(end = iconSpacing)
                .size(20.dp),
        )

        Text(stringResource(text))
    }
}
