package com.minikey.ime

import android.content.Intent
import android.graphics.*
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class LiveGlassTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    @Test fun dockAndKeyBodiesDoNotPaintAnOpaqueBackdrop() {
        val image = Bitmap.createBitmap(400, 260, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        LiveGlassDrawable(1f, "liquid").apply { setBounds(0, 0, 400, 260); draw(canvas) }
        assertEquals(0, Color.alpha(image.getPixel(200, 130)))
        val key = KeySurfaceDrawable(Color.WHITE, Color.WHITE, "glass", 1f, .24f, liveGlass = true)
        key.setBounds(0, 0, 120, 100)
        key.draw(canvas)
        assertTrue("Neutral glass leaves most of the underlying color visible",
            Color.alpha(image.getPixel(60, 50)) in 0..70)
        image.recycle()
    }
    @Test fun singleEdgeGlassBorderIsThinAndReactsSubtlyToTilt() {
        val tilt = GlassTiltState(0f, 0f)
        val density = 3f
        val w = 150; val h = 150
        fun renderKey(): Bitmap {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val key = KeySurfaceDrawable(Color.WHITE, Color.WHITE, "glass", density, .24f, liveGlass = true, tilt = tilt)
            key.setBounds(0, 0, w, h)
            key.draw(Canvas(bmp))
            return bmp
        }
        val flat = renderKey()
        // Center stays calm & very translucent (lighter face).
        assertTrue("Center fill should stay very light", Color.alpha(flat.getPixel(w / 2, h / 2)) in 1..40)
        // Top border edge catches brighter white highlight than opposite bottom edge (single-edge gloss).
        val topY = (4.5f * density).toInt()
        val botY = h - (4.5f * density).toInt() - 1
        val topWhite = (0..2).maxOf { dy -> Color.red(flat.getPixel(w / 2, topY + dy)) * Color.alpha(flat.getPixel(w / 2, topY + dy)) }
        val botWhite = (0..2).maxOf { dy -> Color.red(flat.getPixel(w / 2, botY - dy)) * Color.alpha(flat.getPixel(w / 2, botY - dy)) }
        assertTrue("Single-edge rim must highlight top edge more than bottom: top=$topWhite bot=$botWhite", topWhite > botWhite)

        // Tilting left vs right shifts the rim light subtly between left/right corners.
        tilt.x = -0.9f; tilt.y = 0.2f
        val leftTilted = renderKey()
        tilt.x = 0.9f; tilt.y = 0.2f
        val rightTilted = renderKey()
        var diffPixels = 0
        for (y in 0 until h step 2) {
            for (x in 0 until w step 2) {
                if (leftTilted.getPixel(x, y) != rightTilted.getPixel(x, y)) diffPixels++
            }
        }
        assertTrue("Tilting device must shift glass rim/shadow subtly", diffPixels > 20)
        flat.recycle(); leftTilted.recycle(); rightTilted.recycle()
    }
    @Test fun realImeShowsChangingExternalAppThroughItsGaps() {
        val context = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)
        val serviceInfo = instrumentation.uiAutomation.serviceInfo
        serviceInfo.flags = serviceInfo.flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        instrumentation.uiAutomation.serviceInfo = serviceInfo
        val prefs = context.getSharedPreferences("offline_keyboard", 0)
        val previous = prefs.all
        val file = File(context.cacheDir, "live-glass-fixture.png")
        try {
            prefs.edit().putString("key_style", "glass").putInt("glass_blur", 0)
                .putBoolean("suggestions", false).putBoolean("auto_capitalize", false).commit()
            val launched = android.os.ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.uiAutomation.executeShellCommand(
                    "am start -W -f 0x10008000 -n com.minikey.ime.test/com.minikey.ime.fixture.ExternalEditorActivity --ez glass true"))
                .bufferedReader().use { it.readText() }
            assertFalse("Fixture launch failed: $launched", launched.contains("Error:"))
            assertTrue("External fixture button must be visible",
                device.wait(Until.hasObject(By.text("Đổi nền fixture")), 5_000))
            device.findObject(By.clazz(android.widget.EditText::class.java)).click()
            fun findQ(node: android.view.accessibility.AccessibilityNodeInfo?): android.view.accessibility.AccessibilityNodeInfo? {
                if (node == null) return null
                if (node.contentDescription?.toString() == "q") return node
                for (index in 0 until node.childCount) findQ(node.getChild(index))?.let { return it }
                return null
            }
            var qNode: android.view.accessibility.AccessibilityNodeInfo? = null
            val deadline = android.os.SystemClock.uptimeMillis() + 5_000
            while (qNode == null && android.os.SystemClock.uptimeMillis() < deadline) {
                instrumentation.uiAutomation.windows
                    .filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD }
                    .forEach { qNode = findQ(it.root) ?: qNode }
                if (qNode == null) android.os.SystemClock.sleep(30)
            }
            assertNotNull("Real IME q must be visible in its own accessibility window", qNode)
            val q = Rect()
            qNode!!.getBoundsInScreen(q)
            fun sample(): Int {
                device.waitForIdle()
                android.os.SystemClock.sleep(200)
                assertTrue(device.takeScreenshot(file))
                val bitmap = BitmapFactory.decodeFile(file.path)
                val color = bitmap.getPixel(q.right, q.centerY())
                bitmap.recycle()
                return color
            }
            val before = sample()
            device.findObject(By.text("Đổi nền fixture")).click()
            val after = sample()
            val distance = kotlin.math.abs(Color.red(before) - Color.red(after)) +
                kotlin.math.abs(Color.green(before) - Color.green(after)) +
                kotlin.math.abs(Color.blue(before) - Color.blue(after))
            assertTrue("Live app color must change under IME gaps: $before -> $after", distance > 100)
        } finally {
            device.pressBack(); device.pressBack()
            val edit = prefs.edit()
            listOf("key_style", "glass_blur", "suggestions", "auto_capitalize").forEach { key ->
                when (val value = previous[key]) {
                    is String -> edit.putString(key, value)
                    is Int -> edit.putInt(key, value)
                    is Boolean -> edit.putBoolean(key, value)
                    else -> edit.remove(key)
                }
            }
            edit.commit(); file.delete()
        }
    }
}
