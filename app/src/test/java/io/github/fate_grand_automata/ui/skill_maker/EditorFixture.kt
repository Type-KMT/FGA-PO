package io.github.fate_grand_automata.ui.skill_maker

import androidx.lifecycle.SavedStateHandle
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.scripts.models.ServantSpamConfig
import io.github.fate_grand_automata.scripts.prefs.IBattleConfig
import io.github.fate_grand_automata.scripts.prefs.IPreferences
import java.lang.reflect.Proxy

internal class EditorFixture(var saved: String = "") {
    private inline fun <reified T> standIn(crossinline call: (String, Array<out Any?>?) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            call(method.name, args)
        } as T

    var spam: List<ServantSpamConfig> = emptyList()

    private val config = standIn<IBattleConfig> { method, args ->
        when (method) {
            "getSkillCommand" -> saved

            "getSpam" -> spam

            "setSkillCommand" -> {
                saved = args!!.single() as String
                null
            }

            else -> error(method)
        }
    }

    private val prefs = standIn<IPreferences> { method, _ ->
        check(method == "forBattleConfig")
        config
    }

    fun open(handle: SavedStateHandle = SavedStateHandle()) = SkillMakerViewModel(prefs, handle, "synthetic")

    fun snapshot(vm: SkillMakerViewModel): SkillMakerSavedState {
        vm.saveState()
        return checkNotNull(vm.savedState["savedState"])
    }

    fun from(state: SkillMakerSavedState) = open(SavedStateHandle(mapOf("savedState" to state.copy())))

    fun recreate(vm: SkillMakerViewModel): SkillMakerViewModel {
        vm.saveState()
        return open(
            SavedStateHandle(
                vm.savedState.keys().associateWith { key ->
                    val value = vm.savedState.get<Any?>(key)
                    when (value) {
                        is SkillMakerSavedState -> value.copy()
                        is ArrayList<*> -> ArrayList(value)
                        else -> value
                    }
                },
            ),
        )
    }

    fun attack(text: String) = AutoSkillCommand.parse(text)[0, 0].single() as AutoSkillAction.Atk
}
