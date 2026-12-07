package com.minikey.ime

import android.os.SystemClock
import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.Before
import org.junit.After
import org.junit.Assert.*
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.LinearLayout

@Suppress("DEPRECATION")
class KeyboardTouchSmokeTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private lateinit var activity: SettingsActivity
    private lateinit var keyboard: KeyboardUi
    private val outputs = mutableListOf<String>()
    private val moves = mutableListOf<Int>()
    private var downTime = 0L
    @Before fun setUp() {
        activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as SettingsActivity
        instrumentation.waitForIdleSync()
        val host = activity
        androidx.test.uiautomator.UiDevice.getInstance(instrumentation).wakeUp()
        instrumentation.runOnMainSync {
            host.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            keyboard = KeyboardUi(host, { outputs.add(it) }, { moves.add(it) }, { outputs.add("PICKER") })
            host.setContentView(keyboard)
            keyboard.render(listOf(RowSpec(listOf(
                KeySpec("a", variants = listOf("á", "à")),
                KeySpec("Space", "SPACE", 3f), KeySpec("⌫", "DELETE")))), ShiftState.LOWER, false)
        }
        instrumentation.waitForIdleSync()
        val deadline = SystemClock.uptimeMillis() + 3_000
        var measured = false
        while (!measured && SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync { measured = keyboard.width > 0 && keyboard.height > 0 && key(0).width > 0 }
            if (!measured) SystemClock.sleep(30)
        }
        assertTrue("Touch fixture must be measured on an unlocked device", measured)
    }
    private fun key(index: Int): View = (keyboard.getChildAt(0) as LinearLayout).getChildAt(index)
    private fun event(view: View, action: Int, x: Float = view.width / 2f) {
        instrumentation.runOnMainSync {
            val now = SystemClock.uptimeMillis()
            if (action == MotionEvent.ACTION_DOWN) downTime = now
            val event = MotionEvent.obtain(downTime, now, action, x, view.height / 2f, 0)
            view.dispatchTouchEvent(event); event.recycle()
        }
    }
    @Test fun testTouchCellEdgeCommitsOneLetter() {
        val letter = key(0)
        event(letter, MotionEvent.ACTION_DOWN, 1f)
        event(letter, MotionEvent.ACTION_UP, 1f)
        assertEquals(listOf("a"), outputs)
    }
    @Test fun testHeldSpaceMovesWithoutInserting() {
        val space = key(1)
        event(space, MotionEvent.ACTION_DOWN)
        SystemClock.sleep(ViewConfiguration.getLongPressTimeout() + 80L)
        event(space, MotionEvent.ACTION_MOVE, space.width / 2f + 100)
        event(space, MotionEvent.ACTION_UP, space.width / 2f + 100)
        assertTrue(outputs.isEmpty())
        assertTrue(moves.isNotEmpty())
    }
    @Test fun testDeleteStopsImmediatelyAfterRelease() {
        val delete = key(2)
        event(delete, MotionEvent.ACTION_DOWN)
        // Wait for an observed repeat instead of assuming an unloaded UI thread.
        val deadline = SystemClock.uptimeMillis() + ViewConfiguration.getLongPressTimeout() + 3000L
        var repeated = false
        while (!repeated && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(30)
            instrumentation.runOnMainSync { repeated = outputs.size >= 3 }
        }
        event(delete, MotionEvent.ACTION_UP)
        val count = outputs.size
        assertTrue("Delete did not begin repeating before the deadline", repeated)
        SystemClock.sleep(200)
        assertEquals(count, outputs.size)
        assertTrue(outputs.all { it == "DELETE" })
    }
    @Test fun testCancelDoesNotCommitAndStopsRepeat() {
        val letter = key(0)
        event(letter, MotionEvent.ACTION_DOWN)
        event(letter, MotionEvent.ACTION_CANCEL)
        assertTrue(outputs.isEmpty())
        val delete = key(2)
        event(delete, MotionEvent.ACTION_DOWN)
        event(delete, MotionEvent.ACTION_CANCEL)
        val count = outputs.size
        SystemClock.sleep(ViewConfiguration.getLongPressTimeout() + 100L)
        assertEquals(count, outputs.size)
    }
    @Test fun testHeldVariantCommitsOnlyVariant() {
        val letter = key(0)
        event(letter, MotionEvent.ACTION_DOWN)
        SystemClock.sleep(ViewConfiguration.getLongPressTimeout() + 80L)
        event(letter, MotionEvent.ACTION_UP)
        assertEquals(listOf("á"), outputs)
    }
    @Test fun testHeldZeroInSensitiveNumpadInsertsOnlyHash() {
        instrumentation.runOnMainSync {
            keyboard.render(listOf(RowSpec(listOf(KeySpec("0", variants = listOf("#"))))), ShiftState.LOWER, true)
        }
        instrumentation.waitForIdleSync()
        val zero = key(0)
        event(zero, MotionEvent.ACTION_DOWN)
        SystemClock.sleep(ViewConfiguration.getLongPressTimeout() + 80L)
        event(zero, MotionEvent.ACTION_UP)
        assertEquals(listOf("#"), outputs)
    }
    @Test fun testFastMultiTouchRolloverPreservesExactOrderWithoutDrops() {
        val policy = EditorPolicy.from(android.view.inputmethod.EditorInfo().apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT
        })
        instrumentation.runOnMainSync {
            outputs.clear()
            keyboard.render(KeyboardLayout.rows(KeyboardMode.ABC, policy, ShiftState.LOWER, true), ShiftState.LOWER, false)
        }
        instrumentation.waitForIdleSync()
        fun centerOf(label: String): Pair<Float, Float> {
            for (r in 0 until keyboard.childCount - 1) {
                val row = keyboard.getChildAt(r) as? LinearLayout ?: continue
                for (c in 0 until row.childCount) {
                    val v = row.getChildAt(c) as? android.widget.TextView ?: continue
                    if (v.text.toString() == label || (label == "dấu cách" && v.contentDescription?.toString()?.startsWith("Khoảng trắng;") == true)) {
                        return (row.left + v.left + v.width / 2f) to (row.top + v.top + v.height / 2f)
                    }
                }
            }
            throw AssertionError("Key not found: $label")
        }
        fun pointerEvent(downTime: Long, eventTime: Long, action: Int, ids: IntArray, xs: FloatArray, ys: FloatArray) {
            val props = Array(ids.size) { i ->
                MotionEvent.PointerProperties().apply { id = ids[i]; toolType = MotionEvent.TOOL_TYPE_FINGER }
            }
            val coords = Array(ids.size) { i ->
                MotionEvent.PointerCoords().apply { x = xs[i]; y = ys[i]; pressure = 1f; size = 1f }
            }
            val ev = MotionEvent.obtain(downTime, eventTime, action, ids.size, props, coords, 0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0)
            keyboard.dispatchTouchEvent(ev)
            ev.recycle()
        }
        val phrase = "tieengs vieetj dduowcj khong bi mat chu"
        val expected = phrase.map { if (it == ' ') "SPACE" else it.toString() }
        val elapsedMs = run {
            var start = 0L
            var end = 0L
            instrumentation.runOnMainSync {
                val points = phrase.map { centerOf(if (it == ' ') "dấu cách" else it.toString()) }
                start = SystemClock.uptimeMillis()
                var t = start
                // Simulate rapid overlapping two-thumb typing: next thumb lands BEFORE previous thumb lifts.
                var prevId = -1
                var prevX = 0f
                var prevY = 0f
                points.forEachIndexed { idx, (x, y) ->
                    val id = idx % 2
                    t += 8
                    if (prevId == -1) {
                        pointerEvent(start, t, MotionEvent.ACTION_DOWN, intArrayOf(id), floatArrayOf(x), floatArrayOf(y))
                    } else {
                        // Second finger touches down while first finger is still pressed (ACTION_POINTER_DOWN, index 1).
                        pointerEvent(start, t, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                            intArrayOf(prevId, id), floatArrayOf(prevX, x), floatArrayOf(prevY, y))
                        t += 4
                        // First finger lifts off (ACTION_POINTER_UP, index 0).
                        pointerEvent(start, t, MotionEvent.ACTION_POINTER_UP or (0 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                            intArrayOf(prevId, id), floatArrayOf(prevX, x), floatArrayOf(prevY, y))
                    }
                    prevId = id; prevX = x; prevY = y
                }
                t += 4
                pointerEvent(start, t, MotionEvent.ACTION_UP, intArrayOf(prevId), floatArrayOf(prevX), floatArrayOf(prevY))
                end = SystemClock.uptimeMillis()
            }
            end - start
        }
        assertEquals(expected, outputs)
        assertTrue("Multi-touch burst took too long: ${elapsedMs}ms", elapsedMs < 350L)
    }
    @Test fun testHoldDeleteThroughCentralizedTouchRepeatsFast() {
        val policy = EditorPolicy.from(android.view.inputmethod.EditorInfo().apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT
        })
        instrumentation.runOnMainSync {
            outputs.clear()
            keyboard.render(KeyboardLayout.rows(KeyboardMode.ABC, policy, ShiftState.LOWER, true), ShiftState.LOWER, false)
        }
        instrumentation.waitForIdleSync()
        var delX = 0f
        var delY = 0f
        instrumentation.runOnMainSync {
            val row = (0 until keyboard.childCount).map { keyboard.getChildAt(it) }.filterIsInstance<LinearLayout>()
                .first { r -> (0 until r.childCount).any { (r.getChildAt(it) as? android.widget.TextView)?.text.toString() == "⌫" } }
            val del = (0 until row.childCount).map { row.getChildAt(it) }
                .first { (it as? android.widget.TextView)?.text.toString() == "⌫" }
            delX = row.left + del.left + del.width / 2f
            delY = row.top + del.top + del.height / 2f
            val now = SystemClock.uptimeMillis()
            downTime = now
            val ev = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, delX, delY, 0)
            keyboard.dispatchTouchEvent(ev); ev.recycle()
        }
        SystemClock.sleep(520L)
        instrumentation.runOnMainSync {
            val now = SystemClock.uptimeMillis()
            val ev = MotionEvent.obtain(downTime, now, MotionEvent.ACTION_UP, delX, delY, 0)
            keyboard.dispatchTouchEvent(ev); ev.recycle()
        }
        val countAfterRelease = outputs.size
        assertTrue("Expected fast centralized hold-delete (>= 8 deletes in 520ms), got $countAfterRelease", countAfterRelease >= 8)
        assertTrue(outputs.all { it == "DELETE" })
        SystemClock.sleep(150L)
        assertEquals("Delete must stop immediately after release", countAfterRelease, outputs.size)
    }
    @After fun tearDown() {
        instrumentation.runOnMainSync { keyboard.stop(); activity.finish() }
    }
}
