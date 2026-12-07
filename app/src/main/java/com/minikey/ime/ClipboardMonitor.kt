package com.minikey.ime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import java.util.concurrent.Executors

/** Only the selected IME observes Copy. No polling of editor text, URI access, logs or network. */
class ClipboardMonitor(private val context: Context, private val store: ClipboardStore,
    private val privateEditor: () -> Boolean, private val changed: (List<ClipboardEntry>) -> Unit,
    private val failed: () -> Unit) {
    private val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private val prefs = context.getSharedPreferences("offline_keyboard", Context.MODE_PRIVATE)
    private val worker = Executors.newSingleThreadExecutor { task -> Thread(task, "MiniKey-clipboard") }
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var alive = true
    private var generation = 0
    private val listener = ClipboardManager.OnPrimaryClipChangedListener { captureCurrent() }
    private val expire = object : Runnable {
        override fun run() { refresh(); if (alive) main.postDelayed(this, 60_000) }
    }
    fun start() {
        manager.addPrimaryClipChangedListener(listener)
        captureCurrent(); refresh(); main.postDelayed(expire, 60_000)
    }
    private fun isSelected(): Boolean {
        val selected = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
        return selected.substringBefore('/') == context.packageName
    }
    fun captureCurrent() {
        if (!alive || !prefs.getBoolean("auto_clipboard", true) || privateEditor() || !isSelected()) return
        if ((context.getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager).isDeviceLocked) return
        try {
            val description = manager.primaryClipDescription ?: return
            if (description.extras?.getBoolean("android.content.extra.IS_SENSITIVE", false) == true) return
            val clip = manager.primaryClip ?: return
            if (!allowed(clip)) return
            val text = clip.getItemAt(0).text?.toString() ?: return
            val copiedAt = clip.description.timestamp
            mutate { store.capture(text, copiedAt) }
        } catch (_: RuntimeException) { /* Restricted ROM/foreground state: retain existing history. */ }
    }
    fun refresh() = mutate {}
    fun mutate(block: () -> Unit) {
        if (!alive) return
        val request = ++generation
        worker.execute {
            try {
                block()
                val items = store.entries()
                main.post { if (alive && request == generation) changed(items) }
            } catch (_: Exception) {
                main.post { if (alive && request == generation) failed() }
            }
        }
    }
    fun stop() {
        alive = false; generation++
        manager.removePrimaryClipChangedListener(listener)
        main.removeCallbacksAndMessages(null); worker.shutdown()
    }
    companion object {
        fun allowed(clip: ClipData): Boolean =
            clip.itemCount > 0 && clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE", false) != true &&
                !clip.getItemAt(0).text.isNullOrBlank() && (clip.getItemAt(0).text?.length ?: 0) <= ClipboardText.MAX_LENGTH
    }
}
