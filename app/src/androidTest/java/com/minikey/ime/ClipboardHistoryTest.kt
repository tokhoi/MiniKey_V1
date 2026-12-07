package com.minikey.ime

import android.content.ClipData
import android.content.Context
import android.os.PersistableBundle
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class ClipboardHistoryTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun isolated(body: (ClipboardStore, () -> Unit) -> Unit) {
        var now = 10_000_000L
        val store = ClipboardStore(context, "history_test_fixture", "history_test_fixture_key") { now }
        store.clear()
        try { body(store) { now += ClipboardStore.RETENTION_MS } } finally { store.clear() }
    }
    @Test fun recentExpiresAtTwoHoursButPinsSurvive() = isolated { store, expire ->
        assertTrue(store.capture("recent", 10_000_000L))
        store.save("pinned")
        expire()
        assertEquals(listOf("pinned"), store.items())
        assertFalse(store.capture("old system clipboard", 10_000_000L))
    }
    @Test fun deletedCurrentClipDoesNotReturnWithoutANewCopy() = isolated { store, _ ->
        assertTrue(store.capture("one", 10_000_000L))
        val id = store.entries().single().id
        store.remove(id)
        assertFalse(store.capture("one", 10_000_000L))
        assertTrue(store.items().isEmpty())
        assertTrue(store.capture("different", 10_000_000L))
        assertEquals(listOf("different"), store.items())
    }
    @Test fun captureDeduplicatesCapsAndSeparatesPinned() = isolated { store, _ ->
        repeat(70) { store.capture("recent-$it", 10_000_000L) }
        assertEquals(60, store.entries().size)
        store.capture("recent-69", 10_000_000L)
        assertEquals(60, store.entries().size)
        store.save("manual")
        store.clearRecent()
        assertEquals(listOf("manual"), store.items())
        store.clearPinned()
        assertTrue(store.items().isEmpty())
    }
    @Test fun sensitiveAndNonTextClipboardAreNotCaptured() {
        val normal = ClipData.newPlainText("test", "example")
        assertTrue(ClipboardMonitor.allowed(normal))
        normal.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
        assertFalse(ClipboardMonitor.allowed(normal))
        assertFalse(ClipboardMonitor.allowed(ClipData.newRawUri("uri", android.net.Uri.parse("content://fixture/image"))))
        assertFalse(ClipboardMonitor.allowed(ClipData.newPlainText("test", "a".repeat(2001))))
    }
    @Test fun migrationKeepsOldManualEntriesPinned() {
        val name = "history_migration_fixture"
        val alias = "history_migration_fixture_key"
        val store = ClipboardStore(context, name, alias)
        store.clear()
        try {
            val keys = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, keys.getKey(alias, null))
            val encrypted = cipher.doFinal(org.json.JSONArray(listOf("old one", "old two")).toString().toByteArray(Charsets.UTF_8))
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().putString("data",
                android.util.Base64.encodeToString(cipher.iv, android.util.Base64.NO_WRAP) + ":" +
                android.util.Base64.encodeToString(encrypted, android.util.Base64.NO_WRAP)).commit()
            assertEquals(listOf("old one", "old two"), store.items())
            assertTrue(store.entries().all { it.pinned })
        } finally { store.clear() }
    }
    @Test fun googleIconsAndTransparentLensAreAvailable() {
        val paint = android.graphics.Paint().apply { typeface = MaterialIcons.typeface(context) }
        for (name in listOf("content_copy", "more_horiz", "mood", "language", "backspace", "settings", "check", "delete")) {
            assertTrue("Missing Material Symbol: $name", paint.hasGlyph(MaterialIcons.glyph(name)))
        }
        val lens = KeySurfaceDrawable(android.graphics.Color.GRAY, android.graphics.Color.CYAN, "glass", 1f, .24f)
        val bitmap = android.graphics.Bitmap.createBitmap(120, 100, android.graphics.Bitmap.Config.ARGB_8888)
        lens.setBounds(0, 0, 120, 100); lens.draw(android.graphics.Canvas(bitmap))
        assertTrue(android.graphics.Color.alpha(bitmap.getPixel(60, 50)) in 1..220)
        bitmap.recycle()
    }
    @Test fun clipboardCardActionsUseStableIdsAndRenderSafeFixture() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = androidx.test.uiautomator.UiDevice.getInstance(instrumentation)
        device.wakeUp()
        val activity = instrumentation.startActivitySync(android.content.Intent(context, SettingsActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) as SettingsActivity
        val commands = mutableListOf<String>()
        lateinit var keyboard: KeyboardUi
        try {
            instrumentation.runOnMainSync {
                activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val column = android.widget.LinearLayout(activity).apply {
                    orientation = android.widget.LinearLayout.VERTICAL; setBackgroundColor(0xff18171e.toInt())
                }
                column.addView(android.widget.TextView(activity).apply {
                    text = "MiniKey • Clipboard • dữ liệu mẫu"; textSize = 18f; setTextColor(android.graphics.Color.WHITE)
                    setPadding(20, 20, 20, 20)
                })
                column.addView(android.view.View(activity), android.widget.LinearLayout.LayoutParams(-1, 0, 1f))
                keyboard = KeyboardUi(activity, { commands.add(it) }, {}, {})
                keyboard.render(emptyList(), ShiftState.LOWER, false)
                val time = System.currentTimeMillis()
                keyboard.clipboard(listOf(
                    ClipboardEntry("fixture-one", "Chào bạn! Đây là một đoạn Copy mẫu.", time, false),
                    ClipboardEntry("fixture-two", "MiniKey • Nhấn thẻ để dán, ghim để giữ lâu hơn.", time, false)),
                    false, true, false, false)
                column.addView(keyboard)
                activity.setContentView(column)
                (activity.getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                    .hideSoftInputFromWindow(column.windowToken, 0)
            }
            instrumentation.waitForIdleSync()
            assertTrue("Clipboard fixture must finish laying out before card actions",
                device.wait(androidx.test.uiautomator.Until.hasObject(
                    androidx.test.uiautomator.By.text("Chào bạn! Đây là một đoạn Copy mẫu.")), 3_000))
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                fun views(view: android.view.View): List<android.view.View> = listOf(view) +
                    if (view is android.view.ViewGroup) (0 until view.childCount).flatMap { views(view.getChildAt(it)) } else emptyList()
                val all = views(keyboard).filterIsInstance<android.widget.TextView>()
                all.first { it.text.toString() == "Ghim" }.performClick()
                all.first { it.text.toString() == "Chào bạn! Đây là một đoạn Copy mẫu." }.performClick()
                assertEquals(listOf("CLIP_PIN:fixture-one", "CLIP_ITEM:fixture-one"), commands)
            }
            assertEquals(context.packageName, device.currentPackageName)
            assertTrue(device.takeScreenshot(java.io.File(context.externalCacheDir, "clipboard-panel-fixture.png")))
        } finally { instrumentation.runOnMainSync { runCatching { keyboard.stop() }; activity.finish() } }
    }
    @Test fun previewKeyboardStaysVisibleWhileSettingsScroll() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val activity = instrumentation.startActivitySync(android.content.Intent(context, AppearanceActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) as AppearanceActivity
        instrumentation.waitForIdleSync()
        try {
            instrumentation.runOnMainSync {
                fun views(view: android.view.View): List<android.view.View> = listOf(view) +
                    if (view is android.view.ViewGroup) (0 until view.childCount).flatMap { views(view.getChildAt(it)) } else emptyList()
                val all = views(activity.window.decorView)
                val keyboard = all.filterIsInstance<KeyboardUi>().single()
                val field = all.filterIsInstance<PreviewEditText>().single()
                val row = (0 until keyboard.childCount).map { keyboard.getChildAt(it) }.filterIsInstance<android.widget.LinearLayout>()
                    .first { group -> (0 until group.childCount).any { (group.getChildAt(it) as? android.widget.TextView)?.text.toString().equals("a", true) } }
                val letter = (0 until row.childCount).map { row.getChildAt(it) }.filterIsInstance<android.widget.TextView>().single { it.text.toString().equals("a", ignoreCase = true) }
                val expected = letter.text.toString()
                letter.performClick()
                assertEquals(expected, field.text.toString())
                val top = keyboard.top
                all.filterIsInstance<android.widget.ScrollView>().single().scrollTo(0, 300)
                assertEquals(top, keyboard.top)
                assertTrue(keyboard.visibility == android.view.View.VISIBLE)
            }
        } finally { instrumentation.runOnMainSync { activity.finish() } }
    }
}
