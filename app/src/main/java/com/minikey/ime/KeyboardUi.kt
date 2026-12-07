package com.minikey.ime

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import kotlin.math.abs

/** High-speed multi-touch keyboard surface with zero-IPC reusable preview overlay and in-place shift updates. */
class KeyboardUi(context: Context, private val action: (String) -> Unit,
    private val move: (Int) -> Unit, private val picker: () -> Unit) : LinearLayout(context) {
    private val prefs = context.getSharedPreferences("offline_keyboard", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    private val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()
    private val deleteHoldDelayMs = 220L

    private data class RenderedKey(
        val button: TextView,
        val spec: KeySpec,
        var output: String,
        var variants: List<String>,
        val rowView: View
    )
    private class PointerState(
        val pointerId: Int,
        val key: RenderedKey,
        val downTime: Long,
        val downX: Float,
        val downY: Float,
        var lastX: Float,
        var longPress: Boolean = false,
        var cancelled: Boolean = false,
        var committed: Boolean = false,
        var chosen: Int = 0,
        var repeatCount: Int = 0,
        var holdRunnable: Runnable? = null,
        var repeatRunnable: Runnable? = null
    )

    private val renderedKeys = ArrayList<RenderedKey>(40)
    private val footerGlassViews = ArrayList<View>(2)
    private val keyRows = ArrayList<View>(5)
    private val tiltState = GlassTiltState()
    private var tiltHostActive = false
    private val tiltSensor = GlassTiltSensor(context, tiltState) { invalidateGlassTilt() }
    private val suggestionCells = ArrayList<TextView>(3)
    fun suggestions(values: List<String>) {
        suggestionCells.forEachIndexed { index, cell ->
            val word = values.getOrNull(index)
            cell.text = word ?: "·"
            cell.isEnabled = word != null
            cell.contentDescription = if (word != null) "Gợi ý: $word" else "Chưa có gợi ý"
        }
    }
    private fun addSuggestions() {
        val row = LinearLayout(context)
        repeat(3) { index ->
            val cell = TextView(context).apply {
                gravity = Gravity.CENTER; textSize = 15f; setTextColor(ink); maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END; isClickable = true; isFocusable = true
                protectGlassLabel(this)
                setOnClickListener { if (isEnabled) emit("SUGGEST:" + text.toString()) }
            }
            suggestionCells.add(cell); row.addView(cell, LayoutParams(0, dp(36f), 1f))
        }
        addView(row); suggestions(emptyList())
    }
    private val pointers = LinkedHashMap<Int, PointerState>(6)

    // Reusable single overlay PopupWindow — eliminates per-tap WindowManager IPC stalls.
    private var overlayPopup: PopupWindow? = null
    private var overlayRoot: FrameLayout? = null
    private var previewBubble: TextView? = null
    private var variantStrip: LinearLayout? = null
    private var variantCells: List<TextView> = emptyList()
    private var overlayOwnerPid: Int = -1
    private var overlayWidth = 0
    private var overlayHeight = 0
    private var overlayAnimGen = 0
    private var choicesPopup: PopupWindow? = null
    private val dismissOverlayRunnable = Runnable { destroyOverlay() }

    private val pressInEase = DecelerateInterpolator(1.6f)
    private val releaseSpring = OvershootInterpolator(1.25f)
    private val loupePopEase = DecelerateInterpolator(2.0f)

    // Fallback handle for direct button.dispatchTouchEvent() calls in unit/smoke tests.
    private var directCancel: (() -> Unit)? = null

    private var dark = false
    private var sensitive = false
    private var telex = true
    private var numberPad = false
    private var hapticEnabled = false
    private var windowBlurActive = false
    private var currentShift = ShiftState.LOWER
    private var appearance = KeyboardAppearance.from(prefs)
    var lastActionTime = 0L
        private set
    var deleteRepeatDepth = 0
        private set
    private var pendingTapTime: Long? = null
    private var suppressClickHaptic = false
    private fun emit(value: String, time: Long = android.os.SystemClock.uptimeMillis()) {
        lastActionTime = time
        action(value)
    }
    private val ink get() = KeyboardAppearance.ink(appearance.background)
    private fun dp(value: Float) = (value * resources.displayMetrics.density + .5f).toInt()
    private fun dpF(value: Float) = value * resources.displayMetrics.density

    init { orientation = VERTICAL; clipChildren = false; clipToPadding = false }

    fun setTiltActive(active: Boolean) {
        tiltHostActive = active
        syncTiltSensor()
    }

    private fun syncTiltSensor() {
        val shouldRun = tiltHostActive && appearance.style == "glass" && isAttachedToWindow && windowVisibility == VISIBLE
        if (shouldRun) tiltSensor.start() else tiltSensor.stop()
    }

    private fun invalidateGlassTilt() {
        if (!isAttachedToWindow || appearance.style != "glass") return
        background?.invalidateSelf()
        for (i in 0 until renderedKeys.size) {
            renderedKeys[i].button.background?.invalidateSelf()
        }
        for (i in 0 until footerGlassViews.size) {
            footerGlassViews[i].background?.invalidateSelf()
        }
    }

    fun stop() {
        tiltSensor.stop()
        deleteRepeatDepth = 0
        cancelAllPointers()
        directCancel?.invoke(); directCancel = null
        choicesPopup?.dismiss(); choicesPopup = null
        destroyOverlay()
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); syncTiltSensor() }
    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); syncTiltSensor() }
    override fun onDetachedFromWindow() { tiltSensor.stop(); stop(); super.onDetachedFromWindow() }

    private fun cancelAllPointers() {
        if (pointers.isNotEmpty()) {
            val snapshot = pointers.values.toList()
            pointers.clear()
            for (p in snapshot) cleanupPointer(p, immediateScaleReset = true)
        }
        hideOverlayViews(immediate = true)
    }

    private fun animateKeyPress(button: TextView, pressed: Boolean) {
        button.animate().cancel()
        if (pressed) {
            button.animate()
                .scaleX(0.97f)
                .scaleY(0.97f)
                .setDuration(45L)
                .setInterpolator(pressInEase)
                .start()
        } else {
            button.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(115L)
                .setInterpolator(releaseSpring)
                .start()
        }
    }

    private fun resetKeyScale(button: TextView) {
        button.animate().cancel()
        button.scaleX = 1f
        button.scaleY = 1f
    }

    fun setWindowBlurActive(active: Boolean) {
        if (windowBlurActive == active) return
        windowBlurActive = active
        if (appearance.style == "glass") {
            applyGlassBackdrop()
        }
    }

    private fun applyGlassBackdrop() {
        val requested = appearance
        if (requested.liveGlass) {
            background = LiveGlassDrawable(resources.displayMetrics.density, requested.edge, tiltState)
            return
        }
        val bitmap = GlassWallpaper.bitmap(context, requested.blur) {
            if (isAttachedToWindow && appearance == requested) applyGlassBackdrop()
        }
        background = GlassBackdropDrawable(requested, resources.displayMetrics.density, bitmap)
    }

    private fun cleanupPointer(p: PointerState, immediateScaleReset: Boolean = false) {
        p.holdRunnable?.let { handler.removeCallbacks(it) }
        p.repeatRunnable?.let { handler.removeCallbacks(it) }
        p.key.button.isPressed = false
        if (immediateScaleReset) resetKeyScale(p.key.button) else animateKeyPress(p.key.button, false)
        if (p.key.spec.value == "DELETE") deleteRepeatDepth = 0
        if (p.key.spec.value == "SPACE") p.key.button.text = p.key.spec.label
        if (overlayOwnerPid == p.pointerId) {
            overlayOwnerPid = -1
            hideOverlayViews(immediate = immediateScaleReset)
        }
    }

    fun render(rows: List<RowSpec>, shift: ShiftState, privateField: Boolean, vietnamese: Boolean = true) {
        stop(); removeAllViews()
        renderedKeys.clear(); footerGlassViews.clear(); keyRows.clear(); suggestionCells.clear()
        dark = prefs.getBoolean("dark", true)
        hapticEnabled = prefs.getBoolean("haptic", false)
        sensitive = privateField
        telex = vietnamese
        currentShift = shift
        appearance = KeyboardAppearance.from(prefs)
        if (appearance.style == "glass") applyGlassBackdrop()
        else background = android.graphics.drawable.ColorDrawable(appearance.background)
        val landscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val numpad = rows.firstOrNull()?.keys?.let { it.size == 4 && it.take(3).map { key -> key.value } == listOf("1", "2", "3") } == true
        numberPad = numpad
        val configuredHeight = if (numpad) prefs.getInt("number_height", 62).coerceIn(48, 80)
            else prefs.getInt("height", 54).coerceIn(42, 70)
        val rowHeight = if (landscape) configuredHeight.coerceAtMost(44) else configuredHeight
        val gestureEdge = dp(5f)
        val topPad = dp(if (appearance.style == "glass") 8f else 4f)
        setPadding(gestureEdge, topPad, gestureEdge, dp(2f))
        setOnApplyWindowInsetsListener { _, insets ->
            val bottom = if (android.os.Build.VERSION.SDK_INT >= 30) {
                insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom
            } else {
                @Suppress("DEPRECATION") insets.systemWindowInsetBottom
            }
            val bottomPad = if (bottom > 0) bottom else dp(2f)
            setPadding(gestureEdge, topPad, gestureEdge, bottomPad)
            insets
        }
        if (!sensitive && prefs.getBoolean("suggestions", true) && rows.firstOrNull()?.keys?.firstOrNull()?.value == "q") addSuggestions()
        rows.forEach { spec ->
            val row = LinearLayout(context).apply { orientation = HORIZONTAL }
            addView(row, LayoutParams(LayoutParams.MATCH_PARENT, dp(if (spec.heightFactor < 1f) maxOf(44f, rowHeight * spec.heightFactor) else rowHeight.toFloat())))
            keyRows.add(row)
            if (spec.inset > 0) row.addView(View(context), LayoutParams(0, 1, spec.inset))
            spec.keys.forEach { key ->
                if (key.leadGap > 0f) row.addView(View(context), LayoutParams(0, 1, key.leadGap))
                val upper = shift != ShiftState.LOWER && key.value.length == 1 && key.value[0].isLetter()
                val shown = if (upper) key.label.uppercase() else key.label
                val output = if (upper) key.value.uppercase() else key.value
                val variants = if (!sensitive || key.value in listOf("+", "-", ".", "0", "*"))
                    key.variants.map { if (upper) it.uppercase() else it } else emptyList()
                val symbol = when (key.value) {
                    "SHIFT" -> if (shift == ShiftState.LOCKED) "keyboard_capslock" else "arrow_upward"
                    "DELETE" -> "backspace"; "EMOJI" -> "mood"
                    "ENTER" -> if (key.label == "↵") "keyboard_return" else null
                    else -> null
                }
                val primaryAction = key.value == "ENTER" && key.label != "↵"
                val button = (if (symbol != null) MaterialIconView(context, symbol, if (key.value == "SHIFT") 26f else 23f) else TextView(context)).apply {
                    text = shown
                    textSize = when {
                        key.value == "SPACE" -> 15f
                        primaryAction -> 15.5f
                        key.control -> 16f
                        numpad -> 28f
                        else -> 22.5f
                    }
                    typeface = Typeface.create("sans-serif", if (primaryAction) Typeface.BOLD else Typeface.NORMAL)
                    gravity = Gravity.CENTER; includeFontPadding = false
                    isClickable = true; isFocusable = true
                    contentDescription = if (key.value == "SHIFT") key.description else if (upper) output else key.description
                    applyKeyStyle(this, key, shift, primaryAction)
                }
                row.addView(button, LayoutParams(0, LayoutParams.MATCH_PARENT, key.width))
                if (key.trailGap > 0f) row.addView(View(context), LayoutParams(0, 1, key.trailGap))
                val rk = RenderedKey(button, key, output, variants, row)
                renderedKeys.add(rk)
                button.setOnClickListener {
                    val time = pendingTapTime ?: android.os.SystemClock.uptimeMillis()
                    pendingTapTime = null
                    if (!suppressClickHaptic) haptic(button)
                    suppressClickHaptic = false
                    emit(rk.output, time)
                }
                if (variants.isNotEmpty()) button.setOnLongClickListener {
                    showVariantChoices(button, rk.variants); true
                }
                if (key.value == "LANG" || key.value == "EMOJI") button.setOnLongClickListener {
                    if (key.value == "EMOJI") emit("TOOLS") else picker(); true
                }
                attachDirectFallbackTouch(button, rk)
            }
            if (spec.inset > 0) row.addView(View(context), LayoutParams(0, 1, spec.inset))
        }
        addFooter()
        requestApplyInsets()
        syncTiltSensor()
    }

    /** Instant in-place shift update: zero view destruction, zero layout pass, zero dropped touches. */
    fun updateShift(newShift: ShiftState) {
        if (newShift == currentShift || renderedKeys.isEmpty()) return
        currentShift = newShift
        for (rk in renderedKeys) {
            val key = rk.spec
            if (key.value.length == 1 && key.value[0].isLetter()) {
                val upper = newShift != ShiftState.LOWER
                val shown = if (upper) key.label.uppercase() else key.label
                val out = if (upper) key.value.uppercase() else key.value
                rk.output = out
                rk.variants = if (!sensitive) key.variants.map { if (upper) it.uppercase() else it } else emptyList()
                rk.button.text = shown
                rk.button.contentDescription = if (upper) out else key.description
            } else if (key.value == "SHIFT") {
                val btn = rk.button
                if (btn is MaterialIconView) {
                    btn.icon = if (newShift == ShiftState.LOCKED) "keyboard_capslock" else "arrow_upward"
                }
                btn.text = if (newShift == ShiftState.LOCKED) "⇪" else "⇧"
                btn.contentDescription = "Shift: " + newShift.name
                applyKeyStyle(btn, key, newShift, false)
            }
        }
    }

    private fun applyKeyStyle(button: TextView, key: KeySpec, shift: ShiftState, primaryAction: Boolean) {
        val shiftActive = key.value == "SHIFT" && shift != ShiftState.LOWER
        val actionBlue = if (dark) 0xff0a84ff.toInt() else 0xff007aff.toInt()
        val fill = when {
            shiftActive -> Color.WHITE
            primaryAction -> actionBlue
            key.control -> appearance.control
            else -> appearance.key
        }
        val usePrimaryGlass = primaryAction && appearance.style == "glass"
        val resolvedStyle = when {
            shiftActive -> "flat"
            primaryAction -> if (usePrimaryGlass) "glass" else "flat"
            else -> appearance.style
        }
        button.background = KeySurfaceDrawable(
            fill, appearance.accent, resolvedStyle,
            resources.displayMetrics.density, appearance.glassOpacity,
            primaryGlass = usePrimaryGlass,
            darkTheme = KeyboardAppearance.ink(appearance.background) == Color.WHITE,
            edge = appearance.edge,
            liveGlass = appearance.liveGlass,
            tilt = tiltState
        )
        val strength = Color.alpha(fill) / 255f * if (!shiftActive && !primaryAction && appearance.style == "glass") appearance.glassOpacity else 1f
        val effectiveFill = KeyboardAppearance.mix(appearance.background, fill or 0xff000000.toInt(), strength)
        button.setTextColor(when {
            shiftActive -> Color.BLACK
            primaryAction -> Color.WHITE
            appearance.liveGlass -> ink
            else -> KeyboardAppearance.ink(effectiveFill)
        })
        if (appearance.liveGlass && !shiftActive && !primaryAction)
            button.setShadowLayer(dpF(1.1f), 0f, dpF(.4f), if (ink == Color.WHITE) Color.BLACK else Color.WHITE)
        else button.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
    }

    fun clipboard(items: List<ClipboardEntry>, pinned: Boolean, autoEnabled: Boolean, privateField: Boolean, busy: Boolean) {
        stop(); removeAllViews(); renderedKeys.clear(); footerGlassViews.clear(); keyRows.clear()
        addView(ClipboardPanel(context, items, pinned, autoEnabled, privateField, busy) { emit(it) }, LayoutParams(-1, -2))
        addFooter(); syncTiltSensor()
    }
    fun quickActions() {
        stop(); removeAllViews(); renderedKeys.clear(); footerGlassViews.clear(); keyRows.clear()
        addView(QuickActionsPanel(context, sensitive) { emit(it) }, LayoutParams(-1, -2))
        addFooter(); syncTiltSensor()
    }
    fun emoji() {
        stop(); removeAllViews(); renderedKeys.clear(); footerGlassViews.clear(); keyRows.clear()
        addView(EmojiPanel(context) { emit(it) }, LayoutParams(-1, -2))
        addFooter(); syncTiltSensor()
    }
    private fun footerGlassBackground(): android.graphics.drawable.Drawable? {
        if (appearance.style != "glass") return null
        return KeySurfaceDrawable(
            appearance.control, appearance.accent, "glass",
            resources.displayMetrics.density, appearance.glassOpacity,
            primaryGlass = false,
            darkTheme = KeyboardAppearance.ink(appearance.background) == Color.WHITE,
            edge = appearance.edge,
            liveGlass = appearance.liveGlass,
            tilt = tiltState,
            insetX = 1.5f,
            insetY = 2.5f,
            cornerDp = 9f
        )
    }

    private fun protectGlassLabel(view: TextView) {
        if (appearance.liveGlass) view.setShadowLayer(dpF(1.1f), 0f, dpF(.4f),
            if (view.currentTextColor == Color.WHITE) Color.BLACK else Color.WHITE)
    }
    private fun addFooter() {
        val landscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val extra = prefs.getInt("keyboard_lift", 0).coerceIn(0, if (landscape) 24 else 80)
        val baseFooterH = dp(34f)
        val footer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.BOTTOM
            isBaselineAligned = false
            setPadding(dp(4f), dp(2f), dp(4f), 0)
        }
        addView(footer, LayoutParams(-1, dp(34f + extra)))
        val language = MaterialIconView(context, "language", 21f).apply {
            text = "🌐"; setTextColor(ink); gravity = Gravity.CENTER; isClickable = true; isFocusable = true
            protectGlassLabel(this)
            background = footerGlassBackground()
            contentDescription = "Đổi ngôn ngữ: " + (if (telex) "Tiếng Việt" else "English") + "; giữ để chọn bàn phím"
            setOnClickListener { haptic(this); emit("LANG") }
            setOnLongClickListener { picker(); true }
        }
        footerGlassViews.add(language)
        footer.addView(language, LayoutParams(dp(46f), baseFooterH))
        attachDirectFallbackTouch(language, RenderedKey(language, KeySpec("🌐", "LANG"), "LANG", emptyList(), footer))
        footer.addView(View(context), LayoutParams(0, 1, 1f))
        val tools = MaterialIconView(context, "more_horiz", 24f).apply {
            text = "Mở rộng"; contentDescription = "Mở rộng thao tác nhanh"; setTextColor(ink)
            protectGlassLabel(this)
            background = footerGlassBackground()
            isClickable = true; isFocusable = true
            setOnClickListener { haptic(this); emit("TOOLS") }
        }
        footerGlassViews.add(tools)
        footer.addView(tools, LayoutParams(dp(46f), baseFooterH))
    }

    private fun haptic(view: View, constant: Int = HapticFeedbackConstants.KEYBOARD_TAP) {
        if (hapticEnabled) view.performHapticFeedback(constant)
    }

    private fun popupSurface(isStrip: Boolean = false): GradientDrawable {
        val radius = dpF(if (isStrip) 12f else 10f)
        if (appearance.style == "glass") {
            val colors = if (dark) {
                intArrayOf(
                    KeyboardAppearance.mix(0xeb465068.toInt(), appearance.accent or 0xff000000.toInt(), .14f),
                    0xf0252b3b.toInt()
                )
            } else {
                intArrayOf(0xf7ffffff.toInt(), 0xeef1f6ff.toInt())
            }
            return GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
                cornerRadius = radius
                setStroke(maxOf(1, (0.35f * resources.displayMetrics.density).toInt()), if (dark) 0x66ffffff else 0xccffffff.toInt())
            }
        }
        return GradientDrawable().apply {
            setColor(if (dark) 0xff3b3d44.toInt() else Color.WHITE)
            cornerRadius = radius
            setStroke(dp(1f), if (dark) 0x33ffffff else 0x22000000)
        }
    }

    private fun ensureOverlay(): Boolean {
        if (!isAttachedToWindow || windowToken == null || width <= 0 || height <= 0) return false
        handler.removeCallbacks(dismissOverlayRunnable)
        val topMargin = dp(76f)
        val neededW = width
        val neededH = height + topMargin
        val existing = overlayPopup
        if (existing != null && existing.isShowing && overlayWidth == neededW && overlayHeight == neededH) {
            return true
        }
        destroyOverlay()
        val root = FrameLayout(context).apply {
            clipChildren = false; clipToPadding = false
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        val bubble = TextView(context).apply {
            textSize = 31f; gravity = Gravity.CENTER; includeFontPadding = false
            setTextColor(if (dark) Color.WHITE else Color.BLACK)
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            background = popupSurface()
            elevation = dpF(6f)
            visibility = GONE
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        root.addView(bubble, FrameLayout.LayoutParams(dp(50f), dp(60f)))
        val strip = LinearLayout(context).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            val pad = dp(4f)
            setPadding(pad, pad, pad, pad)
            background = popupSurface(isStrip = true)
            elevation = dpF(10f)
            visibility = GONE
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        root.addView(strip, FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        val pos = IntArray(2); getLocationInWindow(pos)
        val pop = PopupWindow(root, neededW, neededH, false).apply {
            isTouchable = false; isFocusable = false; isClippingEnabled = false
            showAtLocation(this@KeyboardUi, Gravity.TOP or Gravity.LEFT, pos[0], pos[1] - topMargin)
        }
        overlayPopup = pop; overlayRoot = root; previewBubble = bubble; variantStrip = strip
        overlayWidth = neededW; overlayHeight = neededH
        return true
    }

    private fun hideOverlayViews(immediate: Boolean = false) {
        val gen = ++overlayAnimGen
        val bubble = previewBubble
        val strip = variantStrip
        if (immediate) {
            bubble?.animate()?.cancel()
            bubble?.visibility = GONE
            strip?.animate()?.cancel()
            strip?.visibility = GONE
        } else {
            if (bubble != null && bubble.visibility == VISIBLE) {
                bubble.animate().cancel()
                bubble.animate()
                    .alpha(0f)
                    .scaleX(0.84f)
                    .scaleY(0.84f)
                    .setDuration(75L)
                    .setInterpolator(pressInEase)
                    .withEndAction {
                        if (overlayAnimGen == gen) bubble.visibility = GONE
                    }
                    .start()
            }
            if (strip != null && strip.visibility == VISIBLE) {
                strip.animate().cancel()
                strip.animate()
                    .alpha(0f)
                    .scaleY(0.86f)
                    .setDuration(70L)
                    .setInterpolator(pressInEase)
                    .withEndAction {
                        if (overlayAnimGen == gen) strip.visibility = GONE
                    }
                    .start()
            }
        }
        variantCells = emptyList()
        if (overlayPopup?.isShowing == true) {
            handler.removeCallbacks(dismissOverlayRunnable)
            handler.postDelayed(dismissOverlayRunnable, 3000L)
        }
    }

    private fun destroyOverlay() {
        overlayAnimGen++
        handler.removeCallbacks(dismissOverlayRunnable)
        previewBubble?.animate()?.cancel()
        variantStrip?.animate()?.cancel()
        overlayPopup?.dismiss(); overlayPopup = null
        overlayRoot = null; previewBubble = null; variantStrip = null
        variantCells = emptyList(); overlayOwnerPid = -1
        overlayWidth = 0; overlayHeight = 0
    }

    private fun showPreview(rk: RenderedKey, text: String, ownerPid: Int) {
        if (!ensureOverlay()) return
        val bubble = previewBubble ?: return
        overlayAnimGen++
        val topMargin = dp(76f)
        val bw = maxOf(rk.button.width + dp(14f), dp(50f))
        val bh = dp(60f)
        val lp = bubble.layoutParams
        if (lp.width != bw || lp.height != bh) {
            lp.width = bw; lp.height = bh; bubble.layoutParams = lp
        }
        val keyLeft = rk.rowView.left + rk.button.left
        val keyTop = rk.rowView.top + rk.button.top
        val rawX = keyLeft + (rk.button.width - bw) / 2f
        val minX = dpF(4f)
        val maxX = maxOf(minX, width - bw - dpF(4f))
        val targetX = rawX.coerceIn(minX, maxX)
        val targetY = (keyTop + topMargin - bh - dpF(4f)).coerceAtLeast(0f)
        val wasVisible = bubble.visibility == VISIBLE && bubble.alpha > 0.25f

        bubble.text = text
        bubble.pivotX = bw / 2f
        bubble.pivotY = bh.toFloat()
        variantStrip?.animate()?.cancel()
        variantStrip?.visibility = GONE
        bubble.animate().cancel()
        bubble.visibility = VISIBLE
        if (wasVisible) {
            // Silky liquid glide between consecutive rapid keystrokes.
            bubble.scaleX = 0.93f
            bubble.scaleY = 0.93f
            bubble.alpha = 1f
            bubble.animate()
                .translationX(targetX)
                .translationY(targetY)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(36L)
                .setInterpolator(loupePopEase)
                .start()
        } else {
            bubble.translationX = targetX
            bubble.translationY = targetY + dpF(7f)
            bubble.scaleX = 0.80f
            bubble.scaleY = 0.80f
            bubble.alpha = 0f
            bubble.animate()
                .translationY(targetY)
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(55L)
                .setInterpolator(loupePopEase)
                .start()
        }
        overlayOwnerPid = ownerPid
    }

    private fun showVariantStrip(rk: RenderedKey, values: List<String>, selected: Int, ownerPid: Int) {
        if (!ensureOverlay()) return
        val strip = variantStrip ?: return
        overlayAnimGen++
        val topMargin = dp(76f)
        val cellWidth = dp(40f)
        val cellHeight = dp(48f)
        val pad = dp(4f)
        strip.removeAllViews()
        val cells = values.map { value ->
            TextView(context).apply {
                text = value; textSize = 22f; gravity = Gravity.CENTER; includeFontPadding = false
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
                strip.addView(this, LayoutParams(cellWidth, cellHeight))
            }
        }
        variantCells = cells
        highlightVariant(selected)
        val stripW = cellWidth * values.size + pad * 2
        val stripH = cellHeight + pad * 2
        val lp = strip.layoutParams
        if (lp.width != stripW || lp.height != stripH) {
            lp.width = stripW; lp.height = stripH; strip.layoutParams = lp
        }
        val keyLeft = rk.rowView.left + rk.button.left
        val keyTop = rk.rowView.top + rk.button.top
        val rawX = keyLeft + (rk.button.width - stripW) / 2f
        val minX = dpF(4f)
        val maxX = maxOf(minX, width - stripW - dpF(4f))
        val targetX = rawX.coerceIn(minX, maxX)
        val targetY = (keyTop + topMargin - stripH - dpF(6f)).coerceAtLeast(0f)

        previewBubble?.animate()?.cancel()
        previewBubble?.visibility = GONE
        strip.animate().cancel()
        strip.pivotX = stripW / 2f
        strip.pivotY = stripH.toFloat()
        strip.translationX = targetX
        strip.translationY = targetY + dpF(6f)
        strip.scaleX = 0.92f
        strip.scaleY = 0.80f
        strip.alpha = 0f
        strip.visibility = VISIBLE
        strip.animate()
            .translationY(targetY)
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(85L)
            .setInterpolator(loupePopEase)
            .start()
        overlayOwnerPid = ownerPid
    }

    private fun highlightVariant(selected: Int) {
        val activeColor = if (dark) 0xff0a84ff.toInt() else 0xff007aff.toInt()
        val topActive = KeyboardAppearance.mix(activeColor, Color.WHITE, .24f)
        val normalInk = if (dark) Color.WHITE else Color.BLACK
        variantCells.forEachIndexed { idx, cell ->
            if (idx == selected) {
                cell.setTextColor(Color.WHITE)
                cell.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(topActive, activeColor)).apply {
                    cornerRadius = dpF(7.5f)
                    if (appearance.style == "glass") setStroke(dp(0.8f), 0x88ffffff.toInt())
                }
            } else {
                cell.setTextColor(normalInk)
                cell.background = null
            }
        }
    }

    private fun showVariantChoices(anchor: View, values: List<String>) {
        choicesPopup?.dismiss()
        val pad = dp(4f)
        val choices = LinearLayout(context).apply {
            setPadding(pad, pad, pad, pad); background = popupSurface(); elevation = dpF(8f)
        }
        values.forEach { value ->
            val label = TextView(context).apply {
                text = value; textSize = 23f; gravity = Gravity.CENTER
                setTextColor(if (dark) Color.WHITE else Color.BLACK)
                contentDescription = value; isFocusable = true
                setOnClickListener { choicesPopup?.dismiss(); choicesPopup = null; emit(value) }
            }
            choices.addView(label, LayoutParams(dp(42f), dp(52f)))
        }
        choicesPopup = PopupWindow(choices, dp(42f) * values.size + pad * 2, dp(52f) + pad * 2, true).apply {
            setBackgroundDrawable(popupSurface()); elevation = dpF(8f)
            isOutsideTouchable = true
            showAsDropDown(anchor, -dp(15f), -anchor.height - dp(60f))
        }
    }

    // --- High-speed centralized multi-pointer touch engine ---

    private fun findKeyAt(x: Float, y: Float): RenderedKey? {
        if (width <= 0 || height <= 0 || keyRows.isEmpty() || renderedKeys.isEmpty()) return null
        val firstRow = keyRows.first()
        val lastRow = keyRows.last()
        if (lastRow.bottom <= firstRow.top || y < firstRow.top || y >= lastRow.bottom) return null // Ignore unmeasured rows and footer.
        val clampedY = y.coerceIn(firstRow.top.toFloat(), (lastRow.bottom - 1).toFloat())
        var targetRow: View? = null
        for (row in keyRows) {
            if (clampedY >= row.top && clampedY < row.bottom) { targetRow = row; break }
        }
        if (targetRow == null) targetRow = lastRow
        var best: RenderedKey? = null
        var bestDist = Float.MAX_VALUE
        for (rk in renderedKeys) {
            if (rk.rowView !== targetRow) continue
            val left = targetRow.left + rk.button.left
            val right = targetRow.left + rk.button.right
            if (x >= left && x < right) return rk
            val dist = if (x < left) left - x else x - right
            if (dist < bestDist) { bestDist = dist; best = rk }
        }
        return best
    }

    private fun canRolloverCommit(spec: KeySpec): Boolean =
        spec.value.length == 1 || spec.value == "SPACE" || spec.value == "SHIFT"

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (accessibility.isTouchExplorationEnabled || renderedKeys.isEmpty()) return false
        return when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> findKeyAt(ev.x, ev.y) != null
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_MOVE -> pointers.isNotEmpty()
            else -> false
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (accessibility.isTouchExplorationEnabled || renderedKeys.isEmpty()) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                handlePointerDown(event, 0)
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                handlePointerDown(event, event.actionIndex)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) handlePointerMove(event, i)
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                handlePointerUp(event, event.actionIndex)
                return true
            }
            MotionEvent.ACTION_UP -> {
                handlePointerUp(event, event.actionIndex)
                if (pointers.isNotEmpty()) cancelAllPointers()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                cancelAllPointers()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handlePointerDown(event: MotionEvent, index: Int) {
        val pid = event.getPointerId(index)
        val x = event.getX(index)
        val y = event.getY(index)
        val target = findKeyAt(x, y) ?: return

        // Strict chronological rollover: commit any earlier pending key BEFORE starting this new finger!
        if (pointers.isNotEmpty()) {
            val earlier = pointers.values.toList()
            for (prev in earlier) {
                if (!prev.committed && !prev.cancelled && !prev.longPress && canRolloverCommit(prev.key.spec)) {
                    prev.committed = true
                    prev.holdRunnable?.let { handler.removeCallbacks(it) }
                    prev.key.button.isPressed = false
                    animateKeyPress(prev.key.button, false)
                    if (overlayOwnerPid == prev.pointerId) overlayOwnerPid = -1
                    emit(prev.key.output, event.eventTime)
                }
            }
        }

        val btn = target.button
        val localX = (x - (target.rowView.left + btn.left)).coerceIn(0f, btn.width.toFloat())
        val localY = (y - (target.rowView.top + btn.top)).coerceIn(0f, btn.height.toFloat())
        btn.background?.setHotspot(localX, localY)
        btn.isPressed = true
        animateKeyPress(btn, true)
        haptic(btn)

        val state = PointerState(pid, target, event.eventTime, x, y, x)
        pointers[pid] = state

        val repeat = object : Runnable {
            override fun run() {
                if (pointers[pid] === state && !state.cancelled) {
                    state.repeatCount++
                    deleteRepeatDepth = state.repeatCount
                    emit("DELETE")
                    val nextDelay = when {
                        state.repeatCount < 5 -> 36L
                        state.repeatCount < 11 -> 22L
                        else -> 42L
                    }
                    handler.postDelayed(this, nextDelay)
                }
            }
        }
        state.repeatRunnable = repeat

        val hold = Runnable {
            if (pointers[pid] === state && !state.cancelled) {
                state.longPress = true
                when (target.spec.value) {
                    "DELETE" -> { state.repeatCount = 0; handler.post(repeat) }
                    "SPACE" -> if (!state.committed) { haptic(btn); btn.text = "↔" }
                    "LANG", "EMOJI" -> if (!state.committed) {
                        state.committed = true
                        pointers.remove(pid)
                        cleanupPointer(state)
                        if (target.spec.value == "EMOJI") emit("TOOLS") else picker()
                    }
                    else -> if (!state.committed && target.variants.isNotEmpty()) {
                        haptic(btn)
                        showVariantStrip(target, target.variants, state.chosen, pid)
                    }
                }
            }
        }
        state.holdRunnable = hold

        if (target.spec.value == "DELETE") {
            state.committed = true
            deleteRepeatDepth = 0
            emit("DELETE", event.eventTime)
        } else if (target.spec.value.length == 1 && !sensitive) {
            showPreview(target, target.output, pid)
        }
        handler.postDelayed(hold, if (target.spec.value == "DELETE") deleteHoldDelayMs else longPressTimeout)
    }

    private fun handlePointerMove(event: MotionEvent, index: Int) {
        val pid = event.getPointerId(index)
        val state = pointers[pid] ?: return
        if (state.cancelled || state.committed) return
        val x = event.getX(index)
        val y = event.getY(index)
        val btn = state.key.button
        val localX = (x - (state.key.rowView.left + btn.left)).coerceIn(0f, btn.width.toFloat())
        val localY = (y - (state.key.rowView.top + btn.top)).coerceIn(0f, btn.height.toFloat())
        btn.background?.setHotspot(localX, localY)

        if (state.key.spec.value == "SPACE" && state.longPress) {
            val step = dp(14f)
            while (abs(x - state.lastX) >= step) {
                val direction = if (x > state.lastX) 1 else -1
                move(direction)
                haptic(btn, HapticFeedbackConstants.CLOCK_TICK)
                state.lastX += direction * step
            }
        } else if (state.longPress && state.key.variants.isNotEmpty()) {
            val next = ((x - state.downX) / dp(34f)).toInt().coerceIn(0, state.key.variants.lastIndex)
            if (next != state.chosen) {
                state.chosen = next
                highlightVariant(state.chosen)
                haptic(btn, HapticFeedbackConstants.CLOCK_TICK)
            }
        } else if (abs(y - state.downY) > maxOf(touchSlop * 3, btn.height) ||
            abs(x - state.downX) > maxOf(touchSlop * 2, (btn.width * 1.25f).toInt())) {
            state.cancelled = true
            cleanupPointer(state)
        }
    }

    private fun handlePointerUp(event: MotionEvent, index: Int) {
        val pid = event.getPointerId(index)
        val state = pointers.remove(pid) ?: return
        val shouldEmit = !state.cancelled && !state.committed
        val held = state.longPress && event.eventTime - state.downTime >= longPressTimeout
        val chosenVariant = state.key.variants.getOrNull(state.chosen)
        val emitOutput = state.key.output
        val keyValue = state.key.spec.value
        cleanupPointer(state)
        if (shouldEmit && keyValue != "DELETE") {
            if (held && keyValue == "SPACE") Unit
            else if (held && chosenVariant != null) { haptic(state.key.button); emit(chosenVariant, event.eventTime) }
            else if (!held || keyValue !in listOf("LANG", "EMOJI")) emit(emitOutput, event.eventTime)
        }
    }

    // Fallback for footer keys and direct button.dispatchTouchEvent() calls in tests.
    private fun attachDirectFallbackTouch(button: TextView, rk: RenderedKey) {
        var active = false
        var longPress = false
        var cancelled = false
        var downX = 0f
        var downY = 0f
        var lastX = 0f
        var chosen = 0
        var repeatCount = 0
        val repeat = object : Runnable {
            override fun run() {
                if (active && !cancelled) {
                    repeatCount++
                    deleteRepeatDepth = repeatCount
                    emit("DELETE")
                    val nextDelay = when {
                        repeatCount < 5 -> 36L
                        repeatCount < 11 -> 22L
                        else -> 42L
                    }
                    handler.postDelayed(this, nextDelay)
                }
            }
        }
        val hold = Runnable {
            if (active && !cancelled) {
                longPress = true
                when (rk.spec.value) {
                    "DELETE" -> { repeatCount = 0; handler.post(repeat) }
                    "SPACE" -> { haptic(button); button.text = "↔" }
                    "LANG", "EMOJI" -> { active = false; if (rk.spec.value == "EMOJI") emit("TOOLS") else picker() }
                    else -> if (rk.variants.isNotEmpty()) { haptic(button); showVariantStrip(rk, rk.variants, chosen, -2) }
                }
            }
        }
        fun cleanup() {
            active = false; handler.removeCallbacks(hold); handler.removeCallbacks(repeat)
            button.isPressed = false
            animateKeyPress(button, false)
            if (rk.spec.value == "DELETE") deleteRepeatDepth = 0
            if (rk.spec.value == "SPACE") button.text = rk.spec.label
            if (overlayOwnerPid == -2) { overlayOwnerPid = -1; hideOverlayViews() }
        }
        button.setOnTouchListener { _, event ->
            if (accessibility.isTouchExplorationEnabled) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    directCancel?.invoke(); directCancel = { cleanup() }
                    active = true; cancelled = false; longPress = false; chosen = 0; repeatCount = 0
                    downX = event.rawX; lastX = downX; downY = event.rawY
                    button.background?.setHotspot(event.x, event.y)
                    button.isPressed = true
                    animateKeyPress(button, true)
                    haptic(button)
                    if (rk.spec.value == "DELETE") { deleteRepeatDepth = 0; emit("DELETE", event.eventTime) }
                    else if (rk.spec.value.length == 1 && !sensitive) showPreview(rk, rk.output, -2)
                    handler.postDelayed(hold, if (rk.spec.value == "DELETE") deleteHoldDelayMs else longPressTimeout)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    button.background?.setHotspot(event.x, event.y)
                    if (active) {
                        if (rk.spec.value == "SPACE" && longPress) {
                            val step = dp(14f)
                            while (abs(event.rawX - lastX) >= step) {
                                val direction = if (event.rawX > lastX) 1 else -1
                                move(direction); lastX += direction * step
                            }
                        } else if (longPress && rk.variants.isNotEmpty()) {
                            val next = ((event.rawX - downX) / dp(34f)).toInt().coerceIn(0, rk.variants.lastIndex)
                            if (next != chosen) { chosen = next; highlightVariant(chosen) }
                        } else if (abs(event.rawY - downY) > maxOf(touchSlop * 3, button.height) ||
                            abs(event.rawX - downX) > maxOf(touchSlop * 2, (button.width * 1.25f).toInt())) {
                            cancelled = true; cleanup()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val shouldEmit = active && !cancelled
                    val held = longPress && event.eventTime - event.downTime >= longPressTimeout
                    cleanup(); directCancel = null
                    if (shouldEmit && rk.spec.value != "DELETE") {
                        if (held && rk.spec.value == "SPACE") Unit
                        else if (held && rk.variants.isNotEmpty()) { haptic(button); emit(rk.variants[chosen], event.eventTime) }
                        else if (!held || rk.spec.value !in listOf("LANG", "EMOJI")) {
                            suppressClickHaptic = true
                            pendingTapTime = event.eventTime
                            button.performClick()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> { cleanup(); directCancel = null; true }
                else -> true
            }
        }
    }
}
