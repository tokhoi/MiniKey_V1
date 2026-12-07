package com.minikey.ime

import android.content.Context
import android.content.ContextWrapper
import android.graphics.*
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class GlassV3Test {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun presetsEdgeModesAndBlurPersist() {
        val prefs = context.getSharedPreferences("glass_v3_fixture", 0)
        try {
            prefs.edit().clear().putString("glass_scene", "sunset").putString("glass_edge", "magic").putInt("glass_blur", 40).commit()
            val sunset = KeyboardAppearance.from(prefs)
            assertTrue(sunset.liveGlass)
            assertEquals("magic", sunset.edge); assertEquals(24, sunset.blur)
            prefs.edit().putString("glass_scene", "aurora").putInt("key_color", Color.RED)
                .putInt("background_color", Color.MAGENTA).commit()
            val transparent = KeyboardAppearance.from(prefs)
            assertEquals(sunset.background, transparent.background)
            assertEquals(sunset.key, transparent.key)
            prefs.edit().putString("key_style", "flat").commit()
            assertEquals(Color.RED, KeyboardAppearance.from(prefs).key)
            assertTrue(GlassScenes.edgeStrength("magic") > GlassScenes.edgeStrength("liquid"))
            assertTrue(GlassScenes.edgeStrength("liquid") > GlassScenes.edgeStrength("material"))
        } finally { prefs.edit().clear().commit() }
    }
    @Test fun backgroundsRenderDistinctColorsWithTransparentCorners() {
        val colors = GlassScenes.names.keys.map { scene ->
            val palette = GlassScenes.palette(scene)
            val appearance = KeyboardAppearance(palette.wash, palette.key, palette.key, palette.accent, "glass", scene = scene)
            val bitmap = Bitmap.createBitmap(400, 260, Bitmap.Config.ARGB_8888)
            GlassBackdropDrawable(appearance, 1f).apply { setBounds(0, 0, 400, 260); draw(Canvas(bitmap)) }
            assertEquals(0, Color.alpha(bitmap.getPixel(0, 0)))
            val center = bitmap.getPixel(200, 130)
            assertEquals(255, Color.alpha(center))
            bitmap.recycle(); center
        }
        assertEquals(3, colors.distinct().size)
    }
    @Test fun pickedImageIsCopiedSampledBlurredAndRemovedInIsolatedStorage() {
        val folder = File(context.cacheDir, "glass_photo_fixture").apply { mkdirs() }
        val prefs = context.getSharedPreferences("glass_photo_fixture", 0)
        val wrapped = object : ContextWrapper(context) {
            override fun getApplicationContext(): Context = this
            override fun getNoBackupFilesDir(): File = folder
            override fun getSharedPreferences(name: String, mode: Int) = prefs
        }
        try {
            val image = Bitmap.createBitmap(24, 32, Bitmap.Config.ARGB_8888)
            Canvas(image).apply {
                val paint = Paint().apply { shader = LinearGradient(0f, 0f, 24f, 32f, Color.MAGENTA, Color.CYAN, Shader.TileMode.CLAMP) }
                drawPaint(paint)
            }
            val source = File(folder, "source.png")
            source.outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            image.recycle()
            val saved = CountDownLatch(1); var success = false
            GlassWallpaper.import(wrapped, Uri.fromFile(source)) { success = it; saved.countDown() }
            assertTrue(saved.await(5, TimeUnit.SECONDS)); assertTrue(success)
            assertTrue(File(folder, "keyboard_wallpaper.png").exists())
            assertEquals("photo", prefs.getString("glass_scene", ""))
            assertEquals(255, Color.alpha(prefs.getInt("background_color", 0)))
            val loaded = CountDownLatch(1)
            GlassWallpaper.bitmap(wrapped, 9) { loaded.countDown() }
            assertTrue(loaded.await(5, TimeUnit.SECONDS))
            assertNotNull(GlassWallpaper.bitmap(wrapped, 9) {})
            val revision = prefs.getLong("wallpaper_revision", 0)
            val bad = File(folder, "invalid.png").apply { writeText("fixture, not an image") }
            val rejected = CountDownLatch(1); var badResult = true
            GlassWallpaper.import(wrapped, Uri.fromFile(bad)) { badResult = it; rejected.countDown() }
            assertTrue(rejected.await(5, TimeUnit.SECONDS)); assertFalse(badResult)
            assertEquals(revision, prefs.getLong("wallpaper_revision", 0))
            val removed = CountDownLatch(1)
            GlassWallpaper.remove(wrapped) { removed.countDown() }
            assertTrue(removed.await(5, TimeUnit.SECONDS))
            assertFalse(File(folder, "keyboard_wallpaper.png").exists())
            assertEquals("aurora", prefs.getString("glass_scene", ""))
        } finally { prefs.edit().clear().commit(); folder.deleteRecursively() }
    }
}
