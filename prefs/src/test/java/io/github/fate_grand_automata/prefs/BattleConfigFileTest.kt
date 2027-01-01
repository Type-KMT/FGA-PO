package io.github.fate_grand_automata.prefs

import assertk.assertThat
import assertk.assertions.containsOnly
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isNotNull
import io.github.fate_grand_automata.scripts.enums.MaterialEnum
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertFailsWith

class BattleConfigFileTest {
    private fun roundTrip(values: Map<String, *>) = BattleConfigFile.decode(BattleConfigFile.encode(values))

    @Test
    fun `new and existing materials round trip by persisted name`() {
        val names = setOf("Proof", "PearlOfGenesis", "AmberOfDarkSeas", "MonumentSaber")
        val decoded = roundTrip(mapOf("battle_config_mat" to names))
        val materials = (decoded["battle_config_mat"] as List<*>).map { MaterialEnum.valueOf(it as String) }

        assertThat(materials).containsOnly(
            MaterialEnum.Proof,
            MaterialEnum.PearlOfGenesis,
            MaterialEnum.AmberOfDarkSeas,
            MaterialEnum.MonumentSaber,
        )
    }

    @Test
    fun `every value type a battle config stores survives a round trip`() {
        val decoded = roundTrip(
            mapOf(
                "autoskill_name" to "Farming",
                "shuffle_cards_wave" to 3,
                "use_servant_priority" to true,
                "battle_config_mat" to setOf("Proof", "Bone"),
            ),
        )

        assertThat(decoded["autoskill_name"]).isEqualTo("Farming")
        assertThat(decoded["shuffle_cards_wave"]).isEqualTo(3)
        assertThat(decoded["use_servant_priority"]).isEqualTo(true)
        assertThat(decoded["battle_config_mat"] as List<*>).containsOnly("Proof", "Bone")
    }

    @Test
    fun `personal card commands retain their exact text and other preferences`() {
        val command = "&2QAB,&bbb,#,4~1qab2ABQ,&1bqa,#,4^1,&1qab"
        val decoded = roundTrip(
            mapOf(
                "autoskill_name" to "Test config",
                "autoskill_cmd" to command,
                "po_card_swap_detection" to true,
                "use_servant_priority" to true,
                "shuffle_cards_wave" to 3,
            ),
        )

        assertThat(decoded["autoskill_cmd"]).isEqualTo(command)
        assertThat(decoded["po_card_swap_detection"]).isEqualTo(true)
        assertThat(decoded["autoskill_name"]).isEqualTo("Test config")
        assertThat(decoded["use_servant_priority"]).isEqualTo(true)
        assertThat(decoded["shuffle_cards_wave"]).isEqualTo(3)
    }

    @Test
    fun `JP Aoko follow up survives export and import without altering wave boundaries`() {
        val command = "a14^1!qb,#,&1qab,#,&1qab"
        assertThat(roundTrip(mapOf("autoskill_cmd" to command))["autoskill_cmd"]).isEqualTo(command)
    }

    @Test
    fun `legacy commands preserve their original text`() {
        val command = "a1b2c3,0,#,d"
        assertThat(roundTrip(mapOf("autoskill_cmd" to command))["autoskill_cmd"]).isEqualTo(command)
    }

    /*
     * An int decoded as a double is not an Int, and the import side drops what it cannot type,
     * so a widened number would silently reset the preference to its default.
     */
    @Test
    fun `a whole number comes back as an Int`() {
        assertThat(roundTrip(mapOf("shuffle_cards_wave" to 3))["shuffle_cards_wave"])
            .isNotNull().isInstanceOf(Int::class)
    }

    /*
     * PrefMaker.stringAsInt stores numbers as strings, so JSON quoting is the only thing that
     * tells those apart from real int preferences.
     */
    @Test
    fun `a numeric string stays a String`() {
        assertThat(roundTrip(mapOf("autoskill_party" to "-1"))["autoskill_party"])
            .isNotNull().isInstanceOf(String::class)
    }

    @Test
    fun `a string that reads as a boolean stays a String`() {
        assertThat(roundTrip(mapOf("autoskill_notes" to "true"))["autoskill_notes"])
            .isEqualTo("true")
    }

    @Test
    fun `keys this version does not know are kept`() {
        assertThat(roundTrip(mapOf("some_future_pref" to "value"))["some_future_pref"])
            .isEqualTo("value")
    }

    @Test
    fun `a file that is not a JSON object is rejected`() {
        assertFailsWith<SerializationException> {
            BattleConfigFile.decode("not a battle config")
        }
    }
}
