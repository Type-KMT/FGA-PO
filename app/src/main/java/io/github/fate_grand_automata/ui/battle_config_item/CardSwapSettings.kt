package io.github.fate_grand_automata.ui.battle_config_item

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.fate_grand_automata.R
import io.github.fate_grand_automata.prefs.core.BattleConfigCore
import io.github.fate_grand_automata.ui.prefs.SwitchPreference
import io.github.fate_grand_automata.util.LocalCardSwapTemplate
import io.github.fate_grand_automata.util.LocalPngFileContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CardSwapSettings(config: BattleConfigCore) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var hasTemplate by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        hasTemplate = withContext(Dispatchers.IO) { LocalCardSwapTemplate.read(context) != null }
    }

    val picker = rememberLauncherForActivityResult(LocalPngFileContract()) { uri ->
        if (uri != null && !busy) {
            busy = true
            scope.launch {
                try {
                    val imported = withContext(Dispatchers.IO) {
                        runCatching { LocalCardSwapTemplate.import(context, uri) }.isSuccess
                    }
                    result = if (imported) R.string.fga_po_swap_imported else R.string.fga_po_swap_import_failed
                    hasTemplate = withContext(Dispatchers.IO) { LocalCardSwapTemplate.read(context) != null }
                } finally {
                    busy = false
                }
            }
        }
    }

    Column {
        config.cardSwapDetection.SwitchPreference(
            title = stringResource(R.string.fga_po_swap_enable),
            summary = stringResource(R.string.fga_po_swap_summary),
        )
        Text(
            stringResource(
                if (hasTemplate) R.string.fga_po_swap_template_stored else R.string.fga_po_swap_template_missing,
            ),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        TextButton(
            enabled = !busy,
            onClick = { picker.launch("image/png") },
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            Text(stringResource(R.string.fga_po_swap_import))
        }
        TextButton(
            enabled = !busy,
            onClick = {
                busy = true
                scope.launch {
                    try {
                        val removed = withContext(Dispatchers.IO) { LocalCardSwapTemplate.remove(context) }
                        hasTemplate = withContext(Dispatchers.IO) { LocalCardSwapTemplate.read(context) != null }
                        result = if (removed) R.string.fga_po_swap_removed else R.string.fga_po_swap_import_failed
                    } finally {
                        busy = false
                    }
                }
            },
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            Text(stringResource(R.string.fga_po_swap_remove))
        }
        result?.let {
            Text(
                stringResource(it),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }
}
