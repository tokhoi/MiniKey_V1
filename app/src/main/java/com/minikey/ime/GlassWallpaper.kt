package com.minikey.ime

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max

/** Only user-picked images are read. Decoding, palette sampling and blur never run on UI. */
object GlassWallpaper {
    const val PICK_IMAGE = 902
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "MiniKey-wallpaper").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    private val cache = linkedMapOf<String, Bitmap?>()
    private val callbacks = mutableListOf<() -> Unit>()
    private var loading = ""
    @Volatile private var generation = 0
    private fun file(context: Context) = File(context.noBackupFilesDir, "keyboard_wallpaper.png")
    fun pick(activity: Activity) {
        activity.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            type = "image/*"; addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, PICK_IMAGE)
    }
    fun import(context: Context, uri: Uri, done: (Boolean) -> Unit) {
        val app = context.applicationContext
        worker.execute {
            val success = runCatching {
                val bytes = ByteArrayOutputStream()
                app.contentResolver.openInputStream(uri)?.use { input ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = input.read(buffer); if (count < 0) break
                        require(bytes.size() + count <= 20 * 1024 * 1024)
                        bytes.write(buffer, 0, count)
                    }
                } ?: error("Image unavailable")
                val data = bytes.toByteArray()
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
                require(bounds.outWidth > 0 && bounds.outHeight > 0 && bounds.outWidth.toLong() * bounds.outHeight <= 120_000_000L)
                require(bounds.outMimeType in listOf("image/png", "image/jpeg", "image/webp"))
                var sample = 1
                while (max(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
                val bitmap = BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample })
                    ?: error("Image decode failed")
                val palette = samplePalette(bitmap)
                val atomic = android.util.AtomicFile(file(app))
                val output = atomic.startWrite()
                try {
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                    atomic.finishWrite(output)
                } catch (error: Exception) { atomic.failWrite(output); throw error }
                finally { bitmap.recycle() }
                app.getSharedPreferences("offline_keyboard", 0).edit().putString("glass_scene", "photo")
                    .putString("key_style", "glass").putInt("background_color", palette[0])
                    .putInt("key_color", palette[1]).putInt("accent_color", palette[2])
                    .putLong("wallpaper_revision", System.currentTimeMillis()).apply()
                true
            }.getOrDefault(false)
            main.post { done(success) }
        }
    }
    fun remove(context: Context, done: () -> Unit) {
        val app = context.applicationContext
        worker.execute {
            android.util.AtomicFile(file(app)).delete()
            app.getSharedPreferences("offline_keyboard", 0).edit().putString("glass_scene", "aurora")
                .remove("background_color").remove("key_color").remove("accent_color")
                .putLong("wallpaper_revision", System.currentTimeMillis()).apply()
            synchronized(cache) { cache.clear() }
            main.post(done)
        }
    }
    fun samplePalette(bitmap: Bitmap): IntArray {
        var red = 0L; var green = 0L; var blue = 0L
        repeat(5) { row -> repeat(7) { col ->
            val x = (bitmap.width * (col + .5f) / 7).toInt().coerceIn(0, bitmap.width - 1)
            val y = (bitmap.height * (.45f + row * .1f)).toInt().coerceIn(0, bitmap.height - 1)
            val color = bitmap.getPixel(x, y)
            red += Color.red(color); green += Color.green(color); blue += Color.blue(color)
        } }
        val source = Color.rgb((red / 35).toInt(), (green / 35).toInt(), (blue / 35).toInt())
        val light = KeyboardAppearance.ink(source) == Color.BLACK
        return intArrayOf(
            KeyboardAppearance.mix(source, if (light) Color.WHITE else 0xff0d0f1d.toInt(), if (light) .52f else .69f),
            KeyboardAppearance.mix(source, if (light) 0xfff9f8ff.toInt() else 0xff1d1e30.toInt(), .60f),
            KeyboardAppearance.mix(source, if (light) 0xffefebfa.toInt() else 0xff282545.toInt(), if (light) .24f else .53f))
    }
    /** UI calls this only when a theme changes; returned bitmaps are immutable shared snapshots. */
    fun bitmap(context: Context, blur: Int, ready: () -> Unit): Bitmap? {
        val prefs = context.getSharedPreferences("offline_keyboard", 0)
        val revision = prefs.getLong("wallpaper_revision", 0)
        val scene = prefs.getString("glass_scene", "aurora") ?: "aurora"
        val key = "$scene:$revision:${blur.coerceIn(0, 24)}"
        synchronized(cache) {
            if (cache.containsKey(key)) return cache[key]
            if (loading == key) { callbacks.add(ready); return null }
            loading = key; callbacks.clear(); callbacks.add(ready)
            val request = ++generation
            val app = context.applicationContext
            worker.execute {
                if (request != generation) return@execute
                val result = runCatching {
                    val source = if (scene == "photo") BitmapFactory.decodeFile(file(app).path) ?: return@runCatching null
                        else presetBitmap(scene)
                    if (blur <= 0) source else {
                        val size = max(source.width, source.height)
                        val scaled = Bitmap.createScaledBitmap(source, max(1, source.width * 180 / size), max(1, source.height * 180 / size), true)
                        val small = scaled.copy(Bitmap.Config.ARGB_8888, true) ?: error("Image unavailable")
                        if (scaled !== source) scaled.recycle()
                        source.recycle()
                        soften(small, (blur / 2).coerceIn(1, 12))
                        small
                    }
                }.getOrNull()
                main.post {
                    val listeners: List<() -> Unit>
                    synchronized(cache) {
                        if (request != generation) return@post
                        cache[key] = result
                        while (cache.size > 4) cache.remove(cache.keys.first())
                        loading = ""; listeners = callbacks.toList(); callbacks.clear()
                    }
                    listeners.forEach { it() }
                }
            }
        }
        return null
    }
    private fun presetBitmap(scene: String): Bitmap {
        val bitmap = Bitmap.createBitmap(360, 220, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val p = GlassScenes.palette(scene)
        paint.shader = android.graphics.LinearGradient(0f, 0f, 360f, 220f, p.colors, null, android.graphics.Shader.TileMode.CLAMP)
        canvas.drawPaint(paint)
        listOf(floatArrayOf(22f, 8f, 216f), floatArrayOf(360f, 220f, 288f)).forEachIndexed { index, point ->
            val color = p.glow[index]
            val glow = Color.argb(166, Color.red(color), Color.green(color), Color.blue(color))
            paint.shader = android.graphics.RadialGradient(point[0], point[1], point[2], glow, Color.TRANSPARENT, android.graphics.Shader.TileMode.CLAMP)
            canvas.drawPaint(paint)
        }
        val path = android.graphics.Path().apply {
            moveTo(-36f, 128f); cubicTo(65f, 136f, 108f, 66f, 209f, 92f)
            cubicTo(288f, 123f, 360f, 70f, 396f, 55f); lineTo(396f, 176f)
            cubicTo(216f, 110f, 144f, 198f, -36f, 209f); close()
        }
        val tint = p.glow[2]
        paint.shader = android.graphics.LinearGradient(0f, 0f, 360f, 220f,
            intArrayOf(Color.TRANSPARENT, Color.argb(90, Color.red(tint), Color.green(tint), Color.blue(tint)), Color.TRANSPARENT),
            null, android.graphics.Shader.TileMode.CLAMP)
        canvas.drawPath(path, paint)
        return bitmap
    }
    private fun soften(bitmap: Bitmap, radius: Int) {
        val w = bitmap.width; val h = bitmap.height
        val input = IntArray(w * h); val output = IntArray(w * h)
        bitmap.getPixels(input, 0, w, 0, 0, w, h)
        repeat(2) {
            for (y in 0 until h) for (x in 0 until w) {
                var r = 0; var g = 0; var b = 0; var count = 0
                for (dx in -radius..radius) {
                    val c = input[y * w + (x + dx).coerceIn(0, w - 1)]
                    r += Color.red(c); g += Color.green(c); b += Color.blue(c); count++
                }
                output[y * w + x] = Color.rgb(r / count, g / count, b / count)
            }
            for (y in 0 until h) for (x in 0 until w) {
                var r = 0; var g = 0; var b = 0; var count = 0
                for (dy in -radius..radius) {
                    val c = output[(y + dy).coerceIn(0, h - 1) * w + x]
                    r += Color.red(c); g += Color.green(c); b += Color.blue(c); count++
                }
                input[y * w + x] = Color.rgb(r / count, g / count, b / count)
            }
        }
        bitmap.setPixels(input, 0, w, 0, 0, w, h)
    }
}
