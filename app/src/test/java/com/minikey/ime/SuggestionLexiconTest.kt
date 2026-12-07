package com.minikey.ime

import org.junit.Assert.*
import org.junit.Test

class SuggestionLexiconTest {
    @Test fun learnsWordsRanksByFrequencyAndDoesNotChangeInput() {
        val words = SuggestionLexicon()
        words.learn("Chào"); words.learn("chuyện"); words.learn("chuyện")
        assertEquals(listOf("chuyện", "chào"), words.suggest("ch"))
        assertFalse(words.suggest("chào").contains("chào"))
        assertEquals(listOf("chào"), words.suggest("chao"))
        assertTrue(words.suggest("xyz").isEmpty())
        assertEquals(2, words.export()["chuyện"])
    }
    @Test fun excludesSentencesCodesAndBoundsMemory() {
        val words = SuggestionLexicon()
        listOf("123456", "api_key", "hello world", "a", "https://example.com").forEach { words.learn(it) }
        assertTrue(words.export().isEmpty())
        words.restore(mapOf("chào" to 3, "123" to 9, "hello world" to 2, "ban" to -1))
        assertEquals(mapOf("chào" to 3), words.export())
        words.clear(); assertTrue(words.export().isEmpty())
    }
}
