package de.privat.kartenfach.data

import java.text.Collator
import java.util.Locale

object Sorting {

    private val collator: Collator = Collator.getInstance(Locale.GERMANY).apply { strength = Collator.PRIMARY }

    private const val DAY = 24 * 60 * 60 * 1000.0

    /**
     * „Intelligent“: Häufigkeit, abgeschwächt durch die Zeit seit der letzten Nutzung.
     * Eine Karte, die früher oft, aber seit Monaten nicht mehr benutzt wurde, rutscht langsam nach unten.
     */
    private fun smartScore(card: Card, now: Long): Double {
        if (card.useCount == 0) return 0.0
        val days = ((now - card.lastUsed) / DAY).coerceAtLeast(0.0)
        return card.useCount / (1.0 + days / 14.0)
    }

    fun sort(cards: List<Card>, mode: SortMode, now: Long = System.currentTimeMillis()): List<Card> {
        val byName = Comparator<Card> { a, b ->
            val c = collator.compare(a.storeName, b.storeName)
            if (c != 0) c else collator.compare(a.label, b.label)
        }
        val comparator: Comparator<Card> = when (mode) {
            SortMode.SMART -> compareByDescending<Card> { smartScore(it, now) }.then(byName)
            SortMode.FREQUENT -> compareByDescending<Card> { it.useCount }.then(byName)
            SortMode.RECENT -> compareByDescending<Card> { it.lastUsed }.then(byName)
            SortMode.NAME -> byName
            SortMode.MANUAL -> compareBy<Card> { it.position ?: Int.MAX_VALUE }.then(byName)
        }
        return cards.sortedWith(comparator)
    }
}
