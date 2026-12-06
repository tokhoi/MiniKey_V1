package com.minikey.ime

import android.content.Context
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class KeyboardRevisionTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    @Test fun zaloSendBecomesNewlineWithoutAffectingSearchOrOtherApps() {
        val info = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            packageName = "com.zing.zalo"; imeOptions = EditorInfo.IME_ACTION_SEND
        }
        assertEquals(EditorInfo.IME_ACTION_NONE, EditorPolicy.from(info).action)
        assertEquals(EditorInfo.IME_ACTION_SEND, EditorPolicy.from(info, false).action)
        info.imeOptions = EditorInfo.IME_ACTION_SEARCH
        assertEquals(EditorInfo.IME_ACTION_SEARCH, EditorPolicy.from(info).action)
        info.imeOptions = EditorInfo.IME_ACTION_SEND
        info.packageName = "com.example.other"
        assertEquals(EditorInfo.IME_ACTION_SEND, EditorPolicy.from(info).action)
    }
    @Test fun zaloEnterActuallyCommitsNewline() {
        instrumentation.runOnMainSync {
            val field = EditText(instrumentation.targetContext).apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            }
            val info = EditorInfo()
            val connection = field.onCreateInputConnection(info)
            info.packageName = "com.zing.zalo"; info.imeOptions = EditorInfo.IME_ACTION_SEND
            var action = -1
            field.setOnEditorActionListener { _, id, _ -> action = id; true }
            val editor = EditorAdapter { connection }
            editor.start(info); editor.literal("hello"); editor.enter()
            assertEquals("hello\n", field.text.toString())
            assertEquals(-1, action)
        }
    }
    @Test fun passcodeLayoutHasRequestedRowsAndDelete() {
        val policy = EditorPolicy.from(EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        })
        assertTrue(policy.sensitive)
        val rows = KeyboardLayout.rows(KeyboardMode.NUMPAD, policy, ShiftState.LOWER, true)
        assertEquals(listOf("1","2","3"), rows[0].keys.map { it.value })
        assertEquals(listOf("4","5","6"), rows[1].keys.map { it.value })
        assertEquals(listOf("7","8","9"), rows[2].keys.map { it.value })
        assertEquals(listOf("*","0","#","DELETE"), rows[3].keys.map { it.value })
        assertFalse(rows.flatMap { it.keys }.any { it.value == "EMOJI" })
    }
    @Test fun sensitiveClipboardPanelHidesHistoryAndSaving() {
        instrumentation.runOnMainSync {
            val commands = mutableListOf<String>()
            val keyboard = KeyboardUi(instrumentation.targetContext, { commands.add(it) }, {}, {})
            keyboard.render(emptyList(), ShiftState.LOWER, true)
            keyboard.clipboard(ClipboardDraft("Mã 123456", false, 0), listOf("private history"), true)
            fun labels(view: android.view.View): List<android.widget.TextView> {
                val own = if (view is android.widget.TextView) listOf(view) else emptyList()
                return own + if (view is android.view.ViewGroup) (0 until view.childCount).flatMap { labels(view.getChildAt(it)) } else emptyList()
            }
            val visible = labels(keyboard)
            assertFalse(visible.any { it.text.toString() == "Lưu" || it.text.toString() == "private history" })
            visible.single { it.text.toString() == "Dán mã" }.performClick()
            assertEquals(listOf("CLIP_CODE"), commands)
            keyboard.stop()
        }
    }
    @Test fun activeShiftFillsEntireFace() {
        instrumentation.runOnMainSync {
            val keyboard = KeyboardUi(instrumentation.targetContext, {}, {}, {})
            keyboard.render(listOf(RowSpec(listOf(KeySpec("⇧", "SHIFT", control = true)))), ShiftState.ONCE, false)
            val button = (keyboard.getChildAt(0) as android.widget.LinearLayout).getChildAt(0) as android.widget.TextView
            assertEquals(android.graphics.Color.BLACK, button.currentTextColor)
            val bitmap = android.graphics.Bitmap.createBitmap(120, 100, android.graphics.Bitmap.Config.ARGB_8888)
            button.background.setBounds(0, 0, 120, 100)
            button.background.draw(android.graphics.Canvas(bitmap))
            assertEquals(android.graphics.Color.WHITE, bitmap.getPixel(60, 50))
            bitmap.recycle(); keyboard.stop()
        }
    }
    @Test fun clipboardIsEncryptedBoundedAndPersistsOnlyExplicitSaves() {
        val context = instrumentation.targetContext
        val name = "clipboard_test_fixture"
        val store = ClipboardStore(context, name, "minikey_clipboard_test_fixture")
        store.clear()
        try {
            assertTrue(store.items().isEmpty())
            store.save("test private snippet")
            val restored = ClipboardStore(context, name, "minikey_clipboard_test_fixture")
            assertEquals(listOf("test private snippet"), restored.items())
            val raw = context.getSharedPreferences(name, Context.MODE_PRIVATE).getString("data", "")!!
            assertFalse(raw.contains("test private snippet"))
            restored.save("test private snippet")
            assertEquals(1, restored.items().size)
            repeat(25) { restored.save("fixture item $it") }
            assertEquals(20, restored.items().size)
            restored.delete(0)
            assertEquals(19, restored.items().size)
            restored.clear()
            assertTrue(restored.items().isEmpty())
        } finally { store.clear() }
    }
}
