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
        assertEquals(listOf("1","2","3","+"), rows[0].keys.map { it.value })
        assertEquals(listOf("4","5","6","-"), rows[1].keys.map { it.value })
        assertEquals(listOf("7","8","9","."), rows[2].keys.map { it.value })
        assertEquals(listOf("*","0","DELETE","ENTER"), rows[3].keys.map { it.value })
        assertFalse(rows.flatMap { it.keys }.any { it.value == "EMOJI" })
        assertEquals(listOf("#"), rows[3].keys[1].variants)
        assertTrue(rows.all { it.keys.size == 4 })
    }
    @Test fun sensitiveClipboardPanelHidesHistoryAndSaving() {
        instrumentation.runOnMainSync {
            val commands = mutableListOf<String>()
            val keyboard = KeyboardUi(instrumentation.targetContext, { commands.add(it) }, {}, {})
            keyboard.render(emptyList(), ShiftState.LOWER, true)
            keyboard.clipboard(listOf(ClipboardEntry("fixture", "private history", System.currentTimeMillis(), true)), false, true, true, false)
            fun labels(view: android.view.View): List<android.widget.TextView> {
                val own = if (view is android.widget.TextView) listOf(view) else emptyList()
                return own + if (view is android.view.ViewGroup) (0 until view.childCount).flatMap { labels(view.getChildAt(it)) } else emptyList()
            }
            val visible = labels(keyboard)
            assertFalse(visible.any { it.text.toString() == "Lưu" || it.text.toString() == "private history" })
            visible.single { it.text.toString() == "Dán clipboard" }.performClick()
            assertEquals(listOf("PASTE"), commands)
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
    @Test fun fullGoogleEmojiCatalogAndColorTypefaceLoad() {
        val context = instrumentation.targetContext
        val entries = EmojiCatalog.load(context)
        assertEquals(3944, entries.size)
        assertEquals(entries.size, entries.map { it.value }.distinct().size)
        assertEquals(9, entries.map { it.group }.distinct().size)
        val paint = android.graphics.Paint().apply { typeface = EmojiCatalog.font(context) }
        val missing = entries.filterNot { paint.hasGlyph(it.value) }
        assertTrue("Unsupported emoji: " + missing.take(8).map { it.name }, missing.isEmpty())
        for (value in listOf("😀", "🇻🇳", "👨‍👩‍👧‍👦", "👍🏽", "🫩")) {
            assertTrue("Missing catalog entry: $value", entries.any { it.value == value })
            assertTrue("Missing glyph: $value", paint.hasGlyph(value))
        }
    }
    @Test fun clipboardShortcutGlobeLiftAndColors() {
        instrumentation.runOnMainSync {
            val base = instrumentation.targetContext
            val prefs = base.getSharedPreferences("appearance_test_fixture", Context.MODE_PRIVATE)
            prefs.edit().clear().putInt("background_color", 0xff2e2447.toInt())
                .putInt("key_color", 0xfffbe6ee.toInt()).putString("key_style", "glass").apply()
            val context = object : android.content.ContextWrapper(base) {
                override fun getSharedPreferences(name: String?, mode: Int): android.content.SharedPreferences = prefs
            }
            try {
                val policy = EditorPolicy.from(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT })
                val rows = KeyboardLayout.rows(KeyboardMode.ABC, policy, ShiftState.LOWER, true)
                assertFalse(rows.flatMap { it.keys }.any { it.value == "LANG" })
                assertFalse(rows.last().keys.any { it.value == "CLIPBOARD" })
                val keyboard = KeyboardUi(context, {}, {}, {})
                keyboard.render(rows, ShiftState.LOWER, false)
                val footer = keyboard.getChildAt(keyboard.childCount - 1) as android.view.ViewGroup
                assertTrue(footer.getChildAt(0).contentDescription.toString().startsWith("Đổi ngôn ngữ:"))
                assertEquals("Mở rộng thao tác nhanh", footer.getChildAt(footer.childCount - 1).contentDescription.toString())
                val before = footer.layoutParams.height
                prefs.edit().putInt("keyboard_lift", 40).apply()
                keyboard.render(rows, ShiftState.LOWER, false)
                val after = keyboard.getChildAt(keyboard.childCount - 1).layoutParams.height
                assertEquals((40 * context.resources.displayMetrics.density + .5f).toInt(), after - before)
                prefs.edit().putString("key_style", "flat").apply()
                val restored = KeyboardAppearance.from(prefs)
                assertEquals(0xff2e2447.toInt(), restored.background)
                assertEquals(0xfffbe6ee.toInt(), restored.key)
                assertEquals("flat", restored.style)
                assertEquals(android.graphics.Color.BLACK, KeyboardAppearance.ink(restored.key))
                assertEquals(65L, KeySurfaceDrawable.PRESS_IN_MS)
                assertEquals(91L, KeySurfaceDrawable.PRESS_OUT_MS)
                prefs.edit().putInt("height", 48).putInt("number_height", 72).apply()
                keyboard.render(KeyboardLayout.rows(KeyboardMode.NUMBERS, policy, ShiftState.LOWER, true), ShiftState.LOWER, false)
                assertEquals((48 * context.resources.displayMetrics.density + .5f).toInt(), keyboard.getChildAt(0).layoutParams.height)
                val numeric = EditorPolicy.from(EditorInfo().apply { inputType = InputType.TYPE_CLASS_NUMBER })
                keyboard.render(KeyboardLayout.rows(KeyboardMode.NUMPAD, numeric, ShiftState.LOWER, true), ShiftState.LOWER, false)
                assertEquals((72 * context.resources.displayMetrics.density + .5f).toInt(), keyboard.getChildAt(0).layoutParams.height)
                keyboard.stop()
            } finally { prefs.edit().clear().apply() }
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
