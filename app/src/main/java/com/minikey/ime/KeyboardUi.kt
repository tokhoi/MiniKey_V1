package com.minikey.ime

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityManager
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import kotlin.math.abs

/** Each child fills its touch cell. Only its drawable is inset, so key gaps remain tappable. */
class KeyboardUi(context: Context, private val action: (String) -> Unit,
    private val move: (Int) -> Unit, private val picker: () -> Unit) : LinearLayout(context) {
    private val prefs = context.getSharedPreferences("offline_keyboard", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    // Google Fonts subset: mood only, Outlined / FILL 0 / weight 400 / optical size 24.
    private val moodTypeface by lazy { resources.getFont(R.font.material_symbols_mood) }
    private var popup: PopupWindow? = null
    private var cancelTouch: (() -> Unit)? = null
    private var dark = false
    private var sensitive = false
    var lastActionTime = 0L
        private set
    private var pendingTapTime: Long? = null
    private fun emit(value: String, time: Long = android.os.SystemClock.uptimeMillis()) {
        lastActionTime = time
        action(value)
    }
    private val ink get() = if (dark) Color.WHITE else Color.rgb(25, 25, 28)
    private fun dp(value: Float) = (value * resources.displayMetrics.density + .5f).toInt()
    init { orientation = VERTICAL; clipChildren = false; clipToPadding = false }
    fun stop() { cancelTouch?.invoke(); cancelTouch = null; popup?.dismiss(); popup = null }
    override fun onDetachedFromWindow() { stop(); super.onDetachedFromWindow() }

    fun render(rows: List<RowSpec>, shift: ShiftState, privateField: Boolean) {
        stop(); removeAllViews()
        dark = prefs.getBoolean("dark", true)
        sensitive = privateField
        setBackgroundColor(if (dark) Color.rgb(30, 31, 34) else Color.rgb(210, 213, 219))
        val landscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val numpad = rows.firstOrNull()?.keys?.map { it.value } == listOf("1", "2", "3")
        val configuredHeight = if (numpad) prefs.getInt("number_height", 62).coerceIn(48, 76)
            else prefs.getInt("height", 54).coerceIn(42, 64)
        val rowHeight = if (landscape) configuredHeight.coerceAtMost(44) else configuredHeight
        val gestureEdge = dp(7f)
        setPadding(gestureEdge, dp(4f), gestureEdge, dp(6f))
        setOnApplyWindowInsetsListener { _, insets ->
            val bottom = insets.systemWindowInsetBottom
            val left = if (android.os.Build.VERSION.SDK_INT >= 29) insets.systemGestureInsets.left else 0
            val right = if (android.os.Build.VERSION.SDK_INT >= 29) insets.systemGestureInsets.right else 0
            setPadding(maxOf(gestureEdge, left), dp(4f), maxOf(gestureEdge, right), dp(6f) + bottom)
            insets
        }
        rows.forEach { spec ->
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            addView(row, LayoutParams(LayoutParams.MATCH_PARENT, dp(if (spec.heightFactor < 1f) maxOf(44f, rowHeight * spec.heightFactor) else rowHeight.toFloat())))
            if (spec.inset > 0) row.addView(View(context), LayoutParams(0, 1, spec.inset))
            spec.keys.forEach { key ->
                val upper = shift != ShiftState.LOWER && key.value.length == 1 && key.value[0].isLetter()
                val shown = if (upper) key.label.uppercase() else key.label
                val output = if (upper) key.value.uppercase() else key.value
                val variants = key.variants.map { if (upper) it.uppercase() else it }
                val button = (if (key.value == "SHIFT") ShiftLabel(context, shift) else TextView(context)).apply {
                    text = shown; textSize = if (key.value == "SPACE") 15f else if (key.control) 16f else if (numpad) 28f else 23f
                    setTextColor(ink); typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                    if (key.value == "EMOJI") {
                        text = "mood"
                        typeface = moodTypeface
                        fontFeatureSettings = "\'liga\' 1"
                        textSize = 24f
                    }
                    gravity = Gravity.CENTER; includeFontPadding = false
                    isClickable = true; isFocusable = true
                    contentDescription = if (key.value == "SHIFT") key.description else if (upper) output else key.description
                    val shiftActive = key.value == "SHIFT" && shift != ShiftState.LOWER
                    val fill = if (shiftActive) Color.WHITE else if (dark) {
                        if (key.control) Color.rgb(62, 64, 69) else Color.rgb(91, 94, 100)
                    } else if (key.control) Color.rgb(172, 179, 190) else Color.WHITE
                    val shape = GradientDrawable().apply { setColor(fill); cornerRadius = dp(6f).toFloat() }
                    background = RippleDrawable(ColorStateList.valueOf(if (dark) 0x55777777 else 0x55333333),
                        InsetDrawable(shape, dp(3f), dp(5f), dp(3f), dp(5f)), null)
                    if (shiftActive) setTextColor(Color.BLACK)
                }
                row.addView(button, LayoutParams(0, LayoutParams.MATCH_PARENT, key.width))
                button.setOnClickListener {
                    val time = pendingTapTime ?: android.os.SystemClock.uptimeMillis()
                    pendingTapTime = null
                    haptic(button); emit(output, time)
                }
                if (variants.isNotEmpty() && !sensitive) button.setOnLongClickListener {
                    showVariantChoices(button, variants); true
                }
                if (key.value == "LANG" || key.value == "EMOJI") button.setOnLongClickListener { if (key.value == "EMOJI") emit("TOOLS") else picker(); true }
                attachTouch(button, key, output, variants)
            }
            if (spec.inset > 0) row.addView(View(context), LayoutParams(0, 1, spec.inset))
        }
        requestApplyInsets()
    }
    fun clipboard(draft: ClipboardDraft?, items: List<String>, privateField: Boolean, returnLabel: String = "ABC") {
        stop(); removeAllViews()
        val header = LinearLayout(context)
        fun button(parent: LinearLayout, label: String, command: String, enabled: Boolean = true) {
            parent.addView(TextView(context).apply {
                text = label; contentDescription = label; gravity = Gravity.CENTER
                textSize = 15f; setTextColor(ink); isClickable = true; isFocusable = true
                isEnabled = enabled; alpha = if (enabled) 1f else .4f
                background = GradientDrawable().apply {
                    setColor(if (dark) Color.rgb(62, 64, 69) else Color.WHITE)
                    cornerRadius = dp(6f).toFloat()
                }
                setOnClickListener { emit(command) }
            }, LayoutParams(0, dp(48f), 1f).apply { setMargins(dp(2f), dp(2f), dp(2f), dp(2f)) })
        }
        button(header, returnLabel, "ABC")
        button(header, "Đọc clipboard", "CLIP_READ")
        if (!privateField) button(header, "Xóa hết", "CLIP_CLEAR", items.isNotEmpty())
        addView(header)
        val column = LinearLayout(context).apply { orientation = VERTICAL }
        addView(android.widget.ScrollView(context).apply { addView(column) },
            LayoutParams(-1, dp(210f)))
        column.addView(TextView(context).apply {
            text = when {
                draft == null -> "Chỉ đọc khi bạn bấm Đọc clipboard. Giữ emoji để mở lại."
                draft.sensitive -> "Nội dung được đánh dấu nhạy cảm. Có thể dán, không lưu."
                else -> draft.text.take(240)
            }
            textSize = 16f; setTextColor(ink); setPadding(dp(8f), dp(10f), dp(8f), dp(10f))
        })
        val actions = LinearLayout(context)
        button(actions, "Dán", "CLIP_PASTE", draft != null)
        button(actions, "Dán mã", "CLIP_CODE", draft?.text?.let(ClipboardText::code) != null)
        if (!privateField) button(actions, "Lưu", "CLIP_SAVE", draft != null && !draft.sensitive)
        column.addView(actions)
        if (privateField) column.addView(TextView(context).apply {
            text = "Ô nhạy cảm: không hiển thị hoặc lưu lịch sử."; setTextColor(ink); textSize = 14f
        })
        else items.forEachIndexed { index, value ->
            val row = LinearLayout(context)
            button(row, value.take(70), "CLIP_ITEM:$index")
            // Larger weighted text cell, explicit delete button, no background monitoring.
            (row.getChildAt(0).layoutParams as LayoutParams).weight = 4f
            button(row, "Xóa", "CLIP_DELETE:$index")
            column.addView(row)
        }
    }
    /** Original geometric arrow: wide head and thick stem, no font glyph dependency. */
    private inner class ShiftLabel(context: Context, private val shift: ShiftState) : TextView(context) {
        override fun onDraw(canvas: android.graphics.Canvas) {
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = currentTextColor }
            val w = dp(24f).toFloat()
            val h = dp(21f).toFloat()
            canvas.save()
            canvas.translate((width - w) / 2, (height - h) / 2)
            canvas.scale(w / 24f, h / 22f)
            val path = android.graphics.Path().apply {
                moveTo(12f, 0f); lineTo(24f, 10f); lineTo(17f, 10f)
                lineTo(17f, 19f); lineTo(7f, 19f); lineTo(7f, 10f)
                lineTo(0f, 10f); close()
            }
            canvas.drawPath(path, paint)
            if (shift == ShiftState.LOCKED) canvas.drawRect(7f, 20f, 17f, 22f, paint)
            canvas.restore()
        }
    }
    private fun haptic(view: View) {
        if (prefs.getBoolean("haptic", false)) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
    private fun preview(anchor: View, text: String) {
        popup?.dismiss()
        val bubble = TextView(context).apply {
            this.text = text; textSize = 30f; gravity = Gravity.CENTER; setTextColor(ink)
            background = GradientDrawable().apply { setColor(if (dark) Color.DKGRAY else Color.WHITE); cornerRadius = dp(8f).toFloat() }
        }
        popup = PopupWindow(bubble, maxOf(anchor.width + dp(12f), dp(48f)), dp(60f), false).apply {
            isClippingEnabled = true
            isTouchable = false
            val position = IntArray(2); anchor.getLocationInWindow(position)
            showAtLocation(this@KeyboardUi, Gravity.TOP or Gravity.LEFT, position[0] - dp(6f), position[1] - dp(62f))
        }
    }
    private fun showVariantChoices(anchor: View, values: List<String>) {
        popup?.dismiss()
        val choices = LinearLayout(context).apply { setBackgroundColor(if (dark) Color.DKGRAY else Color.WHITE) }
        values.forEach { value ->
            val label = TextView(context).apply {
                text = value; textSize = 23f; gravity = Gravity.CENTER; setTextColor(ink)
                contentDescription = value; isFocusable = true
                setOnClickListener { popup?.dismiss(); popup = null; emit(value) }
            }
            choices.addView(label, LayoutParams(dp(42f), dp(56f)))
        }
        popup = PopupWindow(choices, dp(42f) * values.size, dp(56f), true).apply {
            setBackgroundDrawable(GradientDrawable().apply { setColor(if (dark) Color.DKGRAY else Color.WHITE) })
            isOutsideTouchable = true
            showAsDropDown(anchor, -dp(15f), -anchor.height - dp(56f))
        }
    }
    private fun attachTouch(button: TextView, key: KeySpec, output: String, variants: List<String>) {
        val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        var active = false
        var longPress = false
        var cancelled = false
        var downX = 0f
        var downY = 0f
        var lastX = 0f
        var chosen = 0
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        val repeat = object : Runnable {
            override fun run() {
                if (active && !cancelled) { emit("DELETE"); handler.postDelayed(this, 55) }
            }
        }
        val hold = Runnable {
            if (active && !cancelled) {
                longPress = true; popup?.dismiss(); popup = null
                when (key.value) {
                    "DELETE" -> handler.post(repeat)
                    "SPACE" -> { haptic(button); button.text = "↔" }
                    "LANG", "EMOJI" -> { active = false; if (key.value == "EMOJI") emit("TOOLS") else picker() }
                    else -> if (variants.isNotEmpty() && !sensitive) preview(button, variants[chosen])
                }
            }
        }
        fun cleanup() {
            active = false; handler.removeCallbacks(hold); handler.removeCallbacks(repeat)
            popup?.dismiss(); popup = null; button.isPressed = false; button.text = if (key.value == "SPACE") "dấu cách" else button.text
        }
        button.setOnTouchListener { _, event ->
            if (accessibility.isTouchExplorationEnabled) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    stop()
                    active = true; cancelled = false; longPress = false; chosen = 0
                    downX = event.rawX; lastX = downX; downY = event.rawY
                    button.isPressed = true
                    cancelTouch = { cleanup() }
                    if (key.value == "DELETE") { haptic(button); emit("DELETE") }
                    else if (key.value.length == 1 && !sensitive) preview(button, output)
                    handler.postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (active) {
                        if (key.value == "SPACE" && longPress) {
                            val step = dp(16f)
                            while (abs(event.rawX - lastX) >= step) {
                                val direction = if (event.rawX > lastX) 1 else -1
                                move(direction); lastX += direction * step
                            }
                        } else if (longPress && variants.isNotEmpty()) {
                            chosen = ((event.rawX - downX) / dp(30f)).toInt().coerceIn(0, variants.lastIndex)
                            preview(button, variants[chosen])
                        } else if (abs(event.rawY - downY) > slop * 2 || abs(event.rawX - downX) > button.width) {
                            cancelled = true; handler.removeCallbacks(hold); handler.removeCallbacks(repeat)
                            popup?.dismiss(); popup = null
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val shouldEmit = active && !cancelled
                    val held = longPress && event.eventTime - event.downTime >= ViewConfiguration.getLongPressTimeout()
                    cleanup(); cancelTouch = null
                    if (shouldEmit && key.value != "DELETE") {
                        if (held && key.value == "SPACE") Unit
                        else if (held && variants.isNotEmpty()) { haptic(button); emit(variants[chosen], event.eventTime) }
                        else if (!held || key.value !in listOf("LANG", "EMOJI")) {
                            pendingTapTime = event.eventTime
                            button.performClick()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> { cleanup(); cancelTouch = null; true }
                else -> true
            }
        }
    }
}
