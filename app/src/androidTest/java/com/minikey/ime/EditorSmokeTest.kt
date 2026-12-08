package com.minikey.ime

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.Assert.*
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.EditText

@Suppress("DEPRECATION")
class EditorSmokeTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun fieldTest(type: Int = InputType.TYPE_CLASS_TEXT, action: Int = EditorInfo.IME_ACTION_NONE,
        body: (EditText, EditorAdapter) -> Unit) {
        instrumentation.runOnMainSync {
            val field = EditText(instrumentation.targetContext)
            field.inputType = type; field.imeOptions = action
            field.setText(""); field.setSelection(0)
            val info = EditorInfo()
            val connection = field.onCreateInputConnection(info)
            info.initialSelStart = 0; info.initialSelEnd = 0
            val editor = EditorAdapter { connection }
            editor.start(info)
            body(field, editor)
        }
    }
    @Test fun testLiveTelexCommitAndBackspace() = fieldTest { field, editor ->
        "tieengs".forEach { editor.letter(it, true) }
        assertEquals("tiếng", field.text.toString())
        editor.delete()
        assertEquals("tiêng", field.text.toString())
        editor.space(1000, true)
        "vieetj".forEach { editor.letter(it, true) }
        editor.finish()
        assertEquals("tiêng việt", field.text.toString())
    }
    @Test fun sentenceCapsRespectDirectFields() {
        fieldTest { field, editor ->
            assertTrue(editor.shouldCapitalize(true))
            assertFalse(editor.shouldCapitalize(false))
            editor.letter('H', false)
            assertFalse(editor.shouldCapitalize(true))
            editor.literal(". ")
            assertTrue(editor.shouldCapitalize(true))
            editor.letter('C', true)
            "huyenje".forEach { editor.letter(it, true) }
            assertEquals("H. Chuyện", field.text.toString())
            assertFalse(editor.shouldCapitalize(true))
            editor.literal("\n  ")
            assertTrue(editor.shouldCapitalize(true))
        }
        fieldTest(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS) { _, editor ->
            assertFalse(editor.shouldCapitalize(true))
        }
        fieldTest(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD) { _, editor ->
            assertFalse(editor.shouldCapitalize(true))
        }
    }
    @Test fun testEnglishAndExplicitSeparator() = fieldTest { field, editor ->
        "class".forEach { editor.letter(it, false) }
        editor.space(1000, false)
        editor.space(1100, false)
        assertEquals("class  ", field.text.toString())
    }
    @Test fun testDoubleSpaceOnlyAfterLetters() = fieldTest { field, editor ->
        editor.space(1000, true); editor.space(1100, true)
        assertEquals("  ", field.text.toString())
        editor.letter('a', true); editor.space(2000, true); editor.space(2100, true)
        assertEquals("  a. ", field.text.toString())
    }
    @Test fun testPasswordAndEmailAreDirect() {
        for (variation in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)) {
            fieldTest(InputType.TYPE_CLASS_TEXT or variation) { field, editor ->
                assertTrue(editor.policy.direct)
                "aas".forEach { editor.letter(it, true) }
                editor.space(1000, true); editor.space(1100, true)
                assertEquals("aas  ", field.text.toString())
            }
        }
    }
    @Test fun testDeleteGraphemes() = fieldTest { field, editor ->
        for (emoji in listOf("👨‍👩‍👧‍👦", "👍🏽", "🇻🇳", "❤️", "a\u0301")) {
            field.setText("x" + emoji); field.setSelection(field.length())
            editor.delete()
            assertEquals(emoji, "x", field.text.toString())
        }
    }
    @Test fun testTurboHoldDeleteAcceleratesToWholeWords() = fieldTest { field, editor ->
        field.setText("xin chào tiếng việt mượt mà")
        field.setSelection(field.length())
        editor.delete(1)
        assertEquals("xin chào tiếng việt mượt m", field.text.toString())
        editor.delete(11)
        assertEquals("xin chào tiếng việt mượt ", field.text.toString())
        editor.delete(12)
        assertEquals("xin chào tiếng việt ", field.text.toString())
        editor.delete(13)
        assertEquals("xin chào tiếng ", field.text.toString())
    }
    @Test fun testSelectionChangePreservesOutsideText() = fieldTest { field, editor ->
        "chaof".forEach { editor.letter(it, true) }
        field.setSelection(0)
        editor.selection(0, 0, -1, -1)
        editor.letter('x', true); editor.finish()
        assertEquals("xchào", field.text.toString())
        field.setSelection(1, 5)
        editor.selection(1, 5, -1, -1)
        editor.literal("hello")
        assertEquals("xhello", field.text.toString())
    }
    @Test fun testEditorActionsAndNoLearning() {
        instrumentation.runOnMainSync {
            val field = EditText(instrumentation.targetContext)
            var received = -1
            field.setOnEditorActionListener { _, id, _ -> received = id; true }
            for (action in listOf(EditorInfo.IME_ACTION_SEARCH, EditorInfo.IME_ACTION_SEND,
                EditorInfo.IME_ACTION_DONE, EditorInfo.IME_ACTION_NEXT)) {
                val info = EditorInfo()
                val connection = field.onCreateInputConnection(info)
                info.inputType = InputType.TYPE_CLASS_TEXT; info.imeOptions = action
                val editor = EditorAdapter { connection }; editor.start(info); editor.enter()
                assertEquals(action, received)
            }
            val privateInfo = EditorInfo().apply {
                inputType = InputType.TYPE_CLASS_TEXT
                imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            }
            assertTrue(EditorPolicy.from(privateInfo).sensitive)
            assertTrue(EditorPolicy.from(null).sensitive)
        }
    }
    @Test fun testNumericAndPhoneLayouts() {
        val numeric = EditorPolicy.from(EditorInfo().apply { inputType = InputType.TYPE_CLASS_NUMBER })
        assertTrue(numeric.numeric)
        val keys = KeyboardLayout.rows(KeyboardMode.NUMPAD, numeric, ShiftState.LOWER, true).flatMap { it.keys }
        assertTrue(keys.any { it.value == "0" })
        assertFalse(keys.any { it.value == "EMOJI" })
        val normal = EditorPolicy.from(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT })
        assertEquals(4, KeyboardLayout.rows(KeyboardMode.ABC, normal, ShiftState.LOWER, true).size)
        val withNumbers = KeyboardLayout.rows(KeyboardMode.ABC, normal, ShiftState.LOWER, true, numberRow = true)
        assertEquals(5, withNumbers.size)
        assertEquals(listOf("1","2","3","4","5","6","7","8","9","0"), withNumbers[0].keys.map { it.value })
    }
    @Test fun testSearchInputsSupportVietnameseAccents() {
        // 1. Search bar with IME_FLAG_NO_PERSONALIZED_LEARNING keeps privacy (sensitive=true) yet allows Telex.
        fieldTest(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) { field, editor ->
            assertTrue(editor.policy.sensitive)
            assertFalse(editor.policy.direct)
            assertFalse(editor.learningAllowed)
            "tieengs vieetj".forEach { if (it == ' ') editor.space(1000, false) else editor.letter(it, true) }
            editor.finish()
            assertEquals("tiếng việt", field.text.toString())
        }
        // 2. Search bar that strips composing spans on every keystroke (candidatesStart = -1).
        fieldTest(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEARCH) { field, editor ->
            for (ch in "ddwocjw") {
                editor.letter(ch, true)
                // Simulate search view finishing/clearing composing span after each key.
                android.view.inputmethod.BaseInputConnection.removeComposingSpans(field.text)
                editor.selection(field.selectionStart, field.selectionEnd, -1, -1)
            }
            editor.finish()
            assertEquals("được", field.text.toString())
        }
        // 3. Custom search input whose InputConnection rejects setComposingText (returns false).
        instrumentation.runOnMainSync {
            val field = EditText(instrumentation.targetContext).apply {
                inputType = InputType.TYPE_CLASS_TEXT
                imeOptions = EditorInfo.IME_ACTION_SEARCH
                setText(""); setSelection(0)
            }
            val info = EditorInfo()
            val baseIc = field.onCreateInputConnection(info)
            val noComposingIc = object : android.view.inputmethod.InputConnectionWrapper(baseIc, false) {
                override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean = false
                override fun setComposingRegion(start: Int, end: Int): Boolean = false
            }
            info.initialSelStart = 0; info.initialSelEnd = 0
            val editor = EditorAdapter { noComposingIc }
            editor.start(info)
            "vieetj nam".forEach { if (it == ' ') editor.space(1000, false) else editor.letter(it, true) }
            editor.finish()
            assertEquals("việt nam", field.text.toString())
        }
    }
    @Test fun testCursorMoveStaysInsideFieldAndNeverEscapesToSendButton() {
        instrumentation.runOnMainSync {
            val ctx = instrumentation.targetContext
            val container = android.widget.LinearLayout(ctx).apply { orientation = android.widget.LinearLayout.HORIZONTAL }
            val field = EditText(ctx).apply {
                inputType = InputType.TYPE_CLASS_TEXT
                setText("xin chào")
                setSelection(text.length)
            }
            val sendBtn = android.widget.Button(ctx).apply { text = "Gửi"; isFocusable = true; isFocusableInTouchMode = true }
            container.addView(field)
            container.addView(sendBtn)
            field.requestFocus()
            val info = EditorInfo()
            val ic = field.onCreateInputConnection(info)
            info.initialSelStart = field.length(); info.initialSelEnd = field.length()
            val editor = EditorAdapter { ic }
            editor.start(info)

            // Pushing right past the end must stay clamped at text.length and never move focus to Send button.
            repeat(8) { editor.move(1) }
            assertEquals(field.length(), field.selectionStart)
            assertEquals(field.length(), field.selectionEnd)
            assertFalse(sendBtn.isFocused)

            // Stepping left moves cleanly character by character and clamps at 0.
            editor.move(-1)
            assertEquals(field.length() - 1, field.selectionStart)
            repeat(20) { editor.move(-1) }
            assertEquals(0, field.selectionStart)
            assertFalse(sendBtn.isFocused)
        }
    }
}
