package com.minikey.ime

import java.text.Normalizer

/** Deterministic PC-grade Telex; no dictionary, learning, or correction. Replays physical keystrokes. */
class LanguageEngine {
    var raw: String = ""
        private set
    val text: String get() = render(raw)
    fun add(c: Char): String { raw += c; return text }
    fun backspace(): String { raw = raw.dropLast(1); return text }
    fun restore(rawText: String): String { raw = rawText; return text }
    fun clear() { raw = "" }

    companion object {
        private val vowels = listOf("aáàảãạ", "ăắằẳẵặ", "âấầẩẫậ", "eéèẻẽẹ",
            "êếềểễệ", "iíìỉĩị", "oóòỏõọ", "ôốồổỗộ", "ơớờởỡợ",
            "uúùủũụ", "ưứừửữự", "yýỳỷỹỵ")
        private val validOnsets = setOf(
            "", "b", "c", "ch", "d", "đ", "g", "gh", "gi", "h", "k", "kh",
            "l", "m", "n", "ng", "ngh", "nh", "p", "ph", "qu", "r", "s",
            "t", "th", "tr", "v", "x"
        )
        private val validCodas = setOf("", "c", "ch", "m", "n", "ng", "nh", "p", "t")
        private val openACodas = setOf("", "c", "m", "n", "ng", "p", "t")
        private val openOCodas = setOf("", "c", "m", "n", "ng", "p", "t")
        private val openHornOCodas = setOf("", "c", "m", "n", "p", "t")

        private data class Syllable(
            val onset: String,
            val onsetEnd: Int,
            val vStart: Int,
            val vEnd: Int,
            val coda: String,
            val valid: Boolean
        )

        private fun group(c: Char) = vowels.indexOfFirst { c.lowercaseChar() in it }
        private fun baseVowel(g: Int): Char = when (g) {
            0, 1, 2 -> 'a'
            3, 4 -> 'e'
            5 -> 'i'
            6, 7, 8 -> 'o'
            9, 10 -> 'u'
            11 -> 'y'
            else -> ' '
        }
        private fun tone(c: Char): Int = group(c).let { if (it < 0) 0 else vowels[it].indexOf(c.lowercaseChar()) }
        private fun formed(c: Char, g: Int = group(c), t: Int = tone(c)): Char =
            vowels[g][t].let { if (c.isUpperCase()) it.uppercaseChar() else it }
        private fun clearTone(s: String) = s.map { if (group(it) >= 0) formed(it, t = 0) else it }.joinToString("")
        private fun hasVietnameseMark(s: String): Boolean = s.any { ch ->
            ch.lowercaseChar() == 'đ' || group(ch).let { g -> g in listOf(1, 2, 4, 7, 8, 10) || tone(ch) > 0 }
        }

        private fun parseSyllable(s: String): Syllable {
            if (s.isEmpty()) return Syllable("", 0, 0, 0, "", true)
            val lower = s.lowercase()
            val vStart = when {
                lower.startsWith("qu") && s.length > 2 && group(s[2]) >= 0 -> 2
                lower.startsWith("gi") && s.length > 2 && group(s[2]) >= 0 -> 2
                else -> s.indexOfFirst { group(it) >= 0 }.let { if (it < 0) s.length else it }
            }
            var vEnd = vStart
            while (vEnd < s.length && group(s[vEnd]) >= 0) vEnd++
            val onset = lower.substring(0, vStart)
            val coda = lower.substring(vEnd)
            val onsetOk = onset in validOnsets
            val codaOk = coda in validCodas
            val valid = onsetOk && (vStart == vEnd || codaOk)
            return Syllable(onset, vStart, vStart, vEnd, coda, valid)
        }

        private fun target(s: String): Int {
            // Repeated vowels are an elongated sound, not a new tone target (đãaaaa).
            val indices = s.indices.filter { group(s[it]) >= 0 &&
                (it == 0 || group(s[it - 1]) != group(s[it])) }.toMutableList()
            if (indices.isEmpty()) return -1
            if (indices.size > 1 && indices[0] > 0) {
                val i = indices[0]
                if ((s[i - 1].lowercaseChar() == 'q' && group(s[i]) == 9) ||
                    (s[i - 1].lowercaseChar() == 'g' && group(s[i]) == 5)) indices.removeAt(0)
            }
            // Prioritize shaped vowels: ă (1), â (2), ê (4), ô (7), ơ (8).
            indices.firstOrNull { group(s[it]) in listOf(1, 2, 4, 7, 8) }?.let { return it }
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

        /** Only a modifier that transforms existing letters may cross a recent Space or amend a touching word. */
        fun modifierResult(raw: String, key: Char): String? {
            if (key.lowercaseChar() !in "sfrxjzaeowd") return null
            val before = render(raw)
            val after = render(raw + key)
            return after.takeIf { it != before && it.length == before.length }
        }

        fun render(raw: String): String {
            var out = ""
            var shortcutAt = -2
            var pairedUAt = -1
            var restored = false

            for ((position, typed) in raw.withIndex()) {
                if (restored) {
                    out += typed
                    continue
                }
                val key = typed.lowercaseChar()

                // A second w escapes a w->ư shortcut, preserving the first key's case.
                if (key == 'w' && position == shortcutAt + 1 && out.isNotEmpty()) {
                    val escaped = if (out.last().isUpperCase()) 'W' else 'w'
                    out = out.dropLast(1) + escaped
                    continue
                }

                val syl = parseSyllable(out)
                val hasVowels = syl.vEnd > syl.vStart

                // Tone keys: s (sắc), f (huyền), r (hỏi), x (ngã), j (nặng)
                val t = "sfrxj".indexOf(key) + 1
                if (t > 0 && hasVowels && syl.valid) {
                    val at = target(out)
                    if (at >= 0) {
                        val old = tone(out[at])
                        out = clearTone(out)
                        out = if (old == t) out + typed
                        else out.replaceRange(at, at + 1, formed(out[at], t = t).toString())
                        continue
                    }
                }

                // z removes tone
                if (key == 'z' && out.any { tone(it) > 0 }) {
                    out = clearTone(out)
                    continue
                }

                // d -> đ (immediate consecutive dd/ddd OR delayed d anywhere at end of valid syllable starting with d/đ)
                if (key == 'd' && out.isNotEmpty()) {
                    val lastLower = out.last().lowercaseChar()
                    if (lastLower == 'd' || lastLower == 'đ') {
                        val last = out.last()
                        out = out.dropLast(1) + if (lastLower == 'đ') {
                            if (last.isUpperCase()) "D$typed" else "d$typed"
                        } else if (last.isUpperCase()) "Đ" else "đ"
                        continue
                    }
                    if (syl.valid && hasVowels && (syl.onset == "d" || syl.onset == "đ")) {
                        val first = out[0]
                        out = if (syl.onset == "đ") {
                            (if (first.isUpperCase()) "D" else "d") + out.substring(1) + typed
                        } else {
                            (if (first.isUpperCase()) "Đ" else "đ") + out.substring(1)
                        }
                        continue
                    }
                }

                // Circumflex modifiers: a -> â, e -> ê, o -> ô (immediate or free-order delayed)
                if (key in "aeo" && hasVowels && syl.valid) {
                    val lastIdx = out.lastIndex
                    val elongated = group(out[lastIdx]) >= 0 &&
                        out.any { tone(it) > 0 } &&
                        (tone(out[lastIdx]) > 0 || (lastIdx > 0 && group(out[lastIdx - 1]) == group(out[lastIdx]))) &&
                        formed(out[lastIdx], t = 0).lowercaseChar() == key

                    if (!elongated) {
                        val vRange = syl.vStart until syl.vEnd
                        val baseCluster = vRange.map { baseVowel(group(out[it])) }.joinToString("")
                        val matchIdx = when (key) {
                            'a' -> {
                                val idx = vRange.lastOrNull { group(out[it]) in listOf(0, 1, 2) } ?: -1
                                if (idx < 0) -1
                                else if (idx == lastIdx) idx
                                else {
                                    val afterV = baseCluster.substring(idx - syl.vStart + 1)
                                    val allowed = (afterV.isEmpty() && syl.coda in openACodas) ||
                                        (afterV in listOf("u", "y") && syl.coda.isEmpty())
                                    if (allowed) idx else -1
                                }
                            }
                            'e' -> {
                                val idx = vRange.lastOrNull { group(out[it]) in listOf(3, 4) } ?: -1
                                if (idx < 0) -1
                                else if (idx == lastIdx) idx
                                else {
                                    val afterV = baseCluster.substring(idx - syl.vStart + 1)
                                    val allowed = (afterV.isEmpty() && syl.coda in validCodas) ||
                                        (afterV == "u" && syl.coda.isEmpty())
                                    if (allowed) idx else -1
                                }
                            }
                            'o' -> {
                                val idx = vRange.lastOrNull { group(out[it]) in listOf(6, 7, 8) } ?: -1
                                if (idx < 0) -1
                                else if (idx == lastIdx) idx
                                else {
                                    val afterV = baseCluster.substring(idx - syl.vStart + 1)
                                    val allowed = (afterV.isEmpty() && syl.coda in openOCodas) ||
                                        (afterV == "i" && syl.coda.isEmpty())
                                    if (allowed) idx else -1
                                }
                            }
                            else -> -1
                        }

                        if (matchIdx >= 0) {
                            val g = group(out[matchIdx])
                            val replacement = when (key) {
                                'a' -> if (g == 2) 0 else 2
                                'e' -> if (g == 4) 3 else 4
                                else -> if (g == 7) 6 else 7
                            }
                            val escaped = (key == 'a' && g == 2) || (key == 'e' && g == 4) || (key == 'o' && g == 7)
                            out = out.replaceRange(matchIdx, matchIdx + 1, formed(out[matchIdx], replacement).toString())
                            // Switching ươ -> uô when user corrects ơ to ô with 'o'.
                            if (key == 'o' && !escaped && g == 8 && matchIdx > syl.vStart && group(out[matchIdx - 1]) == 10) {
                                out = out.replaceRange(matchIdx - 1, matchIdx, formed(out[matchIdx - 1], 9).toString())
                                if (pairedUAt == matchIdx - 1) pairedUAt = -1
                            }
                            if (escaped) out += typed
                            out = relocate(out)
                            continue
                        }
                    }
                }

                // Horn / breve modifier: w (ă, ơ, ư, ươ, ươi, ươu, ưa, ưi, ưu, ơi, oă, and standalone ư)
                if (key == 'w' && syl.valid) {
                    if (hasVowels) {
                        val vRange = syl.vStart until syl.vEnd
                        val baseCluster = vRange.map { baseVowel(group(out[it])) }.joinToString("")
                        var handledW = false

                        when (baseCluster) {
                            "uo", "uoi", "uou" -> {
                                val uIdx = syl.vStart
                                val oIdx = syl.vStart + 1
                                val oGroup = group(out[oIdx])
                                if (oGroup != 8) {
                                    out = out.replaceRange(oIdx, oIdx + 1, formed(out[oIdx], 8).toString())
                                    if (group(out[uIdx]) == 9) {
                                        out = out.replaceRange(uIdx, uIdx + 1, formed(out[uIdx], 10).toString())
                                        pairedUAt = uIdx
                                    }
                                } else {
                                    out = out.replaceRange(oIdx, oIdx + 1, formed(out[oIdx], 6).toString())
                                    if (pairedUAt == uIdx && group(out[uIdx]) == 10) {
                                        out = out.replaceRange(uIdx, uIdx + 1, formed(out[uIdx], 9).toString())
                                        pairedUAt = -1
                                    }
                                    out += typed
                                }
                                out = relocate(out)
                                handledW = true
                            }
                            "ua", "ui", "uu" -> {
                                val uIdx = syl.vStart
                                val uGroup = group(out[uIdx])
                                val escaped = uGroup == 10
                                out = out.replaceRange(uIdx, uIdx + 1, formed(out[uIdx], if (escaped) 9 else 10).toString())
                                if (escaped) out += typed
                                out = relocate(out)
                                handledW = true
                            }
                            "oi" -> {
                                val oIdx = syl.vStart
                                val oGroup = group(out[oIdx])
                                val escaped = oGroup == 8
                                out = out.replaceRange(oIdx, oIdx + 1, formed(out[oIdx], if (escaped) 6 else 8).toString())
                                if (escaped) out += typed
                                out = relocate(out)
                                handledW = true
                            }
                            "oa" -> {
                                val aIdx = syl.vStart + 1
                                val aGroup = group(out[aIdx])
                                if (syl.coda in openACodas) {
                                    val escaped = aGroup == 1
                                    out = out.replaceRange(aIdx, aIdx + 1, formed(out[aIdx], if (escaped) 0 else 1).toString())
                                    if (escaped) out += typed
                                    out = relocate(out)
                                    handledW = true
                                }
                            }
                            "a" -> {
                                if (syl.coda in openACodas) {
                                    val aIdx = syl.vStart
                                    val escaped = group(out[aIdx]) == 1
                                    out = out.replaceRange(aIdx, aIdx + 1, formed(out[aIdx], if (escaped) 0 else 1).toString())
                                    if (escaped) out += typed
                                    out = relocate(out)
                                    handledW = true
                                }
                            }
                            "o" -> {
                                if (syl.coda in openHornOCodas) {
                                    val oIdx = syl.vStart
                                    val escaped = group(out[oIdx]) == 8
                                    out = out.replaceRange(oIdx, oIdx + 1, formed(out[oIdx], if (escaped) 6 else 8).toString())
                                    if (escaped) out += typed
                                    out = relocate(out)
                                    handledW = true
                                }
                            }
                            "u" -> {
                                val uIdx = syl.vStart
                                val escaped = group(out[uIdx]) == 10
                                out = out.replaceRange(uIdx, uIdx + 1, formed(out[uIdx], if (escaped) 9 else 10).toString())
                                if (escaped) out += typed
                                out = relocate(out)
                                handledW = true
                            }
                        }
                        if (handledW) continue

                        // Special case: "gi" + w -> "giư" (e.g. giwx -> giữ)
                        if (out.equals("gi", ignoreCase = true)) {
                            out = relocate(out + if (typed.isUpperCase()) 'Ư' else 'ư')
                            shortcutAt = position
                            continue
                        }
                    } else if (syl.onset in validOnsets && syl.onset != "qu") {
                        out = relocate(out + if (typed.isUpperCase()) 'Ư' else 'ư')
                        shortcutAt = position
                        continue
                    }
                }

                // Append literal character and relocate existing tone if needed.
                out = relocate(out + typed)

                // Auto-restore raw letters when a transformed syllable breaks Vietnamese consonant/vowel structure
                // (e.g. "banana", "canada", "google", "window", "server", "what", "safari").
                if (hasVietnameseMark(out)) {
                    val after = parseSyllable(out)
                    val invalidAfter = !after.valid ||
                        (after.vEnd > after.vStart && run {
                            val bc = (after.vStart until after.vEnd).map { baseVowel(group(out[it])) }.joinToString("")
                            val invalidCodaPair = after.coda.isNotEmpty() &&
                                bc in listOf("ai", "ao", "au", "ay", "eo", "eu", "ia", "iu", "oi", "ui", "uu", "oai", "oay", "uoi", "uou", "ieu", "yeu", "oeo")
                            val invalidRepeat = (after.vStart + 1 until after.vEnd).any { idx ->
                                val b = baseVowel(group(out[idx]))
                                b == baseVowel(group(out[idx - 1])) &&
                                    !(b == 'u' && after.vEnd - after.vStart == 2 && after.coda.isEmpty()) &&
                                    (after.coda.isNotEmpty() || (idx + 1 < after.vEnd && baseVowel(group(out[idx + 1])) != b))
                            }
                            invalidCodaPair || invalidRepeat
                        })
                    if (invalidAfter) {
                        out = raw.substring(0, position + 1)
                        restored = true
                    }
                }
            }
            return Normalizer.normalize(out, Normalizer.Form.NFC)
        }
    }
}
