package com.minikey.ime

import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class RequestedBehaviorTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private fun views(view: View): List<View> = listOf(view) + if (view is ViewGroup)
        (0 until view.childCount).flatMap { views(view.getChildAt(it)) } else emptyList()
    @Test fun urlSupportsTelexWithoutLearningOrCapitalizing() = inst.runOnMainSync {
        val field = EditText(inst.targetContext).apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI }
        val info = EditorInfo()
        val ic = field.onCreateInputConnection(info)
        info.initialSelStart = 0; info.initialSelEnd = 0
        val editor = EditorAdapter { ic }; editor.start(info)
        assertFalse(editor.policy.direct); assertFalse(editor.learningAllowed); assertFalse(editor.shouldCapitalize(true))
        editor.literal("https://")
        "vieetj".forEach { editor.letter(it, true) }
        editor.finish()
        assertEquals("https://việt", field.text.toString())
    }
    @Test fun suggestionReplacesOnlyCurrentComposingWordAfterExplicitChoice() = inst.runOnMainSync {
        val field = EditText(inst.targetContext).apply { inputType = InputType.TYPE_CLASS_TEXT }
        val info = EditorInfo(); val ic = field.onCreateInputConnection(info)
        info.initialSelStart = 0; info.initialSelEnd = 0
        val editor = EditorAdapter { ic }; editor.start(info)
        editor.literal("xin ")
        "ch".forEach { editor.letter(it, true) }
        assertEquals("xin ch", field.text.toString())
        assertTrue(editor.acceptSuggestion("chuyện"))
        assertEquals("xin chuyện ", field.text.toString())
        field.setSelection(0, 3)
        assertFalse(editor.acceptSuggestion("chào"))
        assertEquals("xin chuyện ", field.text.toString())
    }
    @Test fun englishWordSuggestionsReplaceOnlyTheTypedWord() = inst.runOnMainSync {
        val field = EditText(inst.targetContext).apply { inputType = InputType.TYPE_CLASS_TEXT }
        val info = EditorInfo(); val ic = field.onCreateInputConnection(info)
        info.initialSelStart = 0; info.initialSelEnd = 0
        val editor = EditorAdapter { ic }; editor.start(info)
        "hel".forEach { editor.letter(it, false) }
        assertEquals("hel", editor.currentWord)
        assertTrue(editor.acceptSuggestion("hello"))
        assertEquals("hello ", field.text.toString())
    }
    @Test fun spaceLanguageCommaAndSuggestionTouchesUseDistinctCells() = inst.runOnMainSync {
        val policy = EditorPolicy.from(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT })
        val vi = KeyboardLayout.rows(KeyboardMode.ABC, policy, ShiftState.LOWER, true)
        assertEquals("VI · Telex", vi.last().keys.single { it.value == "SPACE" }.label)
        assertTrue(vi.last().keys.any { it.value == "," })
        val en = KeyboardLayout.rows(KeyboardMode.ABC, policy, ShiftState.LOWER, false)
        assertEquals("EN", en.last().keys.single { it.value == "SPACE" }.label)
        val prefs = inst.targetContext.getSharedPreferences("offline_keyboard", 0)
        val saved = if (prefs.contains("suggestions")) prefs.getBoolean("suggestions", true) else null
        prefs.edit().putBoolean("suggestions", true).commit()
        val commands = mutableListOf<String>()
        val keyboard = KeyboardUi(inst.targetContext, { commands.add(it) }, {}, {})
        try {
        keyboard.render(vi, ShiftState.LOWER, false)
        keyboard.suggestions(listOf("chào", "chuyện"))
        views(keyboard).filterIsInstance<TextView>().single { it.contentDescription == "Gợi ý: chuyện" }.performClick()
        assertEquals(listOf("SUGGEST:chuyện"), commands)
        } finally {
            keyboard.stop()
            val edit = prefs.edit()
            saved?.let { edit.putBoolean("suggestions", it) } ?: edit.remove("suggestions")
            edit.commit()
        }
    }
}
