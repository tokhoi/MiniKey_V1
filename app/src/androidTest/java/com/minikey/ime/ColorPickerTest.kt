package com.minikey.ime

import android.app.AlertDialog
import android.content.Intent
import android.graphics.*
import android.view.*
import android.widget.*
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class ColorPickerTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private fun views(v: View): List<View> = listOf(v) + if (v is ViewGroup)
        (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()
    @Test fun rgbPickerAppliesOnlyOnConfirmationAndPreservesAlpha() {
        val activity = inst.startActivitySync(Intent(inst.targetContext, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        var result: Int? = null
        lateinit var dialog: AlertDialog
        try {
            inst.runOnMainSync { dialog = RgbColorPicker.show(activity, "RGB fixture", Color.argb(128, 40, 80, 160)) { result = it } }
            inst.waitForIdleSync()
            inst.runOnMainSync {
                val all = views(dialog.window!!.decorView)
                assertEquals(5, all.filterIsInstance<SeekBar>().size)
                val plane = all.filterIsInstance<ColorPlane>().single()
                val bitmap = Bitmap.createBitmap(plane.width, plane.height, Bitmap.Config.ARGB_8888)
                plane.draw(Canvas(bitmap))
                val hsv = FloatArray(3)
                Color.colorToHSV(bitmap.getPixel((plane.width * .9f).toInt(), (plane.height * .1f).toInt()), hsv)
                assertTrue("SV plane must show saturated, bright colors", hsv[1] > .8f && hsv[2] > .8f)
                bitmap.recycle()
                val event = MotionEvent.obtain(0, 0, MotionEvent.ACTION_UP, plane.width * .8f, plane.height * .3f, 0)
                plane.onTouchEvent(event); event.recycle()
                assertNull(result)
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            }
            inst.waitForIdleSync()
            assertNotNull(result)
            assertEquals(128, Color.alpha(result!!))
            assertNotEquals(Color.argb(128, 40, 80, 160), result)
            val saved = result
            inst.runOnMainSync {
                dialog = RgbColorPicker.show(activity, "Cancel fixture", Color.RED) { result = it }
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
            }
            inst.waitForIdleSync()
            assertEquals(saved, result)
        } finally { inst.runOnMainSync { runCatching { dialog.dismiss() }; activity.finish() } }
    }
    @Test fun alphaActuallyChangesRenderedKeysAndBackgroundStaysOpaque() {
        val context = inst.targetContext
        inst.runOnMainSync {
            fun pixel(alpha: Int): Int {
                val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
                val drawable = KeySurfaceDrawable(Color.argb(alpha, 90, 100, 120), Color.BLUE, "flat", 1f)
                drawable.setBounds(0, 0, 100, 100); drawable.draw(Canvas(bitmap))
                val pixel = bitmap.getPixel(50, 50); bitmap.recycle(); return pixel
            }
            assertEquals(0, Color.alpha(pixel(0)))
            assertEquals(128, Color.alpha(pixel(128)))
            assertEquals(255, Color.alpha(pixel(255)))
            val prefs = context.getSharedPreferences("color_picker_fixture", 0)
            try {
                prefs.edit().putInt("background_color", 0x00445566).commit()
                assertEquals(255, Color.alpha(KeyboardAppearance.from(prefs).background))
            } finally { prefs.edit().clear().commit() }
        }
    }
}
