package io.github.fate_grand_automata.util

import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContracts

/** Prefer local content in the system picker; the provider may interpret the flag. */
class LocalImageFileContract : ActivityResultContracts.GetContent() {
    override fun createIntent(context: Context, input: String): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}
