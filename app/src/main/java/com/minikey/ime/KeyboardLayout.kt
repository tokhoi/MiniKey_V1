package com.minikey.ime

enum class KeyboardMode { ABC, NUMBERS, SYMBOLS, EMOJI, NUMPAD, CLIPBOARD, EXTEND }
enum class ShiftState { LOWER, ONCE, LOCKED }
data class KeySpec(val label: String, val value: String = label, val width: Float = 1f,
    val description: String = label, val variants: List<String> = emptyList(), val control: Boolean = false,
    val leadGap: Float = 0f, val trailGap: Float = 0f, val hint: String? = null)
data class RowSpec(val keys: List<KeySpec>, val inset: Float = 0f, val heightFactor: Float = 1f)
object KeyboardLayout {
    private val variants = mapOf(
        'a' to listOf("à", "á", "ả", "ã", "ạ", "ă", "â"), 'e' to listOf("è", "é", "ẻ", "ẽ", "ẹ", "ê"),
        'o' to listOf("ò", "ó", "ỏ", "õ", "ọ", "ô", "ơ"), 'u' to listOf("ù", "ú", "ủ", "ũ", "ụ", "ư"),
        'i' to listOf("ì", "í", "ỉ", "ĩ", "ị"), 'y' to listOf("ỳ", "ý", "ỷ", "ỹ", "ỵ"), 'd' to listOf("đ"))
    private val numberRowExtras = mapOf(
        '1' to ("!" to listOf("!", "¡")),
        '2' to ("@" to listOf("@")),
        '3' to ("#" to listOf("#")),
        '4' to ("$" to listOf("$", "₫", "€", "£", "¥")),
        '5' to ("%" to listOf("%")),
        '6' to ("^" to listOf("^", "~")),
        '7' to ("&" to listOf("&")),
        '8' to ("*" to listOf("*", "•")),
        '9' to ("(" to listOf("(", "[", "{")),
        '0' to (")" to listOf(")", "]", "}", "°"))
    )
    private val topLetterExtras = mapOf(
        'q' to ("1" to listOf("1", "!", "@")),
        'w' to ("2" to listOf("2", "@", "#")),
        'e' to ("3" to listOf("3", "#")),
        'r' to ("4" to listOf("4", "$", "₫")),
        't' to ("5" to listOf("5", "%")),
        'y' to ("6" to listOf("6", "^")),
        'u' to ("7" to listOf("7", "&")),
        'i' to ("8" to listOf("8", "*")),
        'o' to ("9" to listOf("9", "(")),
        'p' to ("0" to listOf("0", ")"))
    )
    private val symbolVariants = mapOf(
        '0' to listOf("°"),
        '-' to listOf("–", "—", "•", "+"),
        '/' to listOf("\\"),
        '$' to listOf("₫", "€", "£", "¥"),
        '"' to listOf("“", "”", "«", "»"),
        '.' to listOf("…"),
        '?' to listOf("¿"),
        '!' to listOf("¡"),
        '\'' to listOf("‘", "’", "`")
    )
    private fun letters(s: String, topShortcuts: Boolean = false) = s.map { ch ->
        val extra = if (topShortcuts) topLetterExtras[ch] else null
        val list = if (extra != null) extra.second + variants[ch].orEmpty() else variants[ch].orEmpty()
        KeySpec(ch.toString(), variants = list, hint = extra?.first)
    }
    private fun topNumberRow() = "1234567890".map { ch ->
        val extra = numberRowExtras[ch]
        KeySpec(ch.toString(), variants = extra?.second.orEmpty(), hint = extra?.first)
    }
    private fun symbols(s: String, width: Float = 1f) = s.map { KeySpec(it.toString(), width = width, variants = symbolVariants[it].orEmpty()) }
    private fun ctrl(label: String, value: String, width: Float = 1f, description: String = label,
        leadGap: Float = 0f, trailGap: Float = 0f) =
        KeySpec(label, value, width, description, control = true, leadGap = leadGap, trailGap = trailGap)
    fun rows(mode: KeyboardMode, policy: EditorPolicy, shift: ShiftState, telex: Boolean, numberRow: Boolean = false): List<RowSpec> {
        val action = when (policy.action) { 2 -> "Đi"; 3 -> "Tìm"; 4 -> "Gửi"; 5 -> "Tiếp"; 6 -> "Xong"; 7 -> "Trước"; else -> "↵" }
        val enter = ctrl(action, "ENTER", 1.65f, if (action == "↵") "Xuống dòng" else action)
        val delete = ctrl("⌫", "DELETE", 1.32f, "Xóa", leadGap = .18f)
        if (mode == KeyboardMode.NUMPAD) {
            val footer = mutableListOf<KeySpec>()
            if (!policy.numeric) { footer += ctrl("ABC", "ABC"); footer += ctrl("#+=", "PASSWORD_SYMBOLS") }

            return listOf(
                RowSpec(symbols("123") + KeySpec("+", variants = listOf("-", "×", "÷", "="), description = "Cộng; giữ để đổi phép tính")),
                RowSpec(symbols("456") + KeySpec("-", variants = listOf("+", "×", "÷", "="), description = "Trừ; giữ để đổi phép tính")),
                RowSpec(symbols("789") + KeySpec(".", variants = listOf(",", "/", "="), description = "Chấm; giữ để đổi")),
                RowSpec(listOf(KeySpec("*"), KeySpec("0", variants = listOf("#"), description = "0; giữ để nhập #"),
                    delete.copy(width = 1f, leadGap = 0f), enter.copy(width = 1f))),
                ).let { rows -> if (footer.isEmpty()) rows else rows + RowSpec(footer, heightFactor = .75f) }
        }
        val bottom = mutableListOf(ctrl(if (mode == KeyboardMode.ABC) "123" else "ABC", "MODE", 1.3f))
        if (!policy.sensitive) bottom += ctrl("☺", "EMOJI", .95f, "Emoji; giữ để mở clipboard và cài đặt")

        if (policy.email) bottom += KeySpec("@", width = .8f)
        if (policy.url) bottom += KeySpec("/", width = .8f)
        bottom += KeySpec(if (telex) "VI · Telex" else "EN", "SPACE", 4.35f, "Khoảng trắng; " + (if (telex) "Tiếng Việt Telex" else "English") + "; giữ rồi rê để di chuyển con trỏ")
        bottom += if (mode == KeyboardMode.ABC && !policy.url && !policy.email)
            KeySpec(",", width = .75f, description = "Phẩy; giữ để chọn dấu chấm hoặc dấu câu", variants = listOf(".", "?", "!", "…", "-"), hint = ".")
        else KeySpec(".", width = .75f, description = "Chấm; giữ để chọn dấu câu", variants = listOf(",", "?", "!", "…", "-"))
        bottom += enter
        return when (mode) {
            KeyboardMode.ABC -> buildList {
                if (numberRow) add(RowSpec(topNumberRow(), heightFactor = .78f))
                add(RowSpec(letters("qwertyuiop", topShortcuts = !numberRow)))
                add(RowSpec(letters("asdfghjkl"), .5f))
                add(RowSpec(listOf(ctrl(if (shift == ShiftState.LOCKED) "⇪" else "⇧", "SHIFT", 1.32f,
                    "Shift: " + shift.name, trailGap = .18f)) + letters("zxcvbnm") + delete))
                add(RowSpec(bottom))
            }
            KeyboardMode.NUMBERS -> listOf(
                RowSpec(symbols("1234567890")),
                RowSpec(symbols("-/:;()$&@\"")),
                RowSpec(listOf(ctrl("#+=", "SYMBOLS", 1.32f, trailGap = .18f)) + symbols(".,?!'", width = 1.4f) + delete),
                RowSpec(bottom))
            KeyboardMode.SYMBOLS -> listOf(
                RowSpec(symbols("[]{}#%^*+=")),
                RowSpec(symbols("_\\|~<>€£¥•")),
                RowSpec(listOf(ctrl("123", "SYMBOLS", 1.32f, trailGap = .18f)) + symbols(".,?!'", width = 1.4f) + delete),
                RowSpec(bottom))
            KeyboardMode.EMOJI -> listOf(
                RowSpec(listOf(ctrl("ABC", "ABC"), ctrl("Clipboard", "CLIPBOARD", 2f), ctrl("Cài đặt", "SETTINGS", 2f)), heightFactor = .75f),
                RowSpec("😀 😄 😂 😊 😍 🥰".split(" ").map { KeySpec(it) }),
                RowSpec("😢 🤔 🙏 👍 ❤️ 🎉".split(" ").map { KeySpec(it) }),
                RowSpec("🔥 ✨ 👋 👌 😺 💯".split(" ").map { KeySpec(it) }),
                RowSpec(listOf(ctrl("ABC", "ABC", 2f), KeySpec("dấu cách", "SPACE", 4f), delete.copy(leadGap = 0f), enter)))
            else -> emptyList()
        }
    }
}
