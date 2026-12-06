package com.minikey.ime

/** Only called after an explicit clipboard read. Ambiguous numbers are never guessed. */
object ClipboardText {
    const val MAX_LENGTH = 2000
    fun code(text: String): String? {
        val candidates = Regex("(?<![0-9])[0-9]{4,8}(?![0-9])").findAll(text).map { it.value }.toList()
        // Phone numbers, dates, and messages containing several numbers need manual selection.
        return candidates.singleOrNull()?.takeIf { text.length <= MAX_LENGTH }
    }
}
data class ClipboardDraft(val text: String, val sensitive: Boolean, val created: Long)
