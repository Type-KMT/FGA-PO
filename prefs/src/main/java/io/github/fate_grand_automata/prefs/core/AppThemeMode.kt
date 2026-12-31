package io.github.fate_grand_automata.prefs.core

enum class AppThemeMode {
    System,
    Light,
    Dark,
    Oled,
}

fun PrefMaker.appThemeMode() = enum("po_app_theme", AppThemeMode.System)
