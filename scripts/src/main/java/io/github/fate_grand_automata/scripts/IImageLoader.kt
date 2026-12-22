package io.github.fate_grand_automata.scripts

import io.github.fate_grand_automata.SupportImageKind
import io.github.fate_grand_automata.scripts.enums.GameServer
import io.github.fate_grand_automata.scripts.enums.MaterialEnum
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.lib_automata.Pattern

interface IImageLoader {
    operator fun get(img: Images, gameServer: GameServer? = null): Pattern

    fun loadSupportPattern(kind: SupportImageKind, name: String): List<Pattern>

    fun loadMaterial(material: MaterialEnum): Pattern

    /** Optional per-device JP card-swap template. Never uses server assets or a network source. */
    fun readLocalCardSwapTemplate(): ByteArray? = null

    /** Returns an independently owned pattern; the run must close it after matching. */
    fun loadLocalCardSwapPattern(bytes: ByteArray): Pattern = error("Local card-swap template unsupported")

    /** Local, explicitly imported before/after portraits; caller owns both patterns. */
    fun loadLocalNpFormTemplates(owner: TeamSlot): Pair<Pattern, Pattern>? = null

    fun clearImageCache()

    fun clearSupportCache()
}
