package io.github.fate_grand_automata.ui.battle_config_item

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.fate_grand_automata.R
import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.fate_grand_automata.util.LocalImageFileContract
import io.github.fate_grand_automata.util.LocalNpFormTemplates
import io.github.fate_grand_automata.util.SelectedNpPortrait
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun NpFormTemplateSettings() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var position by rememberSaveable { mutableIntStateOf(1) }
    var pendingPosition by rememberSaveable { mutableIntStateOf(0) }
    var selectingBefore by rememberSaveable { mutableStateOf(true) }
    var field by rememberSaveable(position) { mutableIntStateOf(if (position <= 3) position else 1) }
    val owner = TeamSlot.list[position - 1]
    // Pending pixels live only in memory; owner changes intentionally discard incomplete pairs.
    var before by remember(position, field) { mutableStateOf<SelectedNpPortrait?>(null) }
    var after by remember(position, field) { mutableStateOf<SelectedNpPortrait?>(null) }
    var hasPair by remember(position) { mutableStateOf(false) }
    var result by remember(position) { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(position) {
        hasPair = withContext(Dispatchers.IO) { LocalNpFormTemplates.hasPair(context, owner) }
    }

    val picker = rememberLauncherForActivityResult(LocalImageFileContract()) { uri ->
        // A stale result from a different owner cannot change the pending pair.
        if (uri != null && pendingPosition == position && !busy) {
            val isBefore = selectingBefore
            busy = true
            scope.launch {
                try {
                    val bytes = withContext(Dispatchers.IO) {
                        runCatching { LocalNpFormTemplates.select(context, uri, FieldSlot.list[field - 1]) }.getOrNull()
                    }
                    if (isBefore) before = bytes else after = bytes
                    if (bytes != null) {
                        result = null
                    } else {
                        result = R.string.fga_po_np_pair_invalid
                    }
                } finally {
                    busy = false
                }
            }
        }
        pendingPosition = 0
    }

    fun select(isBefore: Boolean) {
        selectingBefore = isBefore
        pendingPosition = position
        picker.launch("image/*")
    }

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(stringResource(R.string.fga_po_np_pair_title), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.fga_po_np_pair_help), style = MaterialTheme.typography.bodySmall)
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            (1..6).forEach { member ->
                FilterChip(
                    selected = position == member,
                    enabled = !busy && pendingPosition == 0,
                    onClick = { position = member },
                    label = { Text(member.toString()) },
                )
            }
        }
        Text(stringResource(R.string.fga_po_np_pair_field), style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (1..3).forEach { slot ->
                FilterChip(
                    selected = field == slot,
                    enabled = !busy && pendingPosition == 0,
                    onClick = { field = slot },
                    label = { Text(slot.toString()) },
                )
            }
        }
        Text(
            stringResource(if (hasPair) R.string.fga_po_np_pair_stored else R.string.fga_po_np_pair_missing),
            style = MaterialTheme.typography.bodySmall,
        )
        TextButton(enabled = !busy && pendingPosition == 0, onClick = { select(true) }) {
            Text(
                stringResource(
                    if (before == null) R.string.fga_po_np_pair_before else R.string.fga_po_np_pair_before_ready,
                ),
            )
        }
        before?.let { PortraitPreview(it, R.string.fga_po_np_pair_before) }
        TextButton(enabled = !busy && pendingPosition == 0, onClick = { select(false) }) {
            Text(
                stringResource(
                    if (after == null) R.string.fga_po_np_pair_after else R.string.fga_po_np_pair_after_ready,
                ),
            )
        }
        after?.let { PortraitPreview(it, R.string.fga_po_np_pair_after) }
        TextButton(
            enabled = before != null && after != null && !busy && pendingPosition == 0,
            onClick = {
                val first = before
                val second = after
                if (first != null && second != null) {
                    busy = true
                    scope.launch {
                        try {
                            val saved = withContext(Dispatchers.IO) {
                                runCatching {
                                    LocalNpFormTemplates.save(context, owner, first.template, second.template)
                                }.isSuccess
                            }
                            if (saved) {
                                before = null
                                after = null
                            }
                            hasPair = withContext(Dispatchers.IO) { LocalNpFormTemplates.hasPair(context, owner) }
                            result = if (saved) R.string.fga_po_np_pair_saved else R.string.fga_po_np_pair_invalid
                        } finally {
                            busy = false
                        }
                    }
                }
            },
        ) {
            Text(stringResource(R.string.fga_po_np_pair_save))
        }
        TextButton(
            enabled = !busy && pendingPosition == 0,
            onClick = {
                busy = true
                scope.launch {
                    try {
                        val removed = withContext(Dispatchers.IO) { LocalNpFormTemplates.remove(context, owner) }
                        hasPair = withContext(Dispatchers.IO) { LocalNpFormTemplates.hasPair(context, owner) }
                        result = if (removed) R.string.fga_po_np_pair_removed else R.string.fga_po_np_pair_invalid
                    } finally {
                        busy = false
                    }
                }
            },
        ) {
            Text(stringResource(R.string.fga_po_np_pair_remove))
        }
        result?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun PortraitPreview(selected: SelectedNpPortrait, label: Int) {
    val image = remember(selected) {
        BitmapFactory.decodeByteArray(selected.preview, 0, selected.preview.size)?.asImageBitmap()
    }
    image?.let {
        Image(
            bitmap = it,
            contentDescription = stringResource(label),
            modifier = Modifier.size(96.dp),
        )
    }
}
