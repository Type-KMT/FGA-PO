package io.github.fate_grand_automata.ui.battle_config_item

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.fate_grand_automata.R
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.fate_grand_automata.util.LocalNpFormTemplates
import io.github.fate_grand_automata.util.LocalPngFileContract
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
    val owner = TeamSlot.list[position - 1]
    // Pending pixels live only in memory; owner changes intentionally discard incomplete pairs.
    var before by remember(position) { mutableStateOf<ByteArray?>(null) }
    var after by remember(position) { mutableStateOf<ByteArray?>(null) }
    var hasPair by remember(position) { mutableStateOf(false) }
    var result by remember(position) { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(position) {
        hasPair = withContext(Dispatchers.IO) { LocalNpFormTemplates.hasPair(context, owner) }
    }

    val picker = rememberLauncherForActivityResult(LocalPngFileContract()) { uri ->
        // A stale result from a different owner cannot change the pending pair.
        if (uri != null && pendingPosition == position && !busy) {
            val isBefore = selectingBefore
            busy = true
            scope.launch {
                try {
                    val bytes = withContext(Dispatchers.IO) {
                        runCatching { LocalNpFormTemplates.select(context, uri) }.getOrNull()
                    }
                    if (bytes != null) {
                        if (isBefore) before = bytes else after = bytes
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
        picker.launch("image/png")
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
        TextButton(enabled = !busy && pendingPosition == 0, onClick = { select(false) }) {
            Text(
                stringResource(
                    if (after == null) R.string.fga_po_np_pair_after else R.string.fga_po_np_pair_after_ready,
                ),
            )
        }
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
                                runCatching { LocalNpFormTemplates.save(context, owner, first, second) }.isSuccess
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
