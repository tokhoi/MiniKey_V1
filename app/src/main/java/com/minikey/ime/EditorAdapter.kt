package com.minikey.ime

import android.icu.text.BreakIterator
import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import java.util.Locale

data class EditorPolicy(val numeric: Boolean, val phone: Boolean, val direct: Boolean,
    val sensitive: Boolean, val email: Boolean, val url: Boolean, val decimal: Boolean,
    val signed: Boolean, val multiline: Boolean, val action: Int) {
    companion object {
        fun from(info: EditorInfo?, zaloNewline: Boolean = true): EditorPolicy {
            val type = info?.inputType ?: 0
            val cls = type and InputType.TYPE_MASK_CLASS
            val variation = type and InputType.TYPE_MASK_VARIATION
            val text = cls == InputType.TYPE_CLASS_TEXT
            val sensitive = type == InputType.TYPE_NULL ||
                (text && variation in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD,
                    InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
                (cls == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD) ||
                ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0)
            val email = text && variation in listOf(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)
            val url = text && variation == InputType.TYPE_TEXT_VARIATION_URI
            val numeric = cls in listOf(InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_DATETIME)
            val options = info?.imeOptions ?: 0
            val multiline = text && type and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0
            val requestedAction = if (options and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) EditorInfo.IME_ACTION_NONE else options and EditorInfo.IME_MASK_ACTION
            val forceNewline = zaloNewline && info?.packageName == "com.zing.zalo" &&
                text && !sensitive && !email && !url && requestedAction == EditorInfo.IME_ACTION_SEND
            val action = if (forceNewline) EditorInfo.IME_ACTION_NONE else requestedAction
            return EditorPolicy(numeric, cls == InputType.TYPE_CLASS_PHONE, sensitive || email || url || numeric,
                sensitive, email, url, type and InputType.TYPE_NUMBER_FLAG_DECIMAL != 0,
                type and InputType.TYPE_NUMBER_FLAG_SIGNED != 0, multiline || forceNewline, action)
        }
    }
}

/** Owns only the current composing span. Does not read surrounding content while typing. */
class EditorAdapter(private val connection: () -> InputConnection?) {
    private val engine = LanguageEngine()
    var policy = EditorPolicy.from(null)
        private set
    private var selectionEnd = -1
    private var expectedEnd = -1
    private var composingStart = -1
    private var spaceEligible = false
    private var lastSpace = 0L

    fun start(info: EditorInfo?, zaloNewline: Boolean = true) {
        engine.clear()
        policy = EditorPolicy.from(info, zaloNewline)
        selectionEnd = info?.initialSelEnd ?: -1
        expectedEnd = selectionEnd
        composingStart = -1
        resetSpace()
    }
    fun finish() {
        if (engine.raw.isNotEmpty()) connection()?.finishComposingText()
        engine.clear()
        composingStart = -1
    }
    fun abandon() { engine.clear(); composingStart = -1; resetSpace() }
    fun selection(start: Int, end: Int, candidatesStart: Int, candidatesEnd: Int) {
        selectionEnd = end
        if (engine.raw.isNotEmpty()) {
            // Delayed own callbacks may carry an older span length. Never rewrite from a callback.
            val outside = start != end || candidatesStart < 0 || start != candidatesEnd
            if (outside) { finish(); expectedEnd = end; resetSpace() }
            else { composingStart = candidatesStart; expectedEnd = end }
        }
        if (end != expectedEnd) resetSpace()
    }
    private fun resetSpace() { spaceEligible = false; lastSpace = 0 }
    fun letter(c: Char, telex: Boolean) {
        val ic = connection() ?: return
        lastSpace = 0
        spaceEligible = true
        if (policy.direct || !telex) {
            finish()
            ic.commitText(c.toString(), 1)
            if (expectedEnd >= 0) expectedEnd++
            return
        }
        if (engine.raw.isEmpty()) composingStart = selectionEnd
        if (engine.raw.length >= 64) finish()
        val value = engine.add(c)
        if (composingStart >= 0) expectedEnd = composingStart + value.length
        if (!ic.setComposingText(value, 1)) {
            engine.clear()
            composingStart = -1
            // An editor rejecting composing is left untouched; never retry a possibly applied write.
        }
    }
    fun literal(value: String) {
        finish()
        connection()?.commitText(value, 1)
        if (expectedEnd >= 0) expectedEnd += value.length
        resetSpace()
    }
    fun space(now: Long, doubleSpace: Boolean) {
        val eligible = spaceEligible
        finish()
        val ic = connection() ?: return
        if (doubleSpace && !policy.direct && eligible && lastSpace != 0L && now - lastSpace in 1..450) {
            // Verify exactly one separator at the caret before replacing it.
            if (ic.getTextBeforeCursor(1, 0)?.toString() == " ") {
                ic.beginBatchEdit()
                try { ic.deleteSurroundingText(1, 0); ic.commitText(". ", 1) } finally { ic.endBatchEdit() }
                resetSpace()
                return
            }
        }
        ic.commitText(" ", 1)
        if (expectedEnd >= 0) expectedEnd++
        lastSpace = if (eligible) now else 0
        spaceEligible = eligible && lastSpace != 0L
    }
    fun delete() {
        resetSpace()
        val ic = connection() ?: return
        if (engine.raw.isNotEmpty()) {
            val value = engine.backspace()
            expectedEnd = if (composingStart >= 0) composingStart + value.length else -1
            ic.setComposingText(value, 1)
            if (value.isEmpty()) { ic.finishComposingText(); composingStart = -1 }
            return
        }
        if (!ic.getSelectedText(0).isNullOrEmpty()) { ic.commitText("", 1); return }
        // Bounded read only for explicit deletion; ICU handles ZWJ, modifiers, flags and combining marks.
        val before = ic.getTextBeforeCursor(128, 0)?.toString().orEmpty()
        if (before.isEmpty()) return
        val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
        iterator.setText(before)
        val end = iterator.last()
        val boundary = iterator.previous()
        // If the bounded window may start inside an oversized cluster, refuse rather than split it.
        if (boundary == 0 && before.length == 128) return
        if (boundary >= 0) ic.deleteSurroundingText(end - boundary, 0)
    }
    fun move(direction: Int) {
        finish(); resetSpace()
        val code = if (direction > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        connection()?.apply {
            sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }
    }
    fun enter() {
        finish(); resetSpace()
        val ic = connection() ?: return
        if (policy.action !in listOf(EditorInfo.IME_ACTION_NONE, EditorInfo.IME_ACTION_UNSPECIFIED)) ic.performEditorAction(policy.action)
        else if (policy.multiline) ic.commitText("\n", 1)
        else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }
}
