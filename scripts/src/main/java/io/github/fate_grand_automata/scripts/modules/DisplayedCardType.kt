package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.enums.CardTypeEnum

private val labels = listOf(CardTypeEnum.Buster, CardTypeEnum.Arts, CardTypeEnum.Quick)

/** An exchange mark identifies a card slot, not its current color. Only visible labels participate. */
internal fun displayedCardType(strict: Boolean, matches: (CardTypeEnum) -> Boolean): CardTypeEnum = if (strict) {
    uniqueCardType(labels.map { it to matches(it) })
} else {
    // Ordinary (upstream) recognition stops at the first match, Buster > Arts > Quick.
    labels.firstOrNull(matches) ?: CardTypeEnum.Unknown
}
