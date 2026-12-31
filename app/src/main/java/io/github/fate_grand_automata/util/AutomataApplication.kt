package io.github.fate_grand_automata.util

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import dagger.hilt.android.HiltAndroidApp
import io.github.fate_grand_automata.prefs.core.AppThemeMode
import io.github.fate_grand_automata.prefs.core.PrefsCore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.opencv.android.OpenCVLoader
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class AutomataApplication : Application() {
    @Inject
    lateinit var prefsCore: PrefsCore

    override fun onCreate() {
        super.onCreate()

        // Apply before the first Activity inflates, including after a process restart.
        val theme = prefsCore.appTheme
        AppCompatDelegate.setDefaultNightMode(theme.get().nightMode)
        CoroutineScope(Dispatchers.Main.immediate).launch {
            theme.asFlow().collect { AppCompatDelegate.setDefaultNightMode(it.nightMode) }
        }

        initLogging()

        OpenCVLoader.initLocal()
    }

    private fun initLogging() {
        Timber.plant(FgaTree())
    }
}

internal val Context.appThemePreference
    get() = (applicationContext as AutomataApplication).prefsCore.appTheme

internal val AppThemeMode.nightMode: Int
    get() = when (this) {
        AppThemeMode.System -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        AppThemeMode.Light -> AppCompatDelegate.MODE_NIGHT_NO
        AppThemeMode.Dark, AppThemeMode.Oled -> AppCompatDelegate.MODE_NIGHT_YES
    }
