package com.minikey.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class LateAccentTest {
    private fun field(type: Int = InputType.TYPE_CLASS_TEXT,
        test: (EditText, EditorAdapter, (Long) -> Unit) -> Unit) {
        val inst = InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync {
            val field = EditText(inst.targetContext).apply { inputType = type; setText(""); setSelection(0) }
            val info = EditorInfo()
            val connection = field.onCreateInputConnection(info)
            info.initialSelStart = 0; info.initialSelEnd = 0
            var now = 1000L
            val editor = EditorAdapter(clock = { now }) { connection }
            editor.start(info)
            test(field, editor) { now = it }
        }
    }
    private fun word(editor: EditorAdapter, raw: String) { raw.forEach { editor.letter(it, true) } }
    @Test fun correctAcrossSpaceAndKeepFollowingText() = field { field, editor, time ->
        word(editor, "ddwocj")
        assertEquals("đưọc", field.text.toString())
        editor.space(1000, false)
        editor.selection(field.selectionStart, field.selectionEnd, -1, -1)
        time(3999)
        editor.delete()
        editor.letter('w', true)
        assertEquals("được", field.text.toString())
        assertEquals(field.length(), field.selectionStart)
        editor.space(3999, false)
        editor.letter('b', true)
        assertEquals("được b", field.text.toString())
    }
    @Test fun delayedPreSpaceCallbackDoesNotDiscardVerifiedCurrentWord() = field { field, editor, _ ->
        word(editor, "ddwocj"); editor.space(1000, false)
        editor.selection(field.selectionStart, field.selectionEnd, -1, -1)
        editor.selection(field.selectionStart - 1, field.selectionEnd - 1, -1, -1)
        editor.letter('w', true)
        assertEquals("đưọc ư", field.text.toString())
    }
    @Test fun expiresAtThreeSeconds() = field { field, editor, time ->
        word(editor, "ddwocj"); editor.space(1000, false)
        time(4000); editor.letter('w', true)
        assertEquals("đưọc ư", field.text.toString())
    }
    @Test fun supportsToneShapeRemovalAndDisabledSetting() = field { field, editor, _ ->
        word(editor, "ban"); editor.space(1000, false); editor.delete()
        editor.letter('s', true)
        assertEquals("bán", field.text.toString())
        editor.letter('z', true)
        assertEquals("ban", field.text.toString())
        editor.space(1500, false)
        editor.letter('b', true); word(editor, "an"); editor.space(2000, false)
        editor.letter('s', true, lateAccents = false)
        assertEquals("ban ban s", field.text.toString())
    }
    @Test fun cursorSelectionAndOutsideChangesCancelCache() {
        field { field, editor, _ ->
            word(editor, "ddwocj"); editor.space(1000, false)
            field.setSelection(0); editor.selection(0, 0, -1, -1)
            editor.letter('w', true)
            assertEquals("ưđưọc ", field.text.toString())
        }
        field { field, editor, _ ->
            word(editor, "ddwocj"); editor.space(1000, false)
            field.setText("khác "); field.setSelection(field.length())
            editor.letter('w', true)
            assertEquals("khác ư", field.text.toString())
        }
        field { field, editor, _ ->
            word(editor, "ddwocj"); editor.space(1000, false)
            field.setSelection(0, field.length()); editor.selection(0, field.length(), -1, -1)
            editor.letter('w', true)
            assertEquals("ư", field.text.toString())
        }
    }
    @Test fun punctuationSecondSpaceAndNewSessionCancelCache() {
        field { field, editor, _ ->
            word(editor, "ban"); editor.space(1000, true); editor.space(1100, true)
            editor.letter('s', true)
            assertEquals("ban. s", field.text.toString())
        }
        field { field, editor, _ ->
            word(editor, "ban"); editor.space(1000, false); editor.literal("."); editor.letter('s', true)
            assertEquals("ban .s", field.text.toString())
        }
        field { field, editor, _ ->
            word(editor, "ban"); editor.space(1000, false); editor.finish(); editor.letter('s', true)
            assertEquals("ban s", field.text.toString())
        }
    }
    @Test fun directFieldsAndEnglishNeverAmend() {
        field(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD) { field, editor, _ ->
            word(editor, "ban"); editor.space(1000, false); editor.letter('s', true)
            assertEquals("ban s", field.text.toString())
        }
        field { field, editor, _ ->
            word(editor, "ban"); editor.space(1000, false); editor.letter('s', false)
            assertEquals("ban s", field.text.toString())
        }
    }
    @Test fun backspaceAfterSpaceReattachesWordAndChainedAmendsExtendWindow() = field { field, editor, time ->
        word(editor, "duoc"); editor.space(1000, false)
        time(3500); editor.delete(); editor.letter('w', true)
        assertEquals("dươc", field.text.toString())
        time(5000); editor.letter('j', true)
        assertEquals("dược", field.text.toString())
        time(6000); editor.letter('d', true)
        assertEquals("được", field.text.toString())
        editor.space(6000, false)
        editor.delete()
        assertEquals("được", field.text.toString())
        editor.letter('s', true)
        assertEquals("đước", field.text.toString())
    }
    @Test fun touchingExistingWordAllowsDirectAccentFix() = field { field, editor, _ ->
        field.setText("đưọc"); field.setSelection(field.length())
        editor.selection(field.selectionStart, field.selectionEnd, -1, -1)
        editor.letter('w', true)
        assertEquals("được", field.text.toString())
    }
}
