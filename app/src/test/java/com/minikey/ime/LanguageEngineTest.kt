package com.minikey.ime

import org.junit.Assert.*
import org.junit.Test
import java.text.Normalizer

class LanguageEngineTest {
    @Test fun deterministicTelexAndEscapes() {
        val cases = mapOf(
            "aas" to "ấ", "ee" to "ê", "oo" to "ô", "aw" to "ă", "ow" to "ơ",
            "uw" to "ư", "dd" to "đ", "DD" to "Đ", "As" to "Á",
            "as" to "á", "af" to "à", "ar" to "ả", "ax" to "ã", "aj" to "ạ",
            "asf" to "à", "asz" to "a", "ass" to "as", "aaa" to "aa", "ddd" to "dd",
            "tieengs" to "tiếng", "vieetj" to "việt", "chaof" to "chào",
            "quas" to "quá", "gias" to "giá", "hoaf" to "hoà", "thuyr" to "thuỷ",
            "muoons" to "muốn", "dduowngf" to "đường",
            "banana" to "banana", "TOOIS" to "TỐI")
        cases.forEach { (raw, expected) ->
            val actual = LanguageEngine.render(raw)
            assertEquals(raw, expected, actual)
            assertTrue(Normalizer.isNormalized(actual, Normalizer.Form.NFC))
        }
    }
    @Test fun backspaceReplaysPhysicalKeys() {
        val engine = LanguageEngine()
        "tieengs".forEach { engine.add(it) }
        assertEquals("tiếng", engine.text)
        assertEquals("tiêng", engine.backspace())
        assertEquals("tiên", engine.backspace())
        assertEquals("tiê", engine.backspace())
        assertEquals("tie", engine.backspace())
        engine.clear()
        assertEquals("", engine.text)
    }
    @Test fun modifiersDoNotRewriteEarlierSyllablesWithoutDelimiter() {
        assertEquals("banana", LanguageEngine.render("banana"))
        assertEquals("aa", LanguageEngine.render("aaa"))
    }
}
