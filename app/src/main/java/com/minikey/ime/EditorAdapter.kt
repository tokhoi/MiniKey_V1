package com.minikey.ime

import android.icu.text.BreakIterator
import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import java.util.Locale

data class EditorPolicy(val numeric: Boolean, val phone: Boolean, val direct: Boolean,
    val sensitive: Boolean, val email: Boolean, val url: Boolean, val decimal: Boolean,
    val signed: Boolean, val multiline: Boolean, val action: Int, val password: Boolean = false) {
    companion object {
        fun from(info: EditorInfo?, zaloNewline: Boolean = true): EditorPolicy {
            val type = info?.inputType ?: 0
            val cls = type and InputType.TYPE_MASK_CLASS
            val variation = type and InputType.TYPE_MASK_VARIATION
            val text = cls == InputType.TYPE_CLASS_TEXT
            val password = (text && variation in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
                (cls == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
            val noLearning = ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
            // Keep privacy protection (no word learning / no clipboard capture) for no-learning and TYPE_NULL,
            // while still allowing Vietnamese Telex accents in search bars and incognito search boxes.
            val sensitive = type == InputType.TYPE_NULL || password || noLearning
            val email = text && variation in listOf(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)
            val url = text && variation == InputType.TYPE_TEXT_VARIATION_URI
            val numeric = cls in listOf(InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_DATETIME)
            val options = info?.imeOptions ?: 0
            val multiline = text && type and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0
            val requestedAction = if (options and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) EditorInfo.IME_ACTION_NONE else options and EditorInfo.IME_MASK_ACTION
            val forceNewline = zaloNewline && info?.packageName == "com.zing.zalo" &&
                text && !sensitive && !email && !url && requestedAction == EditorInfo.IME_ACTION_SEND
            val action = if (forceNewline) EditorInfo.IME_ACTION_NONE else requestedAction
            return EditorPolicy(numeric, cls == InputType.TYPE_CLASS_PHONE, password || email || numeric,
                sensitive, email, url, type and InputType.TYPE_NUMBER_FLAG_DECIMAL != 0,
                type and InputType.TYPE_NUMBER_FLAG_SIGNED != 0, multiline || forceNewline, action, password)
        }
    }
}

/** Owns only the current composing span. Surrounding reads are bounded to explicit editing
 * and optional sentence capitalization; never persisted, logged or sent anywhere. */
class EditorAdapter(private val clock: () -> Long = { android.os.SystemClock.uptimeMillis() },
    private val connection: () -> InputConnection?) {
    private val engine = LanguageEngine()
    private var englishWord = ""
    private var composingActive = false
    val currentWord: String get() = if (engine.raw.isNotEmpty()) engine.text else englishWord
    val learningAllowed: Boolean get() = !policy.sensitive && !policy.numeric && !policy.email && !policy.url
    fun acceptSuggestion(word: String): Boolean {
        if (!learningAllowed || word.length !in 2..32 || !word.all { it.isLetter() }) return false
        val ic = connection() ?: return false
        if (!ic.getSelectedText(0).isNullOrEmpty()) return false
        val base = if (engine.raw.isNotEmpty()) composingStart else if (englishWord.isNotEmpty()) expectedEnd - englishWord.length else expectedEnd
        if (englishWord.isNotEmpty() && (base < 0 || ic.getTextBeforeCursor(englishWord.length, 0)?.toString() != englishWord || !ic.setComposingRegion(base, expectedEnd))) return false
        val wrote = if (engine.raw.isNotEmpty() && !composingActive) {
            val prev = engine.text
            ic.getTextBeforeCursor(prev.length, 0)?.toString() == prev && replaceBeforeCursor(ic, prev, word)
        } else {
            ic.commitText(word, 1)
        }
        if (!wrote) return false
        engine.clear(); englishWord = ""; composingStart = -1; composingActive = false; recent = null
        if (base >= 0) expectedEnd = base + word.length
        ic.finishComposingText()
        literal(" ")
        return true
    }
    var policy = EditorPolicy.from(null)
        private set
    private var selectionEnd = -1
    private var expectedEnd = -1
    private var composingStart = -1
    private var spaceEligible = false
    private var lastSpace = 0L
    private var justSpaced = false
    private var afterLetterSpace = false
    private data class RecentWord(val raw: String, val text: String, val end: Int, val expires: Long)
    private var recent: RecentWord? = null
    companion object { const val LATE_ACCENT_MS = 3000L }

    /** Minimal-diff replacement right before the caret for search inputs that strip/reject composing spans. */
    private fun replaceBeforeCursor(ic: InputConnection, prev: String, next: String): Boolean {
        var common = 0
        val limit = minOf(prev.length, next.length)
        while (common < limit && prev[common] == next[common]) common++
        val deleteCount = prev.length - common
        val insertText = next.substring(common)
        ic.beginBatchEdit()
        return try {
            val deleted = if (deleteCount > 0) ic.deleteSurroundingText(deleteCount, 0) else true
            if (!deleted) false
            else if (insertText.isNotEmpty()) ic.commitText(insertText, 1)
            else true
        } finally {
            ic.endBatchEdit()
        }
    }

    private fun matchesRecent(ic: InputConnection, word: RecentWord): Boolean {
        val tail = word.text + " "
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            val surrounding = ic.getSurroundingText(tail.length, 0, 0) ?: return false
            if (surrounding.selectionStart != surrounding.selectionEnd) return false
            if (word.end >= 0 && surrounding.offset >= 0 && surrounding.offset + surrounding.selectionEnd != word.end) return false
            return surrounding.text.take(surrounding.selectionStart).takeLast(tail.length).toString() == tail
        }
        if (word.end >= 0 && selectionEnd >= 0 && selectionEnd != word.end) return false
        return ic.getSelectedText(0).isNullOrEmpty() &&
            ic.getTextBeforeCursor(tail.length, 0)?.toString() == tail
    }

    private fun amendRecent(ic: InputConnection, c: Char): Boolean {
        val word = recent ?: return false
        if (clock() >= word.expires) { recent = null; return false }
        val amended = LanguageEngine.modifierResult(word.raw, c) ?: run { recent = null; return false }
        if (!matchesRecent(ic, word)) { recent = null; return false }
        var handled = false
        ic.beginBatchEdit()
        try {
            if (word.end > word.text.length && ic.setComposingRegion(word.end - word.text.length - 1, word.end)) {
                handled = true // Never retry a write that an editor may already have applied.
                val written = ic.setComposingText(amended + " ", 1)
                ic.finishComposingText()
                expectedEnd = word.end; selectionEnd = word.end
                recent = if (written) word.copy(raw = word.raw + c, text = amended, expires = clock() + LATE_ACCENT_MS) else null
            } else if (ic.deleteSurroundingText(word.text.length + 1, 0)) {
                handled = true
                val written = ic.commitText(amended + " ", 1)
                if (word.end >= 0) { expectedEnd = word.end; selectionEnd = word.end }
                recent = if (written) word.copy(raw = word.raw + c, text = amended, expires = clock() + LATE_ACCENT_MS) else null
            } else recent = null
        } finally { ic.endBatchEdit() }
        return handled
    }

    private fun amendTouchingWord(ic: InputConnection, c: Char): Boolean {
        if (c.lowercaseChar() !in "sfrxjzaeowd") return false
        val before: String
        val end: Int
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            // Single Binder IPC for before, after, selection state, and offset.
            val surrounding = ic.getSurroundingText(40, 1, 0) ?: return false
            if (surrounding.selectionStart != surrounding.selectionEnd) return false
            val full = surrounding.text
            if (surrounding.selectionEnd < full.length && full[surrounding.selectionEnd].isLetter()) return false
            before = full.substring(0, surrounding.selectionStart)
            end = if (surrounding.offset >= 0) surrounding.offset + surrounding.selectionEnd else -1
        } else {
            if (!ic.getSelectedText(0).isNullOrEmpty()) return false
            if (ic.getTextAfterCursor(1, 0)?.firstOrNull()?.isLetter() == true) return false
            before = ic.getTextBeforeCursor(40, 0)?.toString().orEmpty()
            end = selectionEnd
        }
        if (before.isEmpty() || !before.last().isLetter()) return false
        var start = before.length
        while (start > 0 && before[start - 1].isLetter()) start--
        val word = before.substring(start)
        if (word.length > 32) return false
        val amended = LanguageEngine.modifierResult(word, c) ?: return false
        var handled = false
        ic.beginBatchEdit()
        try {
            if (end >= word.length && ic.setComposingRegion(end - word.length, end)) {
                if (ic.setComposingText(amended, 1)) {
                    handled = true
                    engine.restore(word + c)
                    composingStart = end - word.length
                    composingActive = true
                    expectedEnd = end
                    selectionEnd = end
                } else {
                    ic.finishComposingText()
                    if (replaceBeforeCursor(ic, word, amended)) {
                        handled = true
                        engine.restore(word + c)
                        composingStart = end - word.length
                        composingActive = false
                        expectedEnd = end
                        selectionEnd = end
                    }
                }
            } else if (replaceBeforeCursor(ic, word, amended)) {
                handled = true
                engine.restore(word + c)
                composingStart = if (expectedEnd >= word.length) expectedEnd - word.length else -1
                composingActive = false
            }
        } finally { ic.endBatchEdit() }
        return handled
    }

    fun start(info: EditorInfo?, zaloNewline: Boolean = true) {
        engine.clear(); englishWord = ""; recent = null
        policy = EditorPolicy.from(info, zaloNewline)
        selectionEnd = info?.initialSelEnd ?: -1
        expectedEnd = selectionEnd
        composingStart = -1
        composingActive = false
        justSpaced = false
        afterLetterSpace = false
        resetSpace()
    }
    /** Some editors mask caps modes by their own input flags. Use a bounded, transient
     * sentence-boundary check when that happens; never read direct/sensitive fields. */
    fun shouldCapitalize(enabled: Boolean): Boolean {
        if (!enabled || policy.direct || policy.sensitive || policy.url || currentWord.isNotEmpty() || afterLetterSpace) return false
        val ic = connection() ?: return false
        val mode = InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        if (ic.getCursorCapsMode(mode) and mode != 0) return true
        val before = ic.getTextBeforeCursor(64, 0) ?: return false
        if (before.isEmpty()) return selectionEnd == 0 || expectedEnd == 0
        val lastNonIndent = before.lastOrNull { it != ' ' && it != '\t' }
        if (lastNonIndent != null && lastNonIndent in "\n\r\u2028\u2029") return true
        // A full whitespace window could be in the middle of a sentence.
        if (before.length == 64 && before.all { it.isWhitespace() }) return false
        return android.text.TextUtils.getCapsMode(before, before.length, mode) and mode != 0
    }

    fun finish() {
        recent = null
        if (engine.raw.isNotEmpty() && composingActive) connection()?.finishComposingText()
        engine.clear(); englishWord = ""
        composingStart = -1
        composingActive = false
    }
    fun abandon() {
        engine.clear(); englishWord = ""; recent = null; composingStart = -1; composingActive = false
        justSpaced = false; afterLetterSpace = false; resetSpace()
    }
    fun selection(start: Int, end: Int, candidatesStart: Int, candidatesEnd: Int) {
        recent?.let { word ->
            if (start != end || (word.end >= 0 && end != word.end)) {
                // finishComposingText may post the pre-Space caret after commitText has
                // already advanced it. Verify the live editor before treating it as a move.
                val ic = connection()
                if (start == end && clock() < word.expires && ic != null && matchesRecent(ic, word)) return
                recent = null
            }
        }
        if (start != end || end != expectedEnd) englishWord = ""
        selectionEnd = end
        if (engine.raw.isNotEmpty()) {
            if (start == end && candidatesStart >= 0 && start == candidatesEnd) {
                composingStart = candidatesStart
                expectedEnd = end
                composingActive = true
            } else if (start == end && candidatesStart < 0 && (expectedEnd < 0 || end == expectedEnd)) {
                // Some search bars (SearchView, AutoCompleteTextView, WebView, OEM search) strip the
                // composing span on every keystroke while leaving the caret right after our word.
                val current = engine.text
                val ic = connection()
                if (current.isNotEmpty() && ic != null &&
                    ic.getTextBeforeCursor(current.length, 0)?.toString() == current) {
                    composingActive = false
                    composingStart = if (end >= current.length) end - current.length else -1
                    expectedEnd = end
                } else {
                    finish(); expectedEnd = end; justSpaced = false; afterLetterSpace = false; resetSpace()
                }
            } else {
                finish(); expectedEnd = end; justSpaced = false; afterLetterSpace = false; resetSpace()
            }
        }
        if (end != expectedEnd) { justSpaced = false; afterLetterSpace = false; resetSpace() }
        if (engine.raw.isEmpty()) expectedEnd = end
    }
    private fun resetSpace() { spaceEligible = false; lastSpace = 0 }
    fun letter(c: Char, telex: Boolean, lateAccents: Boolean = true) {
        val ic = connection() ?: return
        lastSpace = 0
        spaceEligible = true
        recent = null
        val skipTouching = justSpaced
        justSpaced = false
        afterLetterSpace = false
        if (!policy.direct && telex && engine.raw.isEmpty() && !skipTouching && amendTouchingWord(ic, c)) return
        if (policy.direct || !telex) {
            val previousEnglish = if (!policy.direct && !telex) englishWord else ""
            finish()
            if (!policy.direct && !telex) englishWord = (previousEnglish + c).take(65)
            if (expectedEnd >= 0) expectedEnd++
            ic.commitText(c.toString(), 1)
            return
        }
        if (engine.raw.length >= 64) finish()
        // Fallback minimal-diff commit path when a search bar stripped/rejected the composing span.
        if (engine.raw.isNotEmpty() && !composingActive) {
            val prev = engine.text
            if (ic.getTextBeforeCursor(prev.length, 0)?.toString() == prev) {
                val value = engine.add(c)
                if (replaceBeforeCursor(ic, prev, value)) {
                    if (composingStart >= 0) expectedEnd = composingStart + value.length
                    else if (expectedEnd >= prev.length) expectedEnd += value.length - prev.length
                    return
                }
            }
            engine.clear()
            composingStart = expectedEnd
        }
        val wasEmpty = engine.raw.isEmpty()
        if (wasEmpty) composingStart = expectedEnd
        val prev = engine.text
        val value = engine.add(c)
        if (composingStart >= 0) expectedEnd = composingStart + value.length
        if (ic.setComposingText(value, 1)) {
            composingActive = true
        } else {
            // Editor rejected setComposingText (common in custom search/filter inputs): fall back to commitText diff.
            val committed = if (wasEmpty) ic.commitText(value, 1)
            else ic.getTextBeforeCursor(prev.length, 0)?.toString() == prev && replaceBeforeCursor(ic, prev, value)
            if (committed) {
                composingActive = false
            } else {
                engine.clear()
                composingStart = -1
                composingActive = false
            }
        }
    }
    fun literal(value: String) {
        finish()
        justSpaced = false
        afterLetterSpace = false
        connection()?.commitText(value, 1)
        if (expectedEnd >= 0) expectedEnd += value.length
        resetSpace()
    }
    fun space(now: Long, doubleSpace: Boolean, lateAccents: Boolean = true) {
        val raw = engine.raw
        val word = engine.text
        val eligible = spaceEligible
        finish()
        val ic = connection() ?: return
        if (doubleSpace && !policy.direct && eligible && lastSpace != 0L && now - lastSpace in 1..450) {
            // Verify exactly one separator at the caret before replacing it.
            if (ic.getTextBeforeCursor(1, 0)?.toString() == " ") {
                ic.beginBatchEdit()
                try { ic.deleteSurroundingText(1, 0); ic.commitText(". ", 1) } finally { ic.endBatchEdit() }
                justSpaced = true
                afterLetterSpace = false
                resetSpace()
                return
            }
        }
        if (expectedEnd >= 0) expectedEnd++
        val committed = ic.commitText(" ", 1)
        justSpaced = committed
        afterLetterSpace = committed && raw.isNotEmpty()
        if (committed && lateAccents && !policy.direct && raw.isNotEmpty() && word.length in 1..64) {
            val cachedEnd = if (expectedEnd > word.length) expectedEnd else -1
            recent = RecentWord(raw, word, cachedEnd, clock() + LATE_ACCENT_MS)
        }
        lastSpace = if (eligible) now else 0
        spaceEligible = eligible && lastSpace != 0L
    }
    private fun isSimpleBmpChar(c: Char): Boolean {
        if (Character.isSurrogate(c) || c == '\u200D' || c == '\uFE0F' || c == '\uFE0E') return false
        val type = Character.getType(c).toByte()
        return type != Character.NON_SPACING_MARK &&
            type != Character.COMBINING_SPACING_MARK &&
            type != Character.ENCLOSING_MARK
    }

    private fun stepGrapheme(text: String, pos: Int, direction: Int): Int {
        if (direction > 0) {
            if (pos >= text.length) return text.length
            val next = pos + 1
            if (isSimpleBmpChar(text[pos]) && (next >= text.length || isSimpleBmpChar(text[next]))) return next
            val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
            iterator.setText(text)
            val boundary = iterator.following(pos)
            return if (boundary != BreakIterator.DONE) boundary else next
        } else {
            if (pos <= 0) return 0
            val prev = pos - 1
            if (isSimpleBmpChar(text[prev]) && (prev == 0 || isSimpleBmpChar(text[prev - 1]))) return prev
            val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
            iterator.setText(text)
            val boundary = iterator.preceding(pos)
            return if (boundary != BreakIterator.DONE) boundary else prev
        }
    }

    private fun deleteWordCount(before: String): Int {
        if (before.isEmpty()) return 0
        var i = before.length
        // Delete trailing newline alone if cursor is right after a line break.
        if (before[i - 1] == '\n' || before[i - 1] == '\r') {
            i--
            if (i > 0 && before[i] == '\n' && before[i - 1] == '\r') i--
            return before.length - i
        }
        // Skip trailing horizontal spaces/tabs.
        while (i > 0 && (before[i - 1] == ' ' || before[i - 1] == '\t')) i--
        if (i == 0) return before.length
        if (before[i - 1] == '\n' || before[i - 1] == '\r') return before.length - i
        // Delete the entire preceding word (letters, digits, combining marks) or symbol run.
        val wordChar: (Char) -> Boolean = { c ->
            c.isLetterOrDigit() || c == '_' || Character.getType(c).toByte() == Character.NON_SPACING_MARK
        }
        if (wordChar(before[i - 1])) {
            while (i > 0 && wordChar(before[i - 1])) i--
        } else {
            val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
            iterator.setText(before.substring(0, i))
            val prev = iterator.preceding(i)
            i = if (prev >= 0) prev else i - 1
        }
        return (before.length - i).coerceAtLeast(1)
    }

    fun delete(repeatDepth: Int = 0) {
        englishWord = ""
        val cached = recent
        recent = null
        justSpaced = false
        afterLetterSpace = false
        resetSpace()
        val ic = connection() ?: return
        if (engine.raw.isNotEmpty()) {
            if (repeatDepth >= 11) {
                finish()
            } else if (composingActive) {
                val value = engine.backspace()
                expectedEnd = if (composingStart >= 0) composingStart + value.length else -1
                ic.setComposingText(value, 1)
                if (value.isEmpty()) { ic.finishComposingText(); composingStart = -1; composingActive = false }
                return
            } else {
                val prev = engine.text
                if (ic.getTextBeforeCursor(prev.length, 0)?.toString() == prev) {
                    val value = engine.backspace()
                    replaceBeforeCursor(ic, prev, value)
                    expectedEnd = if (composingStart >= 0) composingStart + value.length else -1
                    if (value.isEmpty()) composingStart = -1
                    return
                }
                engine.clear(); composingStart = -1
            }
        }
        if (repeatDepth == 0) {
            if (!ic.getSelectedText(0).isNullOrEmpty()) { ic.commitText("", 1); return }
            // Deleting the trailing Space within the late-accent window re-attaches the cached word for seamless editing.
            if (cached != null && clock() < cached.expires && !policy.direct && matchesRecent(ic, cached)) {
                ic.beginBatchEdit()
                try {
                    if (ic.deleteSurroundingText(1, 0)) {
                        val newEnd = if (cached.end > 0) cached.end - 1 else -1
                        if (newEnd >= 0) { expectedEnd = newEnd; selectionEnd = newEnd }
                        if (newEnd >= cached.text.length && ic.setComposingRegion(newEnd - cached.text.length, newEnd)) {
                            engine.restore(cached.raw)
                            composingStart = newEnd - cached.text.length
                            composingActive = true
                        }
                        return
                    }
                } finally { ic.endBatchEdit() }
            }
        }
        // Turbo whole-word deletion once Delete has been held continuously (~0.55s+), like iPhone Backspace.
        if (repeatDepth >= 11) {
            val before = ic.getTextBeforeCursor(48, 0)?.toString().orEmpty()
            if (before.isEmpty()) return
            val count = deleteWordCount(before)
            if (count > 0) {
                ic.deleteSurroundingText(count, 0)
                if (expectedEnd >= count) expectedEnd -= count
            }
            return
        }
        // Fast path for repeat deletion: avoid 128-char reads & BreakIterator allocation for simple BMP chars.
        val readLen = if (repeatDepth > 0) 16 else 128
        val before = ic.getTextBeforeCursor(readLen, 0)?.toString().orEmpty()
        if (before.isEmpty()) return
        val last = before.last()
        val prev = if (before.length >= 2) before[before.length - 2] else '\u0000'
        if (isSimpleBmpChar(last) && prev != '\u200D' && !Character.isSurrogate(prev)) {
            ic.deleteSurroundingText(1, 0)
            if (expectedEnd > 0) expectedEnd--
            return
        }
        // Bounded ICU grapheme cluster read for emoji, ZWJ sequences, flags, and combining marks.
        val fullBefore = if (readLen < 128) ic.getTextBeforeCursor(128, 0)?.toString().orEmpty() else before
        if (fullBefore.isEmpty()) return
        val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
        iterator.setText(fullBefore)
        val end = iterator.last()
        val boundary = iterator.previous()
        // If the bounded window may start inside an oversized cluster, refuse rather than split it.
        if (boundary == 0 && fullBefore.length == 128) return
        if (boundary >= 0) ic.deleteSurroundingText(end - boundary, 0)
    }

    /** Moves the caret smoothly inside the current input field via clamped setSelection;
     * never sends DPAD key events past text boundaries so focus cannot jump to Send/adjacent buttons. */
    fun move(direction: Int) {
        if (direction == 0) return
        finish(); justSpaced = false; afterLetterSpace = false; resetSpace()
        val ic = connection() ?: return
        val dir = if (direction > 0) 1 else -1

        // 1. Primary path: full ExtractedText with exact caret bounds (zero focus escape, zero DPAD lag).
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        if (extracted?.text != null && extracted.selectionStart >= 0 && extracted.selectionEnd >= 0) {
            val text = extracted.text.toString()
            val selStart = extracted.selectionStart.coerceIn(0, text.length)
            val selEnd = extracted.selectionEnd.coerceIn(0, text.length)
            val next = if (selStart != selEnd) {
                if (dir > 0) selEnd else selStart
            } else {
                if (dir > 0 && selEnd >= text.length) return
                if (dir < 0 && selStart <= 0) return
                stepGrapheme(text, selEnd, dir)
            }
            if (ic.setSelection(next, next)) {
                selectionEnd = next
                expectedEnd = next
            }
            return
        }

        // 2. API 31+ SurroundingText path (handles WebViews / Compose fields where ExtractedText is null).
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            val st = ic.getSurroundingText(64, 64, 0)
            if (st != null) {
                val full = st.text.toString()
                val relStart = st.selectionStart.coerceIn(0, full.length)
                val relEnd = st.selectionEnd.coerceIn(0, full.length)
                if (relStart == relEnd) {
                    if (dir > 0 && relEnd >= full.length) return
                    if (dir < 0 && relStart <= 0) return
                }
                if (st.offset >= 0) {
                    val nextRel = if (relStart != relEnd) {
                        if (dir > 0) relEnd else relStart
                    } else {
                        stepGrapheme(full, relEnd, dir)
                    }
                    val nextAbs = (st.offset + nextRel).coerceAtLeast(0)
                    if (ic.setSelection(nextAbs, nextAbs)) {
                        selectionEnd = nextAbs
                        expectedEnd = nextAbs
                    }
                    return
                }
                // Guaranteed at least one character in the requested direction — safe from jumping focus.
                val code = if (dir > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
                return
            }
        }

        // 3. Legacy fallback: strictly verify text exists in the requested direction before sending DPAD.
        val hasNeighbor = if (dir > 0) {
            !ic.getTextAfterCursor(1, 0).isNullOrEmpty()
        } else {
            !ic.getTextBeforeCursor(1, 0).isNullOrEmpty()
        }
        if (!hasNeighbor) return
        val code = if (dir > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    fun enter() {
        finish(); justSpaced = false; afterLetterSpace = false; resetSpace()
        val ic = connection() ?: return
        if (policy.action !in listOf(EditorInfo.IME_ACTION_NONE, EditorInfo.IME_ACTION_UNSPECIFIED)) ic.performEditorAction(policy.action)
        else if (policy.multiline) ic.commitText("\n", 1)
        else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }
}
