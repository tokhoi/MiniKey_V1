package com.minikey.ime

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager

class AndroidImeService : InputMethodService(), SharedPreferences.OnSharedPreferenceChangeListener {
    private val editor = EditorAdapter { currentInputConnection }
    private val words by lazy { LearnedWords.get(this) }
    private var wordsActive = true
    private fun updateSuggestions() {
        if (!wordsActive) return
        val enabled = mode == KeyboardMode.ABC && editor.learningAllowed && prefs.getBoolean("suggestions", true)
        val prefix = editor.currentWord
        val candidates = if (enabled) words.suggest(prefix) else emptyList()
        keyboard?.suggestions(candidates.map { value ->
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
    private lateinit var prefs: SharedPreferences
    private var keyboard: KeyboardUi? = null
    private var mode = KeyboardMode.ABC
    private var shift = ShiftState.LOWER
    private var lastShift = 0L
    private var manualShift = false
    private var telex = true
    private var numberRow = false
    private var autoCapitalize = true
    private var lateAccents = true
    private var doubleSpace = true
    private var zaloNewline = true
    private fun refreshPrefs() {
        telex = prefs.getBoolean("telex", true)
        numberRow = prefs.getBoolean("number_row", false)
        autoCapitalize = prefs.getBoolean("auto_capitalize", true)
        lateAccents = prefs.getBoolean("late_accents", true)
        doubleSpace = prefs.getBoolean("double_space", true)
        zaloNewline = prefs.getBoolean("zalo_newline", true)
    }
    private fun autoShift() {
        if (!manualShift && shift != ShiftState.LOCKED) {
            shift = if (editor.shouldCapitalize(autoCapitalize)) ShiftState.ONCE else ShiftState.LOWER
        }
    }
    /** Fast in-place shift sync without destroying keyboard views or interrupting multi-touch. */
    private fun syncShift(previousShift: ShiftState = shift) {
        autoShift()
        if (shift != previousShift) {
            if (mode == KeyboardMode.ABC) keyboard?.updateShift(shift)
            else render()
        }
    }
    private val clipboardStore by lazy { ClipboardStore.production(this) }
    private lateinit var clipboardMonitor: ClipboardMonitor
    private var clips = emptyList<ClipboardEntry>()
    private var pinnedTab = false
    private var clipboardBusy = true
    private fun message(text: String) { android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show() }

    private var blurListener: java.util.function.Consumer<Boolean>? = null
    override fun onCreate() {
        setTheme(R.style.MiniKeyImeTheme)
        super.onCreate()
        prefs = getSharedPreferences("offline_keyboard", MODE_PRIVATE)
        prefs.registerOnSharedPreferenceChangeListener(this)
        refreshPrefs()
        if (Build.VERSION.SDK_INT >= 31) {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            blurListener = java.util.function.Consumer { applyWindowGlassEffect() }
            wm.addCrossWindowBlurEnabledListener(mainExecutor, blurListener!!)
        }
        words.refresh { updateSuggestions() }
        clipboardMonitor = ClipboardMonitor(this, clipboardStore, { isInputViewShown && editor.policy.sensitive },
            { items -> clips = items; clipboardBusy = false; if (mode == KeyboardMode.CLIPBOARD) render() },
            { clipboardBusy = false; if (mode == KeyboardMode.CLIPBOARD) message("Không mở được bộ nhớ Clipboard.") })
        clipboardMonitor.start()
    }
    private fun applyWindowGlassEffect() {
        val appearance = KeyboardAppearance.from(prefs)
        val dark = prefs.getBoolean("dark", true)
        var blurActive = false
        window?.window?.let { win ->
            win.setFormat(android.graphics.PixelFormat.TRANSLUCENT)
            win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            // Keep Android's regular IME size, touch region and editor insets.
            // Transparency exposes only what the host app actually draws behind that region.
            @Suppress("DEPRECATION")
            win.navigationBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= 29) {
                win.isNavigationBarContrastEnforced = false
            }
            if (Build.VERSION.SDK_INT >= 30) {
                win.setDecorFitsSystemWindows(false)
                win.insetsController?.setSystemBarsAppearance(
                    if (dark) 0 else WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                )
            }
            if (Build.VERSION.SDK_INT >= 31) {
                runCatching {
                    val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                    val canBlur = wm?.isCrossWindowBlurEnabled == true
                    if (appearance.style == "glass" && canBlur) {
                        win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                        win.setBackgroundBlurRadius((appearance.blur * resources.displayMetrics.density).toInt())
                        blurActive = true
                    } else {
                        win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                        win.setBackgroundBlurRadius(0)
                    }
                }
            } else {
                win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            }
        }
        keyboard?.setWindowBlurActive(blurActive)
    }

    override fun onCreateInputView(): View {
        keyboard?.stop()
        return KeyboardUi(this, ::key, editor::move, ::picker).also {
            keyboard = it
            applyWindowGlassEffect()
            render()
            it.post {
                var container = it.parent as? View
                val decor = window?.window?.decorView
                while (container != null && container !== decor) {
                    container.background = null
                    container = container.parent as? View
                }
                applyWindowGlassEffect()
            }
        }
    }
    override fun onEvaluateFullscreenMode() = false
    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        refreshPrefs()
        editor.start(attribute, zaloNewline)
        mode = if (editor.policy.numeric) KeyboardMode.NUMPAD else KeyboardMode.ABC
        shift = ShiftState.LOWER
        manualShift = false
        lastShift = 0
        if (!editor.policy.sensitive) clipboardMonitor.captureCurrent()
        render()
    }
    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        applyWindowGlassEffect()
        render()
        keyboard?.setTiltActive(true)
    }
    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        editor.selection(newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        syncShift(); updateSuggestions()
    }
    override fun onFinishInputView(finishingInput: Boolean) {
        keyboard?.setTiltActive(false); keyboard?.stop(); editor.finish()
        super.onFinishInputView(finishingInput)
    }
    override fun onFinishInput() {
        keyboard?.setTiltActive(false); keyboard?.stop(); editor.abandon()
        super.onFinishInput()
    }
    override fun onDestroy() {
        wordsActive = false
        if (Build.VERSION.SDK_INT >= 31) blurListener?.let {
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeCrossWindowBlurEnabledListener(it)
        }
        blurListener = null
        clipboardMonitor.stop(); keyboard?.setTiltActive(false); keyboard?.stop(); prefs.unregisterOnSharedPreferenceChangeListener(this)
        super.onDestroy()
    }
    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        refreshPrefs()
        if (key == "telex") editor.finish()
        if (key == "zalo_newline") {
            editor.finish()
            editor.start(currentInputEditorInfo, zaloNewline)
        }
        if (key == "auto_clipboard") {
            clipboardMonitor.captureCurrent(); clipboardMonitor.refresh()
        }
        if (key in listOf("auto_capitalize", "late_accents", "double_space")) {
            syncShift()
            return
        }
        applyWindowGlassEffect()
        render()
    }
    private fun picker() {
        editor.finish()
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
    }
    private fun render() {
        autoShift()
        if (mode == KeyboardMode.CLIPBOARD) {
            keyboard?.render(emptyList(), shift, editor.policy.sensitive, telex)
            keyboard?.clipboard(if (editor.policy.sensitive) emptyList() else clips, pinnedTab,
                prefs.getBoolean("auto_clipboard", true), editor.policy.sensitive, clipboardBusy)
        } else if (mode == KeyboardMode.EXTEND) {
            keyboard?.render(emptyList(), shift, editor.policy.sensitive, telex); keyboard?.quickActions()
        } else if (mode == KeyboardMode.EMOJI) {
            keyboard?.render(emptyList(), shift, editor.policy.sensitive, telex); keyboard?.emoji()
        } else keyboard?.render(KeyboardLayout.rows(mode, editor.policy, shift, telex, numberRow), shift, editor.policy.sensitive, telex)
        updateSuggestions()
    }
    private fun clipboardAction(value: String) {
        if (value == "CLIP_TOGGLE_AUTO") {
            prefs.edit().putBoolean("auto_clipboard", !prefs.getBoolean("auto_clipboard", true)).apply(); return
        }
        if (editor.policy.sensitive) return
        when {
            value == "CLIP_RECENT" -> { pinnedTab = false; render() }
            value == "CLIP_PINNED" -> { pinnedTab = true; render() }
            value == "CLIP_CLEAR_RECENT" -> clipboardMonitor.mutate { clipboardStore.clearRecent() }
            value == "CLIP_CLEAR_PINNED" -> clipboardMonitor.mutate { clipboardStore.clearPinned() }
            value.startsWith("CLIP_DELETE:") -> clipboardMonitor.mutate { clipboardStore.remove(value.substringAfter(":")) }
            value.startsWith("CLIP_PIN:") -> clipboardMonitor.mutate { clipboardStore.togglePin(value.substringAfter(":")) }
            value.startsWith("CLIP_ITEM:") -> {
                val item = clips.firstOrNull { it.id == value.substringAfter(":") } ?: return
                if (!item.pinned && System.currentTimeMillis() - item.copiedAt !in 0 until ClipboardStore.RETENTION_MS) {
                    clipboardMonitor.refresh(); return
                }
                editor.literal(item.text); mode = if (editor.policy.numeric) KeyboardMode.NUMPAD else KeyboardMode.ABC; render()
            }
        }
    }
    private fun key(value: String) {
        if (currentInputConnection == null) return
        val eventTime = keyboard?.lastActionTime?.takeIf { it > 0L } ?: SystemClock.uptimeMillis()
        if (value.startsWith("SUGGEST:")) {
            val word = value.substringAfter(":")
            if (mode == KeyboardMode.ABC && prefs.getBoolean("suggestions", true) && editor.acceptSuggestion(word))
                words.learn(word) { updateSuggestions() }
            render()
            return
        }
        if (value != "SHIFT") lastShift = 0
        if (value.startsWith("CLIP_")) {
            if (mode == KeyboardMode.CLIPBOARD) clipboardAction(value)
            return
        }
        when (value) {
            "CLIPBOARD", "PASTE_CODE" -> {
                editor.finish(); mode = KeyboardMode.CLIPBOARD
                if (!editor.policy.sensitive) clipboardMonitor.captureCurrent()
                clipboardMonitor.refresh(); render()
            }
            "TOOLS" -> {
                editor.finish()
                mode = if (mode == KeyboardMode.EXTEND) { if (editor.policy.numeric) KeyboardMode.NUMPAD else KeyboardMode.ABC } else KeyboardMode.EXTEND
                render()
            }
            "CUSTOMIZE" -> {
                editor.finish()
                startActivity(android.content.Intent(this, AppearanceActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            "HIDE" -> requestHideSelf(0)
            "MOVE_LEFT" -> editor.move(-1)
            "MOVE_RIGHT" -> editor.move(1)
            "PASTE" -> { editor.finish(); currentInputConnection?.performContextMenuAction(android.R.id.paste) }
            "COPY", "CUT", "SELECT_ALL" -> if (!editor.policy.sensitive) {
                editor.finish()
                val id = when (value) { "COPY" -> android.R.id.copy; "CUT" -> android.R.id.cut; else -> android.R.id.selectAll }
                currentInputConnection?.performContextMenuAction(id)
            }
            "SETTINGS" -> {
                editor.finish()
                startActivity(android.content.Intent(this, SettingsActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            "SHIFT" -> {
                manualShift = true
                val now = eventTime
                val previousShift = shift
                shift = when {
                    shift == ShiftState.LOCKED -> ShiftState.LOWER
                    lastShift != 0L && now - lastShift in 0L..350L -> ShiftState.LOCKED
                    shift == ShiftState.LOWER -> ShiftState.ONCE
                    else -> ShiftState.LOWER
                }
                lastShift = now
                if (shift != previousShift) {
                    if (mode == KeyboardMode.ABC) keyboard?.updateShift(shift) else render()
                }
            }
            "MODE" -> {
                editor.finish()
                mode = if (mode == KeyboardMode.ABC) { if (editor.policy.password) KeyboardMode.NUMPAD else KeyboardMode.NUMBERS } else KeyboardMode.ABC
                render()
            }
            "PASSWORD_SYMBOLS" -> { editor.finish(); mode = KeyboardMode.NUMBERS; render() }
            "SYMBOLS" -> { editor.finish(); mode = if (mode == KeyboardMode.SYMBOLS) KeyboardMode.NUMBERS else KeyboardMode.SYMBOLS; render() }
            "ABC" -> { editor.finish(); mode = if (editor.policy.numeric) KeyboardMode.NUMPAD else KeyboardMode.ABC; render() }
            "EMOJI" -> { if (!editor.policy.sensitive) { editor.finish(); mode = KeyboardMode.EMOJI; render() } }
            "LANG" -> { editor.finish(); prefs.edit().putBoolean("telex", !telex).apply() }
            "DELETE" -> {
                val depth = keyboard?.deleteRepeatDepth ?: 0
                val previousShift = shift
                editor.delete(depth)
                manualShift = false
                if (depth == 0) syncShift(previousShift)
            }
            "SPACE" -> {
                learnCurrent()
                val previousShift = shift
                editor.space(eventTime, doubleSpace, lateAccents); manualShift = false
                if (mode == KeyboardMode.NUMBERS || mode == KeyboardMode.SYMBOLS) { mode = KeyboardMode.ABC; render() }
                else syncShift(previousShift)
            }
            "ENTER" -> { learnCurrent(); val previousShift = shift; editor.enter(); manualShift = false; syncShift(previousShift) }
            else -> {
                if (value.length == 1 && value[0].isLetter()) {
                    editor.letter(value[0], telex, lateAccents)
                    val previousShift = shift
                    manualShift = false
                    if (shift == ShiftState.ONCE) shift = ShiftState.LOWER
                    syncShift(previousShift)
                } else {
                    val previousShift = shift
                    editor.literal(value)
                    manualShift = false
                    syncShift(previousShift)
                }
            }
        }
        updateSuggestions()
    }
}
