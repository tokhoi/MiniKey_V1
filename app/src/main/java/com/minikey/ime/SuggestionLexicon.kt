package com.minikey.ime

import java.text.Normalizer
import java.util.Locale

/** Frequency-only word completion. No sentence history and no automatic replacement. */
class SuggestionLexicon {
    private val counts = linkedMapOf<String, Int>()
    fun learn(value: String) {
        val word = Normalizer.normalize(value, Normalizer.Form.NFC).lowercase(Locale.ROOT)
        if (word.length !in 2..32 || !word.all { it.isLetter() }) return
        counts[word] = ((counts[word] ?: 0) + 1).coerceAtMost(1_000_000)
        if (counts.size > 500) counts.remove(counts.minBy { it.value }.key)
    }
    private fun folded(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
        .filterNot { Character.getType(it) == Character.NON_SPACING_MARK.toInt() }.replace('đ', 'd')
    fun suggest(prefix: String): List<String> {
        val normalized = Normalizer.normalize(prefix, Normalizer.Form.NFC).lowercase(Locale.ROOT)
        return counts.entries.asSequence().filter { folded(it.key).startsWith(folded(normalized)) && it.key != normalized }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(3).map { it.key }.toList()
    }
    fun export(): Map<String, Int> = counts.toMap()
    fun restore(values: Map<String, Int>) {
        counts.clear()
        values.entries.sortedByDescending { it.value }.take(500).forEach { (word, count) ->
            if (word.length in 2..32 && word.all { it.isLetter() } && count > 0) counts[word] = count.coerceAtMost(1_000_000)
        }
    }
    fun clear() = counts.clear()
}
