package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CardSwapColorTest {
    @Test
    fun `disabled or irrelevant cards never inspect the icon`() {
        assertEquals(
            CardTypeEnum.Buster,
            resolveCardSwapColor(CardTypeEnum.Buster, false, false, 0.8) {
                error("read")
            },
        )
        assertEquals(CardTypeEnum.Arts, resolveCardSwapColor(CardTypeEnum.Arts, false, true, 0.8) { error("read") })
        assertEquals(
            CardTypeEnum.Unknown,
            resolveCardSwapColor(CardTypeEnum.Unknown, true, true, 0.8) {
                error("read")
            },
        )
    }

    @Test
    fun `only a positive score maps Buster Quick to Arts`() {
        for (type in listOf(CardTypeEnum.Buster, CardTypeEnum.Quick)) {
            assertEquals(CardTypeEnum.Arts, resolveCardSwapColor(type, false, true, 0.8) { 0.91 })
            assertEquals(type, resolveCardSwapColor(type, false, true, 0.8) { 0.50 })
        }
    }

    @Test
    fun `missing invalid and ambiguous evidence must stop`() {
        for (score in listOf(null, Double.NaN, Double.POSITIVE_INFINITY, 1.2, -2.0, 0.75)) {
            assertNull(resolveCardSwapColor(CardTypeEnum.Buster, false, true, 0.8) { score })
        }
        assertNull(resolveCardSwapColor(CardTypeEnum.Unknown, false, true, 0.8) { error("read") })
    }

    @Test
    fun `higher user threshold is not weakened`() {
        assertNull(resolveCardSwapColor(CardTypeEnum.Quick, false, true, 0.9) { 0.82 })
        assertEquals(CardTypeEnum.Arts, resolveCardSwapColor(CardTypeEnum.Quick, false, true, 0.9) { 0.93 })
    }
}
