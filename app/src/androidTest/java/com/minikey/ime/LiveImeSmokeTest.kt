package com.minikey.ime

import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.text.InputType
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Assert.*
import org.junit.Before
import org.junit.After
import org.junit.Test

/** Real touchscreen -> IME service -> separate app's editor; never touches personal apps. */
class LiveImeSmokeTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val automation get() = instrumentation.uiAutomation
    private val device get() = UiDevice.getInstance(instrumentation)
    private fun shell(command: String) {
        val output = ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).bufferedReader().use { it.readText() }
        check(!output.contains("Error:") && !output.contains("Exception")) { "Fixture launch rejected: " + output.take(500) }
    }
    private var savedAuto: Boolean? = null
    private var savedSuggestions: Boolean? = null
    private val prefs get() = instrumentation.targetContext.getSharedPreferences("offline_keyboard", 0)
    @After fun restoreAutoCaps() {
        val edit = prefs.edit()
        savedAuto?.let { edit.putBoolean("auto_capitalize", it) } ?: edit.remove("auto_capitalize")
        savedSuggestions?.let { edit.putBoolean("suggestions", it) } ?: edit.remove("suggestions")
        edit.apply()
    }
    @Before fun prepare() {
        savedAuto = if (prefs.contains("auto_capitalize")) prefs.getBoolean("auto_capitalize", true) else null
        savedSuggestions = if (prefs.contains("suggestions")) prefs.getBoolean("suggestions", true) else null
        prefs.edit().putBoolean("auto_capitalize", false).putBoolean("suggestions", false).apply()
        device.wakeUp()
        SystemClock.sleep(300)
        assertFalse("Unlock the test device before running live IME tests", (instrumentation.targetContext.getSystemService(android.content.Context.KEYGUARD_SERVICE) as android.app.KeyguardManager).isKeyguardLocked)
        val info = automation.serviceInfo
        info.flags = info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        automation.serviceInfo = info
        assertEquals("Enable and select MiniKey before running LiveImeSmokeTest",
            "com.minikey.ime/.AndroidImeService",
            android.provider.Settings.Secure.getString(instrumentation.targetContext.contentResolver, "default_input_method"))
    }
    private fun launch(type: Int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE, action: Int = 1, web: Boolean = false, clipboard: Boolean = false) {
        instrumentation.runOnMainSync {
            instrumentation.targetContext.getSharedPreferences("offline_keyboard", 0).edit().putBoolean("telex", true).apply()
        }
        shell("am start -W -f 0x10008000 -n com.minikey.ime.test/com.minikey.ime.fixture.ExternalEditorActivity --ei type $type --ei action $action --ez web $web --ez clipboard $clipboard")
        SystemClock.sleep(600)
        val field = waitNode(false) { it.className?.toString() == "android.widget.EditText" }
        tap(field)
        try { waitNode(true) { it.isClickable } } catch (first: AssertionError) {
            if (!web) throw first
            // WebView can expose its editor before the first focus/tap is ready.
            tap(waitNode(false) { it.className?.toString() == "android.widget.EditText" })
            waitNode(true) { it.isClickable }
        }
        // Wait for the IME surface's show animation, not just its accessibility nodes.
        SystemClock.sleep(400)
        device.waitForIdle(500)
    }
    private fun find(root: AccessibilityNodeInfo?, predicate: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (root == null) return null
        if (predicate(root)) return root
        for (i in 0 until root.childCount) find(root.getChild(i), predicate)?.let { return it }
        return null
    }
    private fun waitNode(ime: Boolean, predicate: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + 5000
        while (SystemClock.uptimeMillis() < deadline) {
            for (window in automation.windows) {
                if ((window.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) == ime) {
                    find(window.root, predicate)?.let { return it }
                }
            }
            SystemClock.sleep(30)
        }
        throw AssertionError("Missing " + (if (ime) "IME key" else "fixture editor"))
    }
    private fun inject(kind: Int, x: Float, y: Float, down: Long = SystemClock.uptimeMillis()) {
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), kind, x, y, 0)
        event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
        assertTrue(automation.injectInputEvent(event, true))
        event.recycle()
    }
    private fun tap(node: AccessibilityNodeInfo) {
        val bounds = Rect(); node.getBoundsInScreen(bounds)
        // Enqueue the complete tap before waiting for dispatch. A synchronous DOWN
        // can stall under emulator load and accidentally turn Space into a long press.
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, bounds.exactCenterX(), bounds.exactCenterY(), 0)
        val up = MotionEvent.obtain(now, now + 1, MotionEvent.ACTION_UP, bounds.exactCenterX(), bounds.exactCenterY(), 0)
        down.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
        up.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
        try {
            assertTrue(automation.injectInputEvent(down, false))
            assertTrue(automation.injectInputEvent(up, true))
        } finally { down.recycle(); up.recycle() }
        SystemClock.sleep(25)
    }
    private fun key(label: String) {
        try {
            tap(waitNode(true) { if (label == "dấu cách") it.contentDescription?.toString()?.startsWith("Khoảng trắng;") == true else it.text?.toString() == label && (label != "😀" || it.parent?.className?.toString() == "android.widget.GridView") })
            // Accessibility may expose the new tree before the IME surface finishes resizing.
            if (label in listOf("123", "ABC", "#+=", "⇧", "⇪")) {
                device.waitForIdle(500)
                SystemClock.sleep(250)
            }
        }
        catch (e: AssertionError) { throw AssertionError("Missing/failed key: $label", e) }
    }
    private fun type(raw: String) { raw.forEach { key(if (it == ' ') "dấu cách" else it.toString()) } }
    private fun value() = waitNode(false) { it.className?.toString() == "android.widget.EditText" }.text?.toString().orEmpty()
    @Test fun autoCapsAndNewTelexThroughRealIme() {
        launch()
        prefs.edit().putBoolean("auto_capitalize", true).apply()
        SystemClock.sleep(200)
        key("C"); type("huyenje")
        assertEquals("Chuyện", value())
        key("dấu cách"); type("ddaxaaaa")
        assertEquals("Chuyện đãaaaa", value())
        key("123"); key("."); key("dấu cách"); key("W")
        assertEquals("Chuyện đãaaaa. Ư", value())
        key("↵"); key("H"); type("i")
        assertEquals("Chuyện đãaaaa. Ư\nHi", value())
    }
    @Test fun lateAccentSurvivesSpaceThroughRealIme() {
        val saved = if (prefs.contains("late_accents")) prefs.getBoolean("late_accents", true) else null
        try {
            prefs.edit().putBoolean("late_accents", true).apply()
            launch()
            type("ddwocj")
            assertEquals("đưọc", value())
            key("dấu cách")
            SystemClock.sleep(1200)
            key("⌫"); key("w")
            assertEquals("được", value())
            key("dấu cách"); type("ban")
            key("dấu cách")
            key("s")
            assertEquals("được ban s", value())
        } finally {
            val edit = prefs.edit()
            saved?.let { edit.putBoolean("late_accents", it) } ?: edit.remove("late_accents")
            edit.apply()
        }
    }
    @Test fun nativeTelexAndNewline() {
        launch()
        type("tieengs vieetj")
        assertEquals("tiếng việt", value())
        key("↵"); type("chaof")
        assertEquals("tiếng việt\nchào", value())
    }
    @Test fun shiftCapsSymbolsAndLanguageStayStable() {
        launch()
        // Test casing in English: Aa intentionally composes to Â in Telex.
        tap(waitNode(true) { it.contentDescription?.toString()?.startsWith("Đổi ngôn ngữ:") == true })
        key("⇧"); key("A"); key("a")
        assertEquals("Aa", value())
        val shiftKey = waitNode(true) { it.text?.toString() == "⇧" }
        tap(shiftKey); tap(shiftKey)
        key("B"); key("C"); key("⇪")
        assertEquals("AaBC", value())
        key("123"); key("1"); key("#+="); key("["); key("ABC")
        assertNotNull(waitNode(true) { it.contentDescription?.toString()?.startsWith("Đổi ngôn ngữ: English") == true })
        type("class")
        assertEquals("AaBC1[class", value())
        tap(waitNode(true) { it.contentDescription?.toString()?.startsWith("Đổi ngôn ngữ:") == true })
    }
    @Test fun emojiAndTrackpadDoNotDuplicateText() {
        launch()
        type("abc")
        tap(waitNode(true) { it.contentDescription?.toString()?.startsWith("Emoji;") == true })
        device.waitForIdle(500); SystemClock.sleep(450)
        key("😀")
        val insertedDeadline = SystemClock.uptimeMillis() + 2000
        while (value() != "abc😀" && SystemClock.uptimeMillis() < insertedDeadline) SystemClock.sleep(30)
        assertEquals("abc😀", value())
        key("⌫"); key("ABC")
        val deletedDeadline = SystemClock.uptimeMillis() + 2000
        while (value() != "abc" && SystemClock.uptimeMillis() < deletedDeadline) SystemClock.sleep(30)
        val actual = value()
        assertEquals("UTF16: " + actual.map { it.code.toString(16) }, "abc", actual)
        val space = waitNode(true) { it.contentDescription?.toString()?.startsWith("Khoảng trắng;") == true }
        val bounds = Rect(); space.getBoundsInScreen(bounds)
        val down = SystemClock.uptimeMillis()
        inject(MotionEvent.ACTION_DOWN, bounds.exactCenterX(), bounds.exactCenterY(), down)
        SystemClock.sleep(android.view.ViewConfiguration.getLongPressTimeout() + 80L)
        inject(MotionEvent.ACTION_MOVE, bounds.exactCenterX() - 60, bounds.exactCenterY(), down)
        inject(MotionEvent.ACTION_UP, bounds.exactCenterX() - 60, bounds.exactCenterY(), down)
        assertEquals("abc", value())
    }
    @Test fun directEmailAndSearchAction() {
        launch(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 5)
        type("aas"); key("@"); type("a"); key("."); type("com")
        assertEquals("aas@a.com", value())
        launch(InputType.TYPE_CLASS_TEXT, 3)
        type("abc"); key("Tìm")
        assertNotNull(waitNode(false) { it.text?.toString() == "Action:3" })
    }
    @Test fun rotationRetainsCommittedTextAndAcceptsNextWord() {
        launch()
        type("tieengs")
        assertEquals("tiếng", value())
        try {
            device.setOrientationLeft()
            SystemClock.sleep(800)
            key("dấu cách"); type("vieetj")
            assertEquals("tiếng việt", value())
        } finally {
            device.setOrientationNatural()
            SystemClock.sleep(500)
            device.unfreezeRotation()
        }
    }
    @Test fun numericAndPhoneFields() {
        launch(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED or InputType.TYPE_NUMBER_FLAG_DECIMAL, 6)
        key("-"); type("12"); key("."); type("3")
        assertEquals("-12.3", value())
        key("⌫"); assertEquals("-12.", value())
        key("Xong")
        assertNotNull(waitNode(false) { it.text?.toString() == "Action:6" })
        launch(InputType.TYPE_CLASS_PHONE, 5)
        key("+"); type("123")
        val zero = waitNode(true) { it.text?.toString() == "0" }
        val bounds = Rect(); zero.getBoundsInScreen(bounds)
        val down = SystemClock.uptimeMillis()
        inject(MotionEvent.ACTION_DOWN, bounds.exactCenterX(), bounds.exactCenterY(), down)
        SystemClock.sleep(android.view.ViewConfiguration.getLongPressTimeout() + 80L)
        inject(MotionEvent.ACTION_UP, bounds.exactCenterX(), bounds.exactCenterY(), down)
        assertEquals("+123#", value())
    }
    @Test fun clipboardLivesInExtendWithoutReadButton() {
        launch()
        type("abc")
        tap(waitNode(true) { it.contentDescription?.toString() == "Mở rộng thao tác nhanh" })
        SystemClock.sleep(400)
        tap(waitNode(true) { it.contentDescription?.toString() == "Clipboard" && it.isClickable })
        device.waitForIdle(500)
        SystemClock.sleep(400)
        assertNotNull(waitNode(true) { it.text?.toString() == "Tự nhớ Copy • 2 giờ" })
        assertNotNull(waitNode(true) { it.text?.toString() == "Đã ghim" })
        key("ABC"); type("ghi")
        assertEquals("abcghi", value())
    }
    @Test fun automaticClipboardRecordsCopyFromAnotherAppAndPastes() {
        val context = instrumentation.targetContext
        val manager = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val original = manager.primaryClip
        val prefs = context.getSharedPreferences("offline_keyboard", 0)
        val oldAuto = prefs.getBoolean("auto_clipboard", true)
        val hadAuto = prefs.contains("auto_clipboard")
        val marker = "MiniKey automatic clipboard fixture"
        try {
            prefs.edit().putBoolean("auto_clipboard", true).commit()
            launch(clipboard = true)
            tap(waitNode(false) { it.text?.toString() == "Copy mẫu kiểm thử" })
            val deadline = SystemClock.uptimeMillis() + 5000
            while (SystemClock.uptimeMillis() < deadline && ClipboardStore.production(context).entries().none { it.text == marker }) SystemClock.sleep(100)
            assertTrue(ClipboardStore.production(context).entries().any { it.text == marker })
            tap(waitNode(true) { it.contentDescription?.toString() == "Mở rộng thao tác nhanh" })
            SystemClock.sleep(400)
            tap(waitNode(true) { it.contentDescription?.toString() == "Clipboard" && it.isClickable })
            SystemClock.sleep(400)
            tap(waitNode(true) { it.text?.toString() == marker })
            SystemClock.sleep(400)
            assertTrue("Fixture paste mismatch", value() == marker)
        } finally {
            if (original != null) manager.setPrimaryClip(original)
            else if (android.os.Build.VERSION.SDK_INT >= 28) manager.clearPrimaryClip()
            else manager.setPrimaryClip(android.content.ClipData.newPlainText("", ""))
            SystemClock.sleep(200)
            val store = ClipboardStore.production(context)
            store.entries().filter { it.text == marker }.forEach { store.remove(it.id) }
            if (hadAuto) prefs.edit().putBoolean("auto_clipboard", oldAuto).commit()
            else prefs.edit().remove("auto_clipboard").commit()
        }
    }
    @Test fun commaLanguageAndSymbolsReturnToAbc() {
        launch()
        assertNotNull(waitNode(true) { it.text?.toString() == "VI · Telex" })
        key(","); key("123"); key("@"); key("dấu cách"); key("a")
        assertEquals(",@ a", value())
        tap(waitNode(true) { it.contentDescription?.toString()?.startsWith("Đổi ngôn ngữ:") == true })
        assertNotNull(waitNode(true) { it.text?.toString() == "EN" })
    }
    @Test fun webTelex() {
        launch(web = true)
        type("tieengs vieetj")
        assertEquals("tiếng việt", value())
    }
    @Test fun fastMultiTouchTypingThroughRealIme() {
        launch()
        // Space now always commits; free-order modifiers remain within their own word.
        val phrase = "tieengs vieetj ddwocjw nguoifw"
        val coords = phrase.map { ch ->
            val label = if (ch == ' ') "dấu cách" else ch.toString()
            val node = waitNode(true) { if (ch == ' ') it.contentDescription?.toString()?.startsWith("Khoảng trắng;") == true else it.text?.toString() == label }
            val b = Rect(); node.getBoundsInScreen(b)
            b.exactCenterX() to b.exactCenterY()
        }
        fun sendMulti(downTime: Long, eventTime: Long, action: Int, ids: IntArray, xs: FloatArray, ys: FloatArray) {
            val props = Array(ids.size) { i ->
                MotionEvent.PointerProperties().apply { id = ids[i]; toolType = MotionEvent.TOOL_TYPE_FINGER }
            }
            val pcs = Array(ids.size) { i ->
                MotionEvent.PointerCoords().apply { x = xs[i]; y = ys[i]; pressure = 1f; size = 1f }
            }
            val ev = MotionEvent.obtain(downTime, eventTime, action, ids.size, props, pcs, 0, 0, 1f, 1f, 0, 0,
                android.view.InputDevice.SOURCE_TOUCHSCREEN, 0)
            try { assertTrue(automation.injectInputEvent(ev, true)) } finally { ev.recycle() }
        }
        val start = SystemClock.uptimeMillis()
        var prevId = -1
        var prevX = 0f
        var prevY = 0f
        coords.forEachIndexed { idx, (x, y) ->
            val id = idx % 2
            val now = SystemClock.uptimeMillis()
            if (prevId == -1) {
                sendMulti(start, now, MotionEvent.ACTION_DOWN, intArrayOf(id), floatArrayOf(x), floatArrayOf(y))
            } else {
                sendMulti(start, now, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                    intArrayOf(prevId, id), floatArrayOf(prevX, x), floatArrayOf(prevY, y))
                SystemClock.sleep(6)
                sendMulti(start, SystemClock.uptimeMillis(), MotionEvent.ACTION_POINTER_UP or (0 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                    intArrayOf(prevId, id), floatArrayOf(prevX, x), floatArrayOf(prevY, y))
            }
            prevId = id; prevX = x; prevY = y
            SystemClock.sleep(6)
        }
        sendMulti(start, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, intArrayOf(prevId), floatArrayOf(prevX), floatArrayOf(prevY))
        SystemClock.sleep(200)
        assertEquals("tiếng việt được người", value())
    }
}
