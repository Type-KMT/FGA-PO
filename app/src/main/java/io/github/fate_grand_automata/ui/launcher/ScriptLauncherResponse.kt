package io.github.fate_grand_automata.ui.launcher

sealed class ScriptLauncherResponse {
    data object Cancel : ScriptLauncherResponse()
    data class FP(val limit: Int?) : ScriptLauncherResponse()
    data class Lottery(val giftBox: GiftBox?) : ScriptLauncherResponse()

    data class GiftBox(val maxGoldEmberStackSize: Int, val maxGoldEmberTotalCount: Int) : ScriptLauncherResponse()

    data class CEBomb(val targetRarity: Int) : ScriptLauncherResponse()
    data object SupportImageMaker : ScriptLauncherResponse()

    /** Only lives between this launcher and its run. Never serialized or reused on the next launch. */
    data class Battle(val confirmedNpConfigId: String? = null, val confirmedNpCommand: String? = null) :
        ScriptLauncherResponse()

    data object ServantEnhancement : ScriptLauncherResponse()

    /**
     * Starts the skill upgrade with the levels chosen in the launcher.
     *
     * @param targetLevels one per skill, in skill order
     */
    data class Skill(val targetLevels: List<Int>) : ScriptLauncherResponse()
}

class ScriptLauncherResponseBuilder(val canBuild: () -> Boolean, val build: () -> ScriptLauncherResponse)
