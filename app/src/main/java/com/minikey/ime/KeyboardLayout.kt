package com.minikey.ime

enum class KeyboardMode { ABC, NUMBERS, SYMBOLS, EMOJI, NUMPAD, CLIPBOARD }
enum class ShiftState { LOWER, ONCE, LOCKED }
data class KeySpec(val label: String, val value: String = label, val width: Float = 1f,
    val description: String = label, val variants: List<String> = emptyList(), val control: Boolean = false)
data class RowSpec(val keys: List<KeySpec>, val inset: Float = 0f, val heightFactor: Float = 1f)
object KeyboardLayout {
    private val variants = mapOf(
        'a' to listOf("à","á","ả","ã","ạ","ă","â"), 'e' to listOf("è","é","ẻ","ẽ","ẹ","ê"),
        'o' to listOf("ò","ó","ỏ","õ","ọ","ô","ơ"), 'u' to listOf("ù","ú","ủ","ũ","ụ","ư"),
        'i' to listOf("ì","í","ỉ","ĩ","ị"), 'y' to listOf("ỳ","ý","ỷ","ỹ","ỵ"), 'd' to listOf("đ"))
    private fun letters(s: String) = s.map { KeySpec(it.toString(), variants = variants[it].orEmpty()) }
    private fun symbols(s: String) = s.map { KeySpec(it.toString()) }
    private fun ctrl(label: String, value: String, width: Float = 1f, description: String = label) =
        KeySpec(label, value, width, description, control = true)
    fun rows(mode: KeyboardMode, policy: EditorPolicy, shift: ShiftState, telex: Boolean): List<RowSpec> {
        val action = when (policy.action) { 2 -> "Đi"; 3 -> "Tìm"; 4 -> "Gửi"; 5 -> "Tiếp"; 6 -> "Xong"; 7 -> "Trước"; else -> "↵" }
        val enter = ctrl(action, "ENTER", 1.5f, if (action == "↵") "Xuống dòng" else action)
        val delete = ctrl("⌫", "DELETE", 1.3f, "Xóa")
        if (mode == KeyboardMode.NUMPAD) {
            val footer = mutableListOf<KeySpec>()
            if (!policy.numeric) { footer += ctrl("ABC", "ABC"); footer += ctrl("#+=", "PASSWORD_SYMBOLS") }
            footer += ctrl("Dán mã", "PASTE_CODE", 1.5f, "Đọc clipboard để xem và dán mã")
            if (policy.phone) footer += KeySpec("+")
            else {
                if (policy.signed) footer += KeySpec("-")
                if (policy.decimal) footer += KeySpec(".")
            }
            footer += enter
            return listOf(RowSpec(symbols("123")), RowSpec(symbols("456")), RowSpec(symbols("789")),
                RowSpec(listOf(KeySpec("*", width = .8f), KeySpec("0"), KeySpec("#", width = .8f), delete)),
                RowSpec(footer, heightFactor = .75f))
        }
        val bottom = mutableListOf(ctrl(if (mode == KeyboardMode.ABC) "123" else "ABC", "MODE", 1.25f))
        if (!policy.sensitive) bottom += ctrl("☺", "EMOJI", .85f, "Emoji; giữ để mở clipboard và cài đặt")
        bottom += ctrl(if (telex) "VI" else "EN", "LANG", .8f, "Đổi Telex / English; giữ để chọn bàn phím")
        if (policy.email) bottom += KeySpec("@", width = .8f)
        if (policy.url) bottom += KeySpec("/", width = .8f)
        bottom += KeySpec("dấu cách", "SPACE", 4.3f, "Khoảng trắng; giữ rồi rê để di chuyển con trỏ")
        bottom += KeySpec(".", width = .7f)
        bottom += enter
        return when (mode) {
            KeyboardMode.ABC -> listOf(RowSpec(letters("qwertyuiop")), RowSpec(letters("asdfghjkl"), .5f),
                RowSpec(listOf(ctrl(if (shift == ShiftState.LOCKED) "⇪" else "⇧", "SHIFT", 1.3f, "Shift: " + shift.name)) + letters("zxcvbnm") + delete),
                RowSpec(bottom))
            KeyboardMode.NUMBERS -> listOf(RowSpec(symbols("1234567890")),
                RowSpec(symbols("@#$%&*()-+")), RowSpec(listOf(ctrl("#+=", "SYMBOLS", 1.3f)) + symbols(".,?!'/:") + delete), RowSpec(bottom))
            KeyboardMode.SYMBOLS -> listOf(RowSpec(symbols("[]{}#%^*+=")), RowSpec(symbols("_\\|~<>€£¥•")),
                RowSpec(listOf(ctrl("123", "SYMBOLS", 1.3f)) + symbols(".,?!\";:") + delete), RowSpec(bottom))
            KeyboardMode.EMOJI -> listOf(
                RowSpec(listOf(ctrl("ABC", "ABC"), ctrl("Clipboard", "CLIPBOARD", 2f), ctrl("Cài đặt", "SETTINGS", 2f)), heightFactor = .75f),
                RowSpec("😀 😄 😂 😊 😍 🥰".split(" ").map { KeySpec(it) }),
                RowSpec("😢 🤔 🙏 👍 ❤️ 🎉".split(" ").map { KeySpec(it) }),
                RowSpec("🔥 ✨ 👋 👌 😺 💯".split(" ").map { KeySpec(it) }),
                RowSpec(listOf(ctrl("ABC", "ABC", 2f), KeySpec("dấu cách", "SPACE", 4f), delete, enter)))
            else -> emptyList()
        }
    }
}
