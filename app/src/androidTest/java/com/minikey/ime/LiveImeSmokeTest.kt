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
import org.junit.Test

/** Real touchscreen -> IME service -> separate app's editor; never touches personal apps. */
class LiveImeSmokeTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val automation get() = instrumentation.uiAutomation
    private val device get() = UiDevice.getInstance(instrumentation)
    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).bufferedReader().use { it.readText() }
    }
    @Before fun prepare() {
        val info = automation.serviceInfo
        info.flags = info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        automation.serviceInfo = info
        assertEquals("Enable and select MiniKey before running LiveImeSmokeTest",
            "com.minikey.ime/.AndroidImeService",
            android.provider.Settings.Secure.getString(instrumentation.targetContext.contentResolver, "default_input_method"))
    }
    private fun launch(type: Int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE, action: Int = 1, web: Boolean = false) {
        instrumentation.runOnMainSync {
            instrumentation.targetContext.getSharedPreferences("offline_keyboard", 0).edit().putBoolean("telex", true).apply()
        }
        shell("am start -W -f 0x10008000 -n com.minikey.ime.test/com.minikey.ime.fixture.ExternalEditorActivity --ei type $type --ei action $action --ez web $web")
        SystemClock.sleep(600)
        val field = waitNode(false) { it.className?.toString() == "android.widget.EditText" }
        tap(field)
        waitNode(true) { it.isClickable }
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
        try { tap(waitNode(true) { it.text?.toString() == label }) }
        catch (e: AssertionError) { throw AssertionError("Missing/failed key: $label", e) }
    }
    private fun type(raw: String) { raw.forEach { key(if (it == ' ') "dấu cách" else it.toString()) } }
    private fun value() = waitNode(false) { it.className?.toString() == "android.widget.EditText" }.text?.toString().orEmpty()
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
        key("VI")
        key("⇧"); key("A"); key("a")
        assertEquals("Aa", value())
        val shiftKey = waitNode(true) { it.text?.toString() == "⇧" }
        tap(shiftKey); tap(shiftKey)
        key("B"); key("C"); key("⇪")
        assertEquals("AaBC", value())
        key("123"); key("1"); key("#+="); key("["); key("ABC")
        assertNotNull(waitNode(true) { it.text?.toString() == "EN" })
        type("class")
        assertEquals("AaBC1[class", value())
        key("EN")
    }
    @Test fun emojiAndTrackpadDoNotDuplicateText() {
        launch()
        type("abc")
        tap(waitNode(true) { it.contentDescription?.toString()?.startsWith("Emoji;") == true })
        key("😀"); key("⌫"); key("ABC")
        assertEquals("abc", value())
        val space = waitNode(true) { it.text?.toString() == "dấu cách" }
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
        key("+"); type("123"); key("#")
        assertEquals("+123#", value())
    }
    @Test fun webTelex() {
        launch(web = true)
        type("tieengs vieetj")
        assertEquals("tiếng việt", value())
    }
}
