package io.github.fate_grand_automata.ui.skill_maker

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.fate_grand_automata.R
import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.StrictCardOrder
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.fate_grand_automata.ui.FGATitle
import io.github.fate_grand_automata.ui.VectorIcon
import io.github.fate_grand_automata.ui.icon

@Composable
private fun SelectNps(
    numberOfCardsSelected: Int,
    npSequence: String,
    onNpSequenceChange: (String) -> Unit,
    enabled: Boolean,
    compact: Boolean,
    fitWidth: Boolean,
    modifier: Modifier = Modifier,
) {
    val numberOfNPs = (1..3).count { it.toString() in npSequence }

    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        (1..3).map { servantNumber ->
            val isSelected = servantNumber.toString() in npSequence

            val canSelect = numberOfCardsSelected + numberOfNPs + 1 <= 3

            val selectedColor = when (npSequence.indexOf("$servantNumber")) {
                0 -> R.color.colorServant1
                1 -> R.color.colorServant2
                2 -> R.color.colorServant3
                else -> R.color.colorAccent
            }

            val animatedColorState by animateColorAsState(
                targetValue = when {
                    isSelected -> colorResource(selectedColor)
                    !canSelect -> MaterialTheme.colorScheme.surfaceVariant.copy(0.3f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                label = "Add animation to the changing of color",
            )

            Surface(
                enabled = enabled,
                tonalElevation = 5.dp,
                shape = MaterialTheme.shapes.medium,
                color = animatedColorState,
                modifier = (if (fitWidth) Modifier.weight(1f) else Modifier)
                    .padding(horizontal = 5.dp, vertical = if (compact) 2.dp else 5.dp)
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                onClick = {
                    val newNpSequence = when {
                        canSelect -> {
                            if (isSelected) {
                                npSequence.filter { m -> m.toString() != servantNumber.toString() }
                            } else {
                                npSequence + servantNumber
                            }
                        }

                        isSelected -> {
                            npSequence.filter { m -> m.toString() != servantNumber.toString() }
                        }

                        else -> {
                            npSequence.dropLast(1) + servantNumber
                        }
                    }
                    onNpSequenceChange(newNpSequence)
                },
            ) {
                val label = stringResource(R.string.skill_maker_atk_servant_np, servantNumber)
                Text(
                    if (compact) label.lineSequence().filter { it.isNotBlank() }.joinToString(" ") else label,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(
                        horizontal = if (compact) 7.dp else 16.dp,
                        vertical = if (compact) 6.dp else 16.dp,
                    ),
                    color = when {
                        isSelected -> Color.White
                        !canSelect -> Color.Unspecified.copy(alpha = 0.3f)
                        else -> Color.Unspecified
                    },

                )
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
    mustStartWithNp: Boolean,
) {
    Column(
        modifier = modifier,
    ) {
        Text(
            stringResource(R.string.skill_maker_atk_cards_before_np),
            style = MaterialTheme.typography.labelMedium,
        )

        Row {
            (0..2).map { cardNumber ->
                val isSelected = cardsBeforeNp == cardNumber

                val canSelect = numberOfNpSelected + cardNumber <= 3 && (!mustStartWithNp || cardNumber == 0)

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
                        .padding(0.dp, 5.dp, 10.dp, 5.dp),
                    enabled = canSelect,
                    onClick = {
                        if (canSelect) {
                            onCardsBeforeNpChange(cardNumber)
                        }
                    },
                ) {
                    Text(
                        cardNumber.toString(),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .padding(16.dp, 10.dp),
                        color = when {
                            isSelected -> Color.White
                            !canSelect -> Color.Unspecified.copy(alpha = 0.3f)
                            else -> Color.Unspecified
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun SkillMakerAtk(
    wave: Int,
    turn: Int,
    canInsertTransformAttack: () -> Boolean,
    onNextWave: (AutoSkillAction.Atk) -> Unit,
    onNextTurn: (AutoSkillAction.Atk) -> Unit,
) {
    var strictMode by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .padding(horizontal = 16.dp, vertical = if (strictMode) 16.dp else 4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(),
        ) {
            FGATitle(
                stringResource(R.string.skill_maker_atk_header),
                modifier = Modifier.align(Alignment.Center),
            )
            Column(
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.align(Alignment.CenterEnd),
            ) {
                Text(stringResource(R.string.skill_maker_main_wave, wave))

                Text(stringResource(R.string.skill_maker_main_turn, turn))
            }
        }

        var npSequence by rememberSaveable { mutableStateOf("") }
        var cardsBeforeNp by rememberSaveable { mutableIntStateOf(0) }
        var transformOwner by rememberSaveable { mutableStateOf<Int?>(null) }
        var aokoNpQb by rememberSaveable { mutableStateOf(false) }
        var editing by rememberSaveable { mutableStateOf(false) }
        val transforming = transformOwner != null

        val attack = makeAtkAction(npSequence, cardsBeforeNp, transformOwner, aokoNpQb)
        val multiple = npSequence.length > 1
        var strictSequence by rememberSaveable { mutableStateOf("") }
        var strictOwner by rememberSaveable { mutableIntStateOf(0) }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                when {
                    strictMode -> stringResource(R.string.fga_po_strict_order)

                    transforming && attack != null -> stringResource(
                        R.string.fga_po_aoko_np_active,
                        npSequence.single().digitToInt(),
                        requireNotNull(attack.npTransformOwner).position,
                        stringResource(if (aokoNpQb) R.string.fga_po_aoko_np_qb else R.string.fga_po_aoko_np_plain),
                        SkillMakerEntry.Action(attack).toString(),
                    )

                    multiple -> stringResource(R.string.fga_po_aoko_np_chain_limit)

                    else -> stringResource(R.string.fga_po_normal_priority)
                },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
            )
            val strictModeLabel = stringResource(R.string.fga_po_strict_order)
            Switch(
                checked = strictMode,
                enabled = !transforming,
                onCheckedChange = { strictMode = it },
                modifier = Modifier.semantics { contentDescription = strictModeLabel },
            )
        }

        if (strictMode) {
            val order = if (strictSequence.length == 3 && strictSequence.all { it in "QAB" }) {
                StrictCardOrder(
                    colors = strictSequence.map { code ->
                        when (code) {
                            'Q' -> CardTypeEnum.Quick
                            'A' -> CardTypeEnum.Arts
                            else -> CardTypeEnum.Buster
                        }
                    },
                    owner = TeamSlot.list.firstOrNull { it.position == strictOwner },
                )
            } else {
                null
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    stringResource(R.string.fga_po_strict_help),
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    listOf("Q", "A", "B").forEach { code ->
                        Button(
                            enabled = strictSequence.length < 3,
                            onClick = { strictSequence += code },
                        ) {
                            Text(code)
                        }
                    }
                    TextButton(
                        enabled = strictSequence.isNotEmpty(),
                        onClick = { strictSequence = strictSequence.dropLast(1) },
                    ) {
                        Text(stringResource(R.string.fga_po_strict_undo))
                    }
                    Text(
                        text = strictSequence.padEnd(3, '–'),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                Text(stringResource(R.string.fga_po_strict_owner))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    (0..6).forEach { position ->
                        FilterChip(
                            selected = strictOwner == position,
                            onClick = { strictOwner = position },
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
                if (order != null) {
                    Text(
                        stringResource(R.string.fga_po_strict_command_preview, order.toString()),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Button(
                    enabled = order != null,
                    onClick = {
                        order?.let { onNextTurn(AutoSkillAction.Atk(emptySet(), 0, strictCards = it)) }
                    },
                    modifier = Modifier.padding(end = 16.dp),
                ) {
                    Text(stringResource(R.string.skill_maker_atk_next_turn))
                }

                ButtonWithIcon(
                    text = R.string.skill_maker_atk_next_wave,
                    icon = icon(Icons.Default.FastForward),
                    iconDescription = null,
                    enabled = order != null,
                    onClick = {
                        order?.let { onNextWave(AutoSkillAction.Atk(emptySet(), 0, strictCards = it)) }
                    },
                )
            }
            return@Column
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

        fun proceed(next: (AutoSkillAction.Atk) -> Unit) {
            if (submitted || editing || strictMode) return
            val current = makeAtkAction(npSequence, cardsBeforeNp, transformOwner, aokoNpQb) ?: return
            if (current.npTransformOwner != null) {
                if (!canInsertTransformAttack()) {
                    insertionConflict = true
                    return
                }
                submitted = true
            }
            next(current)
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            val fitWidth = maxWidth < 520.dp
            val compact = maxHeight < 216.dp || fitWidth
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SelectNps(
                    numberOfCardsSelected = cardsBeforeNp,
                    npSequence = npSequence,
                    onNpSequenceChange = { npSequence = it },
                    enabled = !transforming,
                    compact = compact,
                    fitWidth = fitWidth,
                    modifier = if (fitWidth) {
                        Modifier.fillMaxWidth()
                    } else {
                        Modifier.horizontalScroll(rememberScrollState())
                    },
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    OutlinedButton(
                        enabled = !multiple,
                        onClick = { editing = true },
                        modifier = Modifier.sizeIn(minHeight = 48.dp),
                    ) {
                        val entry = if (transforming) R.string.fga_po_aoko_np_edit else R.string.fga_po_aoko_np_entry
                        Text(stringResource(entry))
                    }
                    if (transforming) {
                        TextButton(
                            onClick = {
                                transformOwner = null
                                aokoNpQb = false
                            },
                            modifier = Modifier.sizeIn(minHeight = 48.dp),
                        ) {
                            Text(stringResource(R.string.fga_po_aoko_np_clear))
                        }
                    }
                }
            }
        }

        if (editing) {
            AokoNpDialog(
                initialField = npSequence.singleOrNull()?.digitToIntOrNull() ?: 0,
                initialOwner = transformOwner,
                initialQb = aokoNpQb,
                cardsBefore = cardsBeforeNp,
                onDismiss = { editing = false },
                onApply = { field, owner, qb, before ->
                    npSequence = field.toString()
                    transformOwner = owner
                    aokoNpQb = qb
                    cardsBeforeNp = before
                    editing = false
                },
            )
        }

        // Measure the card-count group before wrapping the action buttons. Long translations
        // or large fonts must not squeeze any card-count button to zero width.
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.Center,
        ) {
            CardsBeforeNp(
                numberOfNpSelected = npSequence.length,
                cardsBeforeNp = cardsBeforeNp,
                onCardsBeforeNpChange = { cardsBeforeNp = it },
                mustStartWithNp = aokoNpQb,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)) {
                Button(
                    enabled = attack != null,
                    onClick = { proceed(onNextTurn) },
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
                )
            }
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
private fun AokoPositions(
    @StringRes label: Int,
    @StringRes description: Int,
    positions: IntRange,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (position in positions) {
                val name = stringResource(description, position)
                FilterChip(
                    selected = selected == position,
                    onClick = { onSelect(position) },
                    label = { Text(position.toString()) },
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .semantics { contentDescription = name },
                )
            }
        }
    }
}

@Composable
private fun AokoNpDialog(
    initialField: Int,
    initialOwner: Int?,
    initialQb: Boolean,
    cardsBefore: Int,
    onDismiss: () -> Unit,
    onApply: (Int, Int, Boolean, Int) -> Unit,
) {
    var field by rememberSaveable { mutableIntStateOf(initialField) }
    // Null follows the field until the user explicitly chooses a party position, even the same one.
    var chosenOwner by rememberSaveable { mutableStateOf(initialOwner) }
    var qb by rememberSaveable { mutableStateOf(initialQb) }
    val owner = chosenOwner ?: field
    val before = if (qb) 0 else cardsBefore
    val preview = makeAtkAction(field.toString(), before, owner, qb)
    val changingField = initialField != 0 && initialField != field
    val resetting = before != cardsBefore

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .sizeIn(maxWidth = 560.dp)
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(stringResource(R.string.fga_po_aoko_np_entry), style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (preview == null) {
                            stringResource(R.string.fga_po_aoko_np_choose_field)
                        } else {
                            stringResource(
                                R.string.fga_po_aoko_np_preview,
                                field,
                                owner,
                                SkillMakerEntry.Action(preview).toString(),
                            )
                        },
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        AokoPositions(
                            R.string.fga_po_aoko_np_field,
                            R.string.fga_po_aoko_np_field_a11y,
                            1..3,
                            field,
                        ) { field = it }
                        AokoPositions(
                            R.string.fga_po_aoko_np_owner,
                            R.string.fga_po_aoko_np_owner_a11y,
                            1..6,
                            owner,
                        ) { chosenOwner = it }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            modifier = Modifier.sizeIn(minHeight = 48.dp),
                            selected = !qb,
                            onClick = { qb = false },
                            label = { Text(stringResource(R.string.fga_po_aoko_np_plain)) },
                        )
                        FilterChip(
                            modifier = Modifier.sizeIn(minHeight = 48.dp),
                            selected = qb,
                            onClick = { qb = true },
                            label = { Text(stringResource(R.string.fga_po_aoko_np_qb)) },
                        )
                    }
                    Text(
                        stringResource(if (qb) R.string.fga_po_aoko_np_qb_help else R.string.fga_po_aoko_np_plain_help),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        stringResource(R.string.fga_po_strict_requires_accessibility),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        stringResource(R.string.fga_po_aoko_np_save_help),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (changingField) {
                        Text(stringResource(R.string.fga_po_aoko_np_change_field, initialField, field))
                    }
                    if (resetting) {
                        Text(stringResource(R.string.fga_po_aoko_np_change_count, cardsBefore))
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.sizeIn(minHeight = 48.dp)) {
                        Text(stringResource(android.R.string.cancel))
                    }
                    Button(
                        enabled = preview != null,
                        modifier = Modifier.sizeIn(minHeight = 48.dp),
                        onClick = {
                            val current = makeAtkAction(
                                field.toString(),
                                if (qb) 0 else cardsBefore,
                                chosenOwner ?: field,
                                qb,
                            )
                            if (current != null && current == preview) onApply(field, owner, qb, before)
                        },
                    ) {
                        val label = when {
                            resetting -> R.string.fga_po_aoko_np_apply_zero
                            changingField -> R.string.fga_po_aoko_np_apply_change
                            else -> R.string.fga_po_aoko_np_apply
                        }
                        Text(stringResource(label))
                    }
                }
            }
        }
    }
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
