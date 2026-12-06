package com.minikey.ime

import android.content.Context
import android.content.SharedPreferences
import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager

class AndroidImeService : InputMethodService(), SharedPreferences.OnSharedPreferenceChangeListener {
    private val editor = EditorAdapter { currentInputConnection }
    private lateinit var prefs: SharedPreferences
    private var keyboard: KeyboardUi? = null
    private var mode = KeyboardMode.ABC
    private var shift = ShiftState.LOWER
    private var lastShift = 0L
    private var telex = true
    private val clipboardStore by lazy { ClipboardStore(this) }
    private var draft: ClipboardDraft? = null
    private var savedClips = emptyList<String>()
    private val draftHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val expireDraft = Runnable { draft = null; if (mode == KeyboardMode.CLIPBOARD) render() }
    private fun clearDraft() { draftHandler.removeCallbacks(expireDraft); draft = null; savedClips = emptyList() }
    private fun message(text: String) { android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show() }

    override fun onCreate() {
        super.onCreate()
        prefs = getSharedPreferences("offline_keyboard", MODE_PRIVATE)
        prefs.registerOnSharedPreferenceChangeListener(this)
        telex = prefs.getBoolean("telex", true)
    }
    override fun onCreateInputView(): View {
        keyboard?.stop()
        return KeyboardUi(this, ::key, editor::move, ::picker).also { keyboard = it; render() }
    }
    override fun onEvaluateFullscreenMode() = false
    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        clearDraft()
        editor.start(attribute, prefs.getBoolean("zalo_newline", true))
        mode = if (editor.policy.numeric) KeyboardMode.NUMPAD else KeyboardMode.ABC
        shift = ShiftState.LOWER
        lastShift = 0
        telex = prefs.getBoolean("telex", true)
        render()
    }
    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        render()
    }
    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        editor.selection(newSelStart, newSelEnd, candidatesStart, candidatesEnd)
    }
    override fun onFinishInputView(finishingInput: Boolean) {
        clearDraft(); keyboard?.stop(); editor.finish()
        super.onFinishInputView(finishingInput)
    }
    override fun onFinishInput() {
        clearDraft(); keyboard?.stop(); editor.abandon()
        super.onFinishInput()
    }
    override fun onDestroy() {
        clearDraft(); keyboard?.stop(); prefs.unregisterOnSharedPreferenceChangeListener(this)
        super.onDestroy()
    }
    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        if (key == "telex") { editor.finish(); telex = prefs.getBoolean("telex", true) }
        if (key == "zalo_newline") {
            editor.finish()
            editor.start(currentInputEditorInfo, prefs.getBoolean("zalo_newline", true))
        }
        render()
    }
    private fun picker() {
        editor.finish()
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
    }
    private fun render() {
        if (mode == KeyboardMode.CLIPBOARD) {
            keyboard?.render(emptyList(), shift, editor.policy.sensitive)
            savedClips = if (editor.policy.sensitive) emptyList() else try { clipboardStore.items() }
                catch (_: Exception) { message("Không mở được bộ nhớ. Có thể xóa bộ nhớ trong Cài đặt."); emptyList() }
            keyboard?.clipboard(draft, savedClips, editor.policy.sensitive, if (editor.policy.numeric) "123" else "ABC")
        } else keyboard?.render(KeyboardLayout.rows(mode, editor.policy, shift, telex), shift, editor.policy.sensitive)
    }
    private fun readClipboard() {
        draft = null
        try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            val clip = clipboard.primaryClip
            val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).text?.toString() else null
            when {
                text.isNullOrBlank() -> message("Clipboard không có văn bản.")
                text.length > ClipboardText.MAX_LENGTH -> message("Chỉ nhận tối đa 2.000 ký tự; hãy Copy đoạn ngắn hơn.")
                else -> {
                    draft = ClipboardDraft(text,
                        clip?.description?.extras?.getBoolean("android.content.extra.IS_SENSITIVE", false) == true,
                        SystemClock.elapsedRealtime())
                    draftHandler.removeCallbacks(expireDraft)
                    draftHandler.postDelayed(expireDraft, 120_000)
                }
            }
        } catch (_: RuntimeException) { message("Android chưa cho phép đọc clipboard ở ô này.") }
        render()
    }
    private fun clipboardAction(value: String) {
        if (value == "CLIP_READ") { readClipboard(); return }
        val current = draft?.takeIf { SystemClock.elapsedRealtime() - it.created < 120_000 }
        try {
            when {
                value == "CLIP_PASTE" || value == "CLIP_CODE" -> {
                    val text = if (value == "CLIP_CODE") current?.text?.let(ClipboardText::code) else current?.text
                    if (text != null) { editor.literal(text); clearDraft(); mode = if (editor.policy.numeric) KeyboardMode.NUMPAD else KeyboardMode.ABC }
                    else message("Hãy đọc lại clipboard; mã cần là một nhóm 4–8 chữ số duy nhất.")
                }
                value == "CLIP_SAVE" -> if (!editor.policy.sensitive && current != null && !current.sensitive) {
                    clipboardStore.save(current.text); message("Đã lưu trên thiết bị.")
                }
                value == "CLIP_CLEAR" && !editor.policy.sensitive -> clipboardStore.clear()
                value.startsWith("CLIP_DELETE:") && !editor.policy.sensitive ->
                    value.substringAfter(":").toIntOrNull()?.let { clipboardStore.delete(it) }
                value.startsWith("CLIP_ITEM:") && !editor.policy.sensitive -> {
                    val text = value.substringAfter(":").toIntOrNull()?.let { savedClips.getOrNull(it) }
                    if (text != null) { editor.literal(text); clearDraft(); mode = if (editor.policy.numeric) KeyboardMode.NUMPAD else KeyboardMode.ABC }
                }
            }
        } catch (_: Exception) { message("Không truy cập được bộ nhớ clipboard. Không có nội dung nào được ghi vào log.") }
        render()
    }
    private fun key(value: String) {
        if (currentInputConnection == null) return
        val eventTime = keyboard?.lastActionTime?.takeIf { it > 0L } ?: SystemClock.uptimeMillis()
        if (value != "SHIFT") lastShift = 0
        if (mode == KeyboardMode.CLIPBOARD && value.startsWith("CLIP_")) { clipboardAction(value); return }
        when (value) {
            "CLIPBOARD" -> { editor.finish(); mode = KeyboardMode.CLIPBOARD; render() }
            "PASTE_CODE" -> { editor.finish(); mode = KeyboardMode.CLIPBOARD; readClipboard() }
            "TOOLS" -> { editor.finish(); mode = KeyboardMode.EMOJI; render() }
            "SETTINGS" -> {
                editor.finish()
                startActivity(android.content.Intent(this, SettingsActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            "SHIFT" -> {
                val now = eventTime
                shift = when {
                    shift == ShiftState.LOCKED -> ShiftState.LOWER
                    lastShift != 0L && now - lastShift in 0L..350L -> ShiftState.LOCKED
                    shift == ShiftState.LOWER -> ShiftState.ONCE
                    else -> ShiftState.LOWER
                }
                lastShift = now; render()
            }
            "MODE" -> {
                editor.finish()
                mode = if (mode == KeyboardMode.ABC) { if (editor.policy.sensitive) KeyboardMode.NUMPAD else KeyboardMode.NUMBERS } else KeyboardMode.ABC
                render()
            }
            "PASSWORD_SYMBOLS" -> { editor.finish(); mode = KeyboardMode.NUMBERS; render() }
            "SYMBOLS" -> { editor.finish(); mode = if (mode == KeyboardMode.SYMBOLS) KeyboardMode.NUMBERS else KeyboardMode.SYMBOLS; render() }
            "ABC" -> { editor.finish(); clearDraft(); mode = if (editor.policy.numeric) KeyboardMode.NUMPAD else KeyboardMode.ABC; render() }
            "EMOJI" -> { if (!editor.policy.sensitive) { editor.finish(); mode = KeyboardMode.EMOJI; render() } }
            "LANG" -> { editor.finish(); prefs.edit().putBoolean("telex", !telex).apply() }
            "DELETE" -> editor.delete()
            "SPACE" -> editor.space(eventTime, prefs.getBoolean("double_space", true))
            "ENTER" -> editor.enter()
            else -> {
                if (value.length == 1 && value[0].isLetter()) {
                    editor.letter(value[0], telex)
                    if (shift == ShiftState.ONCE) { shift = ShiftState.LOWER; render() }
                } else editor.literal(value)
            }
        }
    }
}
