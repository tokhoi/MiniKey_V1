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
        val host = activity
        instrumentation.runOnMainSync {
            keyboard = KeyboardUi(host, { outputs.add(it) }, { moves.add(it) }, { outputs.add("PICKER") })
            host.setContentView(keyboard)
            keyboard.render(listOf(RowSpec(listOf(
                KeySpec("a", variants = listOf("á", "à")),
                KeySpec("Space", "SPACE", 3f), KeySpec("⌫", "DELETE")))), ShiftState.LOWER, false)
        }
        instrumentation.waitForIdleSync()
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
    @After fun tearDown() {
        instrumentation.runOnMainSync { keyboard.stop(); activity.finish() }
    }
}
