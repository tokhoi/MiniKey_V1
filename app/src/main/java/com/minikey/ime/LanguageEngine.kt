package com.minikey.ime

import java.text.Normalizer

/** Deterministic Telex; no dictionary, learning, or correction. Replays physical keystrokes. */
class LanguageEngine {
    var raw: String = ""
        private set
    val text: String get() = render(raw)
    fun add(c: Char): String { raw += c; return text }
    fun backspace(): String { raw = raw.dropLast(1); return text }
    fun clear() { raw = "" }

    companion object {
        private val vowels = listOf("aáàảãạ", "ăắằẳẵặ", "âấầẩẫậ", "eéèẻẽẹ",
            "êếềểễệ", "iíìỉĩị", "oóòỏõọ", "ôốồổỗộ", "ơớờởỡợ",
            "uúùủũụ", "ưứừửữự", "yýỳỷỹỵ")
        private fun group(c: Char) = vowels.indexOfFirst { c.lowercaseChar() in it }
        private fun tone(c: Char): Int = group(c).let { if (it < 0) 0 else vowels[it].indexOf(c.lowercaseChar()) }
        private fun formed(c: Char, g: Int = group(c), t: Int = tone(c)): Char =
            vowels[g][t].let { if (c.isUpperCase()) it.uppercaseChar() else it }
        private fun clearTone(s: String) = s.map { if (group(it) >= 0) formed(it, t = 0) else it }.joinToString("")
        private fun target(s: String): Int {
            val indices = s.indices.filter { group(s[it]) >= 0 }.toMutableList()
            if (indices.isEmpty()) return -1
            if (indices.size > 1 && indices[0] > 0) {
                val i = indices[0]
                if ((s[i - 1].lowercaseChar() == 'q' && group(s[i]) == 9) ||
                    (s[i - 1].lowercaseChar() == 'g' && group(s[i]) == 5)) indices.removeAt(0)
            }
            indices.firstOrNull { group(s[it]) in listOf(4, 7, 8) }?.let { return it }
            if (indices.size == 1) return indices[0]
            // Closed syllable: tone on final vowel; open ia/ua/ưa: first vowel.
            if (indices.last() < s.lastIndex) return indices.last()
            if (indices.size >= 3) return indices[indices.size / 2]
            val pair = indices.map { formed(s[it], t = 0).lowercaseChar() }.joinToString("")
            return if (pair in listOf("oa", "oe", "uy")) indices.last() else indices.first()
        }
        private fun relocate(s: String): String {
            val t = s.firstOrNull { tone(it) > 0 }?.let(::tone) ?: return s
            val base = clearTone(s)
            val i = target(base)
            return if (i < 0) s else base.replaceRange(i, i + 1, formed(base[i], t = t).toString())
        }
        fun render(raw: String): String {
            var out = ""
            for (typed in raw) {
                val key = typed.lowercaseChar()
                val t = "sfrxj".indexOf(key) + 1
                val at = target(out)
                if (t > 0 && at >= 0) {
                    val old = tone(out[at])
                    out = clearTone(out)
                    out = if (old == t) out + typed else out.replaceRange(at, at + 1, formed(out[at], t = t).toString())
                    continue
                }
                if (key == 'z' && out.any { tone(it) > 0 }) { out = clearTone(out); continue }
                if (key == 'd' && out.lastOrNull()?.lowercaseChar() in listOf('d', 'đ')) {
                    val last = out.last()
                    out = out.dropLast(1) + if (last.lowercaseChar() == 'đ') {
                        if (last.isUpperCase()) "D$typed" else "d$typed"
                    } else if (last.isUpperCase()) "Đ" else "đ"
                    continue
                }
                val candidates = out.indices.filter { group(out[it]) >= 0 }
                val i = candidates.lastOrNull() ?: -1
                if (i >= 0 && key in "aeow" && (key == 'w' || i == out.lastIndex)) {
                    val g = group(out[i])
                    val replacement = when (key) {
                        'a' -> if (g == 0) 2 else if (g == 2) 0 else -1
                        'e' -> if (g == 3) 4 else if (g == 4) 3 else -1
                        'o' -> if (g == 6) 7 else if (g == 7) 6 else -1
                        else -> when (g) { 0 -> 1; 6, 7 -> 8; 9 -> 10; 1 -> 0; 8 -> 6; 10 -> 9; else -> -1 }
                    }
                    if (replacement >= 0) {
                        val escaped = (key == 'a' && g == 2) || (key == 'e' && g == 4) ||
                            (key == 'o' && g == 7) || (key == 'w' && g in listOf(1, 8, 10))
                        out = out.replaceRange(i, i + 1, formed(out[i], replacement).toString())
                        // uow / uowng -> ươ / ương, preserving case and tone.
                        if (key == 'w' && !escaped && replacement == 8 && i > 0 && group(out[i - 1]) == 9)
                            out = out.replaceRange(i - 1, i, formed(out[i - 1], 10).toString())
                        if (escaped) out += typed
                        out = relocate(out)
                        continue
                    }
                }
                out = relocate(out + typed)
            }
            return Normalizer.normalize(out, Normalizer.Form.NFC)
        }
    }
}
