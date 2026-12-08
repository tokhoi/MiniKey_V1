package com.minikey.ime

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.*

class PreviewEditText(context: Context) : EditText(context) {
    var selectionChanged: (() -> Unit)? = null
    override fun onSelectionChanged(start: Int, end: Int) { super.onSelectionChanged(start, end); selectionChanged?.invoke() }
}

/** Same KeyboardUi is pinned in this screen; no overlay permission or default-IME change. */
class AppearanceActivity : Activity(), SharedPreferences.OnSharedPreferenceChangeListener {
    private val prefs by lazy { getSharedPreferences("offline_keyboard", 0) }
    private lateinit var keyboard: KeyboardUi
    private lateinit var trial: PreviewEditText
    private lateinit var controlsHost: ScrollView
    private var target: EditText? = null
    private var connection: InputConnection? = null
    private val editor = EditorAdapter { connection }
    private val words by lazy { LearnedWords.get(this) }
    private var wordsActive = true
    private fun updateSuggestions() {
        if (!wordsActive) return
        val enabled = mode == KeyboardMode.ABC && editor.learningAllowed && prefs.getBoolean("suggestions", true)
        val prefix = editor.currentWord
        val candidates = if (enabled) words.suggest(prefix) else emptyList()
        keyboard.suggestions(candidates.map { value ->
            if (prefix.firstOrNull()?.isUpperCase() == true || (prefix.isEmpty() && shift != ShiftState.LOWER))
                value.replaceFirstChar { it.uppercaseChar() } else value
        })
    }
    private fun learnCurrent() {
        if (editor.learningAllowed && prefs.getBoolean("suggestions", true)) {
            val word = editor.currentWord
            if (word.isNotEmpty()) words.learn(word) { updateSuggestions() }
        }
    }
    private var mode = KeyboardMode.ABC
    private var shift = ShiftState.LOWER
    private var lastShift = 0L
    private var manualShift = false
    private fun autoShift() {
        if (!manualShift && shift != ShiftState.LOCKED) {
            shift = if (editor.shouldCapitalize(prefs.getBoolean("auto_capitalize", true))) ShiftState.ONCE else ShiftState.LOWER
        }
    }
    private val history by lazy { ClipboardStore.production(this) }
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var clips = emptyList<ClipboardEntry>()
    private var pinned = false
    private var alive = true
    private var busy = false
    private val expiryHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val expire = object : Runnable {
        override fun run() { if (mode == KeyboardMode.CLIPBOARD) loadHistory(); if (alive) expiryHandler.postDelayed(this, 60_000) }
    }
    private fun loadHistory(block: () -> Unit = {}) {
        busy = true
        worker.execute {
            val items = try { block(); history.entries() } catch (_: Exception) { emptyList() }
            runOnUiThread { if (alive) { clips = items; busy = false; if (mode == KeyboardMode.CLIPBOARD) renderKeyboard() } }
        }
    }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val dark = prefs.getBoolean("dark", true)
        val ink = if (dark) Color.WHITE else Color.BLACK
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(if (dark) 0xff121317.toInt() else 0xfff6f7fa.toInt()) }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; isBaselineAligned = false }
        header.addView(MaterialIconView(this, "arrow_back").apply {
            text = "Quay lại"; contentDescription = "Quay lại"; setTextColor(ink); isClickable = true
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(48), dp(44)))
        header.addView(TextView(this).apply { text = "Chỉnh giao diện • bàn phím luôn mở"; textSize = 16f; setTextColor(ink) }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(MaterialIconView(this, "keyboard").apply {
            text = "ABC / Số"; contentDescription = "Đổi xem trước chữ hoặc số"; setTextColor(ink); isClickable = true; isFocusable = false
            setOnClickListener { editor.finish(); mode = if (mode == KeyboardMode.NUMPAD) KeyboardMode.ABC else KeyboardMode.NUMPAD; renderKeyboard() }
        }, LinearLayout.LayoutParams(dp(48), dp(44)))
        root.addView(header)
        trial = PreviewEditText(this).apply {
            hint = "Gõ thử giao diện ở đây"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            showSoftInputOnFocus = false; isSaveEnabled = false; setTextColor(ink); setHintTextColor(Color.GRAY); textSize = 17f
        }
        root.addView(trial, LinearLayout.LayoutParams(-1, dp(48)))
        controlsHost = ScrollView(this).apply { addView(AppearanceControls(this@AppearanceActivity) {}) }
        root.addView(controlsHost, LinearLayout.LayoutParams(-1, 0, 1f))
        keyboard = KeyboardUi(this, ::key, editor::move) {}
        root.addView(keyboard, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
        root.viewTreeObserver.addOnGlobalFocusChangeListener { _, next -> if (next is EditText) focusEditor(next) }
        trial.selectionChanged = {
            if (target === trial) {
                editor.selection(trial.selectionStart, trial.selectionEnd,
                    BaseInputConnection.getComposingSpanStart(trial.text), BaseInputConnection.getComposingSpanEnd(trial.text))
                val previousShift = shift; autoShift()
                if (shift != previousShift) renderKeyboard()
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(this)
        trial.requestFocus(); focusEditor(trial); renderKeyboard()
        words.refresh { updateSuggestions() }
        trial.post { (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(trial.windowToken, 0) }
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == GlassWallpaper.PICK_IMAGE && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            Toast.makeText(this, "Đang chuẩn bị ảnh nền…", Toast.LENGTH_SHORT).show()
            GlassWallpaper.import(this, uri) { success ->
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(this, if (success) "Đã áp dụng ảnh và phối màu." else "Chưa mở được ảnh. Dùng PNG/JPG/WebP dưới 20 MB.", Toast.LENGTH_LONG).show()
                    if (success) { controlsHost.removeAllViews(); controlsHost.addView(AppearanceControls(this) {}) }
                    renderKeyboard()
                }
            }
        }
    }
    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()
    private fun focusEditor(field: EditText) {
        if (target === field) return
        editor.finish(); target = field; field.showSoftInputOnFocus = false
        val info = EditorInfo(); connection = field.onCreateInputConnection(info)
        info.initialSelStart = field.selectionStart; info.initialSelEnd = field.selectionEnd; editor.start(info)
        manualShift = false
    }
    private fun renderKeyboard() {
        autoShift()
        if (::keyboard.isInitialized) {
            keyboard.render(KeyboardLayout.rows(mode, editor.policy, shift, prefs.getBoolean("telex", true), prefs.getBoolean("number_row", false)),
                shift, editor.policy.sensitive, prefs.getBoolean("telex", true))
            updateSuggestions()
            if (mode == KeyboardMode.EXTEND) keyboard.quickActions()
            if (mode == KeyboardMode.EMOJI) keyboard.emoji()
            if (mode == KeyboardMode.CLIPBOARD) keyboard.clipboard(clips, pinned, prefs.getBoolean("auto_clipboard", true), false, busy)
        }
    }
    private fun key(value: String) {
        if (value.startsWith("CLIP_") && mode != KeyboardMode.CLIPBOARD) return
        if (value != "SHIFT") lastShift = 0
        val now = keyboard.lastActionTime
        if (value.startsWith("SUGGEST:")) {
            val word = value.substringAfter(":")
            if (mode == KeyboardMode.ABC && prefs.getBoolean("suggestions", true) && editor.acceptSuggestion(word))
                words.learn(word) { updateSuggestions() }
            renderKeyboard()
            return
        }
        when (value) {
            "TOOLS" -> { editor.finish(); mode = if (mode == KeyboardMode.EXTEND) KeyboardMode.ABC else KeyboardMode.EXTEND; renderKeyboard() }
            "CUSTOMIZE", "SETTINGS" -> { mode = KeyboardMode.ABC; renderKeyboard() }
            "HIDE" -> finish()
            "ABC" -> { editor.finish(); mode = KeyboardMode.ABC; renderKeyboard() }
            "CLIPBOARD" -> { editor.finish(); mode = KeyboardMode.CLIPBOARD; loadHistory(); renderKeyboard() }
            "EMOJI" -> { editor.finish(); mode = KeyboardMode.EMOJI; renderKeyboard() }
            "MODE" -> { editor.finish(); mode = if (mode == KeyboardMode.ABC) KeyboardMode.NUMBERS else KeyboardMode.ABC; renderKeyboard() }
            "PASSWORD_SYMBOLS" -> { mode = KeyboardMode.NUMBERS; renderKeyboard() }
            "SYMBOLS" -> { mode = if (mode == KeyboardMode.SYMBOLS) KeyboardMode.NUMBERS else KeyboardMode.SYMBOLS; renderKeyboard() }
            "LANG" -> { editor.finish(); prefs.edit().putBoolean("telex", !prefs.getBoolean("telex", true)).apply() }
            "SHIFT" -> {
                manualShift = true
                val previousShift = shift
                shift = when {
                    shift == ShiftState.LOCKED -> ShiftState.LOWER
                    lastShift != 0L && now - lastShift in 0L..350L -> ShiftState.LOCKED
                    shift == ShiftState.LOWER -> ShiftState.ONCE
                    else -> ShiftState.LOWER
                }; lastShift = now
                if (shift != previousShift) {
                    if (mode == KeyboardMode.ABC) keyboard.updateShift(shift) else renderKeyboard()
                }
            }
            "DELETE" -> {
                val depth = keyboard.deleteRepeatDepth
                val previousShift = shift
                editor.delete(depth)
                manualShift = false
                if (depth == 0) {
                    autoShift()
                    if (shift != previousShift) { if (mode == KeyboardMode.ABC) keyboard.updateShift(shift) else renderKeyboard() }
                }
            }
            "SPACE" -> {
                learnCurrent()
                val previousShift = shift
                editor.space(now, prefs.getBoolean("double_space", true), prefs.getBoolean("late_accents", true)); manualShift = false
                if (mode == KeyboardMode.NUMBERS || mode == KeyboardMode.SYMBOLS) { mode = KeyboardMode.ABC; renderKeyboard() }
                else { autoShift(); if (shift != previousShift) keyboard.updateShift(shift) }
            }
            "ENTER" -> { learnCurrent(); val previousShift = shift; editor.enter(); manualShift = false; autoShift(); if (shift != previousShift) { if (mode == KeyboardMode.ABC) keyboard.updateShift(shift) else renderKeyboard() } }
            "MOVE_LEFT" -> editor.move(-1)
            "MOVE_RIGHT" -> editor.move(1)
            "COPY", "CUT", "PASTE", "SELECT_ALL" -> {
                editor.finish()
                connection?.performContextMenuAction(when(value) { "COPY" -> android.R.id.copy; "CUT" -> android.R.id.cut; "PASTE" -> android.R.id.paste; else -> android.R.id.selectAll })
            }
            "CLIP_RECENT" -> { pinned = false; renderKeyboard() }
            "CLIP_PINNED" -> { pinned = true; renderKeyboard() }
            "CLIP_CLEAR_RECENT" -> loadHistory { history.clearRecent() }
            "CLIP_CLEAR_PINNED" -> loadHistory { history.clearPinned() }
            "CLIP_TOGGLE_AUTO" -> prefs.edit().putBoolean("auto_clipboard", !prefs.getBoolean("auto_clipboard", true)).apply()
            else -> if (value.startsWith("CLIP_")) {
                val id = value.substringAfter(":")
                when {
                    value.startsWith("CLIP_DELETE:") -> loadHistory { history.remove(id) }
                    value.startsWith("CLIP_PIN:") -> loadHistory { history.togglePin(id) }
                    value.startsWith("CLIP_ITEM:") -> clips.firstOrNull { it.id == id }?.let {
                        if (it.pinned || System.currentTimeMillis() - it.copiedAt in 0 until ClipboardStore.RETENTION_MS) editor.literal(it.text)
                        mode = KeyboardMode.ABC; renderKeyboard()
                    }
                }
            } else {
                if (value.length == 1 && value[0].isLetter()) {
                    editor.letter(value[0], prefs.getBoolean("telex", true), prefs.getBoolean("late_accents", true))
                    val previousShift = shift
                    manualShift = false
                    if (shift == ShiftState.ONCE) shift = ShiftState.LOWER
                    autoShift()
                    if (shift != previousShift) { if (mode == KeyboardMode.ABC) keyboard.updateShift(shift) else renderKeyboard() }
                } else editor.literal(value)
            }
        }
        updateSuggestions()
    }
    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) { renderKeyboard() }
    override fun onConfigurationChanged(config: Configuration) { super.onConfigurationChanged(config); renderKeyboard() }
    override fun onResume() { super.onResume(); keyboard.setTiltActive(true); expiryHandler.postDelayed(expire, 60_000) }
    override fun onPause() { keyboard.setTiltActive(false); expiryHandler.removeCallbacks(expire); super.onPause() }
    override fun onDestroy() { wordsActive = false; expiryHandler.removeCallbacksAndMessages(null); alive = false; worker.shutdown(); keyboard.setTiltActive(false); keyboard.stop(); editor.finish(); prefs.unregisterOnSharedPreferenceChangeListener(this); super.onDestroy() }
}
