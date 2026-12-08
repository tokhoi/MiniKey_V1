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
            "TOOIS" to "TỐI")
        cases.forEach { (raw, expected) ->
            val actual = LanguageEngine.render(raw)
            assertEquals(raw, expected, actual)
            assertTrue(Normalizer.isNormalized(actual, Normalizer.Form.NFC))
        }
    }
    @Test fun shortcutsDelayedShapesAndElongation() {
        mapOf("w" to "ư", "W" to "Ư", "ww" to "w", "Ww" to "W", "thw" to "thư", "thww" to "thw", "uow" to "ươ",
            "tuowng" to "tương", "chuyenje" to "chuyện", "chuyenej" to "chuyện",
            "ddaxaaaa" to "đãaaaa", "ddAsaaaa" to "đÁaaaa",
            "ddasaaaa" to "đáaaaa", "tieengs" to "tiếng",
            "banf" to "bàn", "bane" to "bane").forEach { (raw, expected) ->
            assertEquals(raw, expected, LanguageEngine.render(raw))
        }
        val engine = LanguageEngine()
        "chuyenj".forEach { engine.add(it) }
        assertEquals("chuyẹn", engine.text)
        assertEquals("chuyện", engine.add('e'))
        assertEquals("chuyẹn", engine.backspace())
    }
    @Test fun lateModifiersOnlyTransformExistingLetters() {
        assertEquals("đưọc", LanguageEngine.render("ddwocj"))
        assertEquals("được", LanguageEngine.modifierResult("ddwocj", 'w'))
        assertEquals("được", LanguageEngine.render("đưọcw"))
        assertEquals("chuyện", LanguageEngine.modifierResult("chuyenj", 'e'))
        assertEquals("bán", LanguageEngine.modifierResult("ban", 's'))
        assertNull(LanguageEngine.modifierResult("ban", 'b'))
        assertEquals("băn", LanguageEngine.modifierResult("ban", 'w'))
        assertNull(LanguageEngine.modifierResult("ban", 'q'))
        assertNull(LanguageEngine.modifierResult("ddwocjw", 'w'))
        assertNull(LanguageEngine.modifierResult("as", 's'))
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
    @Test fun explicitDoubleModifierEscapesStillWork() {
        assertEquals("aa", LanguageEngine.render("aaa"))
        assertEquals("dd", LanguageEngine.render("ddd"))
        assertEquals("aw", LanguageEngine.render("aww"))
        assertEquals("ow", LanguageEngine.render("oww"))
        assertEquals("uw", LanguageEngine.render("uww"))
        assertEquals("as", LanguageEngine.render("ass"))
    }
    @Test fun pcFlexibleTelexFreeOrderAndDiphthongs() {
        val cases = mapOf(
            // Free-order d -> đ
            "did" to "đi", "didd" to "did", "dangd" to "đang", "daud" to "đau",
            "duocjwd" to "được", "duocjdw" to "được", "duowcjd" to "được", "duongfwd" to "đường", "duongfd" to "đuòng",
            // Free-order w across diphthongs & triphthongs
            "nguoiw" to "ngươi", "nguoifw" to "người", "cuoifw" to "cười", "tuoisw" to "tưới",
            "ruouwj" to "rượu", "huouw" to "hươu", "buouws" to "bướu",
            "muaw" to "mưa", "chuaw" to "chưa", "cuawr" to "cửa", "nuawx" to "nữa", "giuawx" to "giữa",
            "luuw" to "lưu", "cuuws" to "cứu", "huuw" to "hưu",
            "choiw" to "chơi", "moiw" to "mơi", "loifw" to "lời", "gioisw" to "giới",
            "guirw" to "gửi", "nguiw" to "ngưi", "chuirw" to "chửi",
            "hoacjw" to "hoặc", "xoanw" to "xoăn",
            "quaw" to "quă", "quanw" to "quăn", "quow" to "quơ", "quowr" to "quở",
            "giuw" to "giư", "giwx" to "giữ",
            // Free-order circumflex (aa, ee, oo)
            "bana" to "bân", "cono" to "côn", "tene" to "tên",
            "toio" to "tôi", "toiso" to "tối", "muoio" to "muôi", "muoiso" to "muối",
            "caua" to "câu", "causa" to "cấu", "taya" to "tây", "taysa" to "tấy",
            "keue" to "kêu", "keuse" to "kếu", "hieue" to "hiêu", "yeue" to "yêu", "yeuse" to "yếu",
            "tiengse" to "tiếng", "vietje" to "việt", "cuocjo" to "cuộc", "muonso" to "muốn",
            // Shape switching & escapes
            "baaw" to "bă", "bawa" to "bâ", "boow" to "bơ", "bowo" to "bô",
            "buowco" to "buôc", "buoocw" to "bươc", "uoww" to "uow", "ddwocjww" to "đưọcw",
            // Mid-word tone before coda & shaped-vowel tone priority
            "tieesng" to "tiếng", "dduowjc" to "được", "vieejt" to "việt",
            "hoaws" to "hoắ", "tuaas" to "tuấ",
            // Preserve valid Vietnamese clusters that must not collapse
            "khoeo" to "khoeo", "ngoeof" to "ngoèo", "anha" to "anha"
        )
        cases.forEach { (raw, expected) ->
            val actual = LanguageEngine.render(raw)
            assertEquals(raw, expected, actual)
            assertTrue(Normalizer.isNormalized(actual, Normalizer.Form.NFC))
        }
    }
    @Test fun accentedLettersNeverExplodeOnFollowingOrInvalidKeys() {
        val cases = mapOf(
            "ddc" to "đc", "DDC" to "ĐC", "ddg" to "đg", "ddt" to "đt", "ddk" to "đk", "ddh" to "đh", "ddm" to "đm",
            "awb" to "ăb", "awk" to "ăk", "awd" to "ăd", "awl" to "ăl", "awg" to "ăg",
            "aab" to "âb", "aak" to "âk", "eeb" to "êb", "ook" to "ôk", "owk" to "ơk", "uwk" to "ưk",
            "ddusg" to "đúg", "bansk" to "bánk", "hoog" to "hôg", "nhuwg" to "nhưg",
            "ddawks" to "đắk", "ddawsk" to "đắk", "lawks" to "lắk"
        )
        cases.forEach { (raw, expected) ->
            assertEquals(raw, expected, LanguageEngine.render(raw))
        }
    }
    @Test fun lateModifierSupportsFullPcCorrections() {
        assertEquals("được", LanguageEngine.modifierResult("ddwocj", 'w'))
        assertEquals("được", LanguageEngine.modifierResult("đưọc", 'w'))
        assertEquals("được", LanguageEngine.modifierResult("dược", 'd'))
        assertEquals("ngươi", LanguageEngine.modifierResult("nguoi", 'w'))
        assertEquals("người", LanguageEngine.modifierResult("nguoiw", 'f'))
        assertEquals("mưa", LanguageEngine.modifierResult("mua", 'w'))
        assertEquals("lưu", LanguageEngine.modifierResult("luu", 'w'))
        assertEquals("rượu", LanguageEngine.modifierResult("ruouj", 'w'))
        assertEquals("tôi", LanguageEngine.modifierResult("toi", 'o'))
        assertEquals("câu", LanguageEngine.modifierResult("cau", 'a'))
        assertNull(LanguageEngine.modifierResult("anh", 'a'))
    }
}
