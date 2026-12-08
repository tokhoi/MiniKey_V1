package com.minikey.ime

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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
import kotlin.math.hypot

/** High-speed multi-touch keyboard surface with zero-IPC reusable preview overlay and in-place shift updates. */
class KeyboardUi(context: Context, private val action: (String) -> Unit,
    private val move: (Int) -> Unit, private val picker: () -> Unit) : LinearLayout(context) {
    private val prefs = context.getSharedPreferences("offline_keyboard", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    private val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()
    private val deleteHoldDelayMs = 220L
    private val spaceHoldDelayMs = 240L
    private val variantHoldDelayMs = 300L

    private class KeyButtonView(context: Context, private val hintText: String?) : TextView(context) {
        private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        var hintShadow = false

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val hint = hintText ?: return
            if (width <= 0 || height <= 0) return
            val d = resources.displayMetrics.density
            val baseColor = currentTextColor
            val alpha = (Color.alpha(baseColor) * 0.54f).toInt().coerceIn(72, 165)
            hintPaint.color = Color.argb(alpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
            hintPaint.textSize = (if (hint == ".") 13.5f else 9.2f) * d
            if (hintShadow) {
                hintPaint.setShadowLayer(
                    1.0f * d, 0f, 0.35f * d,
                    if (baseColor == Color.WHITE) 0x99000000.toInt() else 0x99ffffff.toInt()
                )
            } else {
                hintPaint.clearShadowLayer()
            }
            val x = width - 6.2f * d
            val y = (if (hint == ".") 15.5f else 14.5f) * d
            canvas.drawText(hint, x, y, hintPaint)
        }
    }

    private data class RenderedKey(
        val button: TextView,
        val spec: KeySpec,
        var output: String,
        var variants: List<String>,
        val rowView: View
    )
    private data class TrailPoint(val x: Float, val y: Float, val timeMs: Long)
    private class PointerState(
        val pointerId: Int,
        val key: RenderedKey,
        val downTime: Long,
        val downX: Float,
        val downY: Float,
        var lastX: Float,
        var currentX: Float = downX,
        var currentY: Float = downY,
        var accumX: Float = 0f,
        var lastDir: Int = 0,
        var longPress: Boolean = false,
        var cancelled: Boolean = false,
        var committed: Boolean = false,
        var chosen: Int = 0,
        var repeatCount: Int = 0,
        var holdRunnable: Runnable? = null,
        var repeatRunnable: Runnable? = null
    )

    private val renderedKeys = ArrayList<RenderedKey>(50)
    private val footerGlassViews = ArrayList<View>(2)
    private val keyRows = ArrayList<View>(6)
    private var suggestionRowView: View? = null
    private var footerRowView: View? = null
    private val tiltState = GlassTiltState()
    private var tiltHostActive = false
    private val tiltSensor = GlassTiltSensor(context, tiltState) { invalidateGlassTilt() }
    private val suggestionCells = ArrayList<TextView>(3)

    // Smooth spacebar trackpad state (hides keys & draws fluid finger-following swipe trail).
    private var trackpadActive = false
    val isTrackpadActive: Boolean get() = trackpadActive
    private var trackpadProgress = 0f
    private var trackpadFingerX = 0f
    private var trackpadFingerY = 0f
    private var trackpadOrbX = 0f
    private var trackpadOrbY = 0f
    private var trackpadPulse = 0f
    private var trackpadStepDir = 0
    private var trackpadLastFrameMs = 0L
    private val trackpadTrail = ArrayDeque<TrailPoint>(32)
    private val trackpadGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val trackpadGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val trackpadCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val trackpadOrbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val trackpadRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val trackpadArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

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
        suggestionRowView = row
        addView(row); suggestions(emptyList())
    }
    private val pointers = LinkedHashMap<Int, PointerState>(6)

    // Reusable single overlay PopupWindow — eliminates per-tap WindowManager IPC stalls.
    private var overlayPopup: PopupWindow? = null
    private var overlayRoot: FrameLayout? = null
    private var previewBubble: TextView? = null
    private var variantStrip: LinearLayout? = null
    private var variantCells: List<TextView> = emptyList()
    private var variantReversed = false
    private var variantStepPx = 1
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
    private fun emit(value: String, time: Long = SystemClock.uptimeMillis()) {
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

    private fun animateChromeForTrackpad(hidden: Boolean, immediate: Boolean = false) {
        val targetAlpha = if (hidden) 0f else 1f
        val targetScale = if (hidden) 0.96f else 1f
        val dur = if (hidden) 140L else 155L
        fun applyTo(v: View?) {
            v ?: return
            v.animate().cancel()
            if (immediate) {
                v.alpha = targetAlpha; v.scaleX = targetScale; v.scaleY = targetScale
            } else {
                v.animate()
                    .alpha(targetAlpha)
                    .scaleX(targetScale)
                    .scaleY(targetScale)
                    .setDuration(dur)
                    .setInterpolator(pressInEase)
                    .start()
            }
        }
        applyTo(suggestionRowView)
        for (i in 0 until keyRows.size) applyTo(keyRows[i])
        applyTo(footerRowView)
    }

    private fun enterTrackpad(x: Float, y: Float) {
        val cx = x.coerceIn(dpF(12f), maxOf(dpF(12f), width - dpF(12f)))
        val cy = y.coerceIn(dpF(12f), maxOf(dpF(12f), height - dpF(12f)))
        val now = SystemClock.uptimeMillis()
        trackpadActive = true
        trackpadFingerX = cx
        trackpadFingerY = cy
        trackpadOrbX = cx
        trackpadOrbY = cy
        trackpadPulse = 0.85f
        trackpadStepDir = 0
        trackpadLastFrameMs = now
        trackpadTrail.clear()
        trackpadTrail.addLast(TrailPoint(cx, cy, now))
        hideOverlayViews(immediate = true)
        animateChromeForTrackpad(hidden = true, immediate = false)
        postInvalidateOnAnimation()
    }

    private fun updateTrackpadPoint(x: Float, y: Float) {
        if (!trackpadActive) return
        val cx = x.coerceIn(dpF(12f), maxOf(dpF(12f), width - dpF(12f)))
        val cy = y.coerceIn(dpF(12f), maxOf(dpF(12f), height - dpF(12f)))
        val now = SystemClock.uptimeMillis()
        trackpadFingerX = cx
        trackpadFingerY = cy
        val last = trackpadTrail.lastOrNull()
        if (last == null || hypot((cx - last.x).toDouble(), (cy - last.y).toDouble()) >= dpF(2f)) {
            if (trackpadTrail.size >= 30) trackpadTrail.removeFirst()
            trackpadTrail.addLast(TrailPoint(cx, cy, now))
        }
        postInvalidateOnAnimation()
    }

    private fun exitTrackpad(immediate: Boolean = false) {
        val wasActive = trackpadActive
        trackpadActive = false
        if (wasActive || immediate) {
            animateChromeForTrackpad(hidden = false, immediate = immediate)
        }
        if (immediate) {
            trackpadProgress = 0f
            trackpadPulse = 0f
            trackpadStepDir = 0
            trackpadTrail.clear()
            invalidate()
        } else if (wasActive || trackpadProgress > 0.004f || trackpadTrail.isNotEmpty()) {
            trackpadLastFrameMs = SystemClock.uptimeMillis()
            postInvalidateOnAnimation()
        }
    }

    private fun colorWithAlpha(rgb: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(rgb), Color.green(rgb), Color.blue(rgb))

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (!trackpadActive && trackpadProgress <= 0.004f && trackpadTrail.isEmpty()) return

        val now = SystemClock.uptimeMillis()
        val dt = if (trackpadLastFrameMs == 0L) 16L else (now - trackpadLastFrameMs).coerceIn(4L, 34L)
        trackpadLastFrameMs = now

        trackpadProgress = if (trackpadActive) {
            (trackpadProgress + dt / 145f).coerceAtMost(1f)
        } else {
            (trackpadProgress - dt / 170f).coerceAtLeast(0f)
        }
        val follow = (dt * 0.030f).coerceIn(0.18f, 0.72f)
        trackpadOrbX += (trackpadFingerX - trackpadOrbX) * follow
        trackpadOrbY += (trackpadFingerY - trackpadOrbY) * follow
        trackpadPulse = (trackpadPulse - dt / 190f).coerceAtLeast(0f)

        val trailTtl = 280L
        while (trackpadTrail.isNotEmpty() && now - trackpadTrail.first().timeMs > trailTtl) {
            trackpadTrail.removeFirst()
        }

        val p = trackpadProgress
        if (p > 0.004f && width > 0 && height > 0) {
            val lightAccent = KeyboardAppearance.mix(appearance.accent or 0xff000000.toInt(), Color.WHITE, if (dark) 0.36f else 0.12f)
            val coreColor = if (dark) Color.WHITE else KeyboardAppearance.mix(appearance.accent or 0xff000000.toInt(), Color.BLACK, 0.25f)

            // 1. Subtle horizontal guide axis aligned smoothly with finger Y.
            val railMargin = dpF(24f)
            val railLeft = railMargin
            val railRight = (width - railMargin).coerceAtLeast(railLeft + 1f)
            val railY = trackpadOrbY
            trackpadGuidePaint.strokeWidth = maxOf(1f, dpF(0.65f))
            trackpadGuidePaint.shader = LinearGradient(
                railLeft, railY, railRight, railY,
                intArrayOf(
                    colorWithAlpha(coreColor, 0),
                    colorWithAlpha(coreColor, (44 * p).toInt()),
                    colorWithAlpha(lightAccent, (92 * p).toInt()),
                    colorWithAlpha(coreColor, (44 * p).toInt()),
                    colorWithAlpha(coreColor, 0)
                ),
                floatArrayOf(0f, 0.2f, 0.5f, 0.8f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawLine(railLeft, railY, railRight, railY, trackpadGuidePaint)

            // 2. Fluid tapered swipe trail following the finger movement.
            if (trackpadTrail.size >= 2) {
                var prev = trackpadTrail.first()
                for (i in 1 until trackpadTrail.size) {
                    val cur = trackpadTrail[i]
                    val age = (now - cur.timeMs).coerceIn(0L, trailTtl)
                    val life = (1f - age.toFloat() / trailTtl) * p
                    if (life > 0.02f) {
                        trackpadGlowPaint.color = colorWithAlpha(lightAccent, (90 * life * life).toInt())
                        trackpadGlowPaint.strokeWidth = dpF(20f) * life
                        canvas.drawLine(prev.x, prev.y, cur.x, cur.y, trackpadGlowPaint)

                        trackpadCorePaint.color = colorWithAlpha(coreColor, (168 * life).toInt())
                        trackpadCorePaint.strokeWidth = dpF(4.2f) * life
                        canvas.drawLine(prev.x, prev.y, cur.x, cur.y, trackpadCorePaint)
                    }
                    prev = cur
                }
            }

            // 3. Soft glowing orb + hairline ring + directional whisper chevrons at fingertip.
            val haloRadius = dpF(34f) + dpF(10f) * trackpadPulse
            trackpadOrbPaint.shader = RadialGradient(
                trackpadOrbX, trackpadOrbY, haloRadius,
                intArrayOf(
                    colorWithAlpha(lightAccent, ((115 + 55 * trackpadPulse) * p).toInt()),
                    colorWithAlpha(lightAccent, (36 * p).toInt()),
                    colorWithAlpha(lightAccent, 0)
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(trackpadOrbX, trackpadOrbY, haloRadius, trackpadOrbPaint)

            val ringRadius = dpF(12.5f) + dpF(3.2f) * trackpadPulse
            trackpadRingPaint.strokeWidth = maxOf(1f, dpF(0.85f))
            trackpadRingPaint.color = colorWithAlpha(coreColor, ((130 + 60 * trackpadPulse) * p).toInt())
            canvas.drawCircle(trackpadOrbX, trackpadOrbY, ringRadius, trackpadRingPaint)

            trackpadOrbPaint.shader = null
            trackpadOrbPaint.color = colorWithAlpha(coreColor, (220 * p).toInt())
            canvas.drawCircle(trackpadOrbX, trackpadOrbY, dpF(3.2f) + dpF(0.8f) * trackpadPulse, trackpadOrbPaint)

            val chevOffset = dpF(23f) + dpF(3f) * trackpadPulse
            val chevSize = dpF(4.2f)
            trackpadArrowPaint.strokeWidth = dpF(1.35f)
            val leftAlpha = ((if (trackpadStepDir < 0) 200 else 85) * p).toInt()
            val rightAlpha = ((if (trackpadStepDir > 0) 200 else 85) * p).toInt()
            trackpadArrowPaint.color = colorWithAlpha(coreColor, leftAlpha)
            val lx = trackpadOrbX - chevOffset
            canvas.drawLine(lx + chevSize, trackpadOrbY - chevSize, lx, trackpadOrbY, trackpadArrowPaint)
            canvas.drawLine(lx, trackpadOrbY, lx + chevSize, trackpadOrbY + chevSize, trackpadArrowPaint)
            trackpadArrowPaint.color = colorWithAlpha(coreColor, rightAlpha)
            val rx = trackpadOrbX + chevOffset
            canvas.drawLine(rx - chevSize, trackpadOrbY - chevSize, rx, trackpadOrbY, trackpadArrowPaint)
            canvas.drawLine(rx, trackpadOrbY, rx - chevSize, trackpadOrbY + chevSize, trackpadArrowPaint)
        }

        if (trackpadActive || trackpadProgress > 0.004f || trackpadTrail.isNotEmpty()) {
            postInvalidateOnAnimation()
        } else {
            trackpadLastFrameMs = 0L
        }
    }

    fun stop() {
        tiltSensor.stop()
        deleteRepeatDepth = 0
        cancelAllPointers()
        exitTrackpad(immediate = true)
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
        if (p.key.spec.value == "SPACE") {
            p.key.button.text = p.key.spec.label
            if (p.longPress || trackpadActive) exitTrackpad(immediate = immediateScaleReset)
        }
        if (overlayOwnerPid == p.pointerId) {
            overlayOwnerPid = -1
            hideOverlayViews(immediate = immediateScaleReset)
        }
    }

    private fun resolveVariants(key: KeySpec, upper: Boolean): List<String> {
        val allowed = !sensitive || key.hint != null || key.value in listOf("+", "-", ".", ",", "0", "*")
        return if (allowed) key.variants.map { if (upper) it.uppercase() else it } else emptyList()
    }

    fun render(rows: List<RowSpec>, shift: ShiftState, privateField: Boolean, vietnamese: Boolean = true) {
        stop(); removeAllViews()
        renderedKeys.clear(); footerGlassViews.clear(); keyRows.clear(); suggestionCells.clear()
        suggestionRowView = null; footerRowView = null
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
        if (!sensitive && prefs.getBoolean("suggestions", true) && rows.any { it.keys.firstOrNull()?.value == "q" }) addSuggestions()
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
                val variants = resolveVariants(key, upper)
                val symbol = when (key.value) {
                    "SHIFT" -> if (shift == ShiftState.LOCKED) "keyboard_capslock" else "arrow_upward"
                    "DELETE" -> "backspace"; "EMOJI" -> "mood"
                    "ENTER" -> if (key.label == "↵") "keyboard_return" else null
                    else -> null
                }
                val primaryAction = key.value == "ENTER" && key.label != "↵"
                val button: TextView = (if (symbol != null) MaterialIconView(context, symbol, if (key.value == "SHIFT") 26f else 23f) else KeyButtonView(context, key.hint)).apply {
                    text = shown
                    textSize = when {
                        key.value == "SPACE" -> 15f
                        primaryAction -> 15.5f
                        key.control -> 16f
                        numpad -> 28f
                        spec.heightFactor < 1f && key.value.length == 1 && key.value[0].isDigit() -> 18.5f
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
                rk.variants = resolveVariants(key, upper)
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
        val useShadow = appearance.liveGlass && !shiftActive && !primaryAction
        if (useShadow)
            button.setShadowLayer(dpF(1.1f), 0f, dpF(.4f), if (ink == Color.WHITE) Color.BLACK else Color.WHITE)
        else button.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
        if (button is KeyButtonView) button.hintShadow = useShadow
    }

    fun clipboard(items: List<ClipboardEntry>, pinned: Boolean, autoEnabled: Boolean, privateField: Boolean, busy: Boolean) {
        stop(); removeAllViews(); renderedKeys.clear(); footerGlassViews.clear(); keyRows.clear()
        suggestionRowView = null; footerRowView = null
        addView(ClipboardPanel(context, items, pinned, autoEnabled, privateField, busy) { emit(it) }, LayoutParams(-1, -2))
        addFooter(); syncTiltSensor()
    }
    fun quickActions() {
        stop(); removeAllViews(); renderedKeys.clear(); footerGlassViews.clear(); keyRows.clear()
        suggestionRowView = null; footerRowView = null
        addView(QuickActionsPanel(context, sensitive) { emit(it) }, LayoutParams(-1, -2))
        addFooter(); syncTiltSensor()
    }
    fun emoji() {
        stop(); removeAllViews(); renderedKeys.clear(); footerGlassViews.clear(); keyRows.clear()
        suggestionRowView = null; footerRowView = null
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
        footerRowView = footer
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
        val pad = dp(4f)
        val maxStripW = maxOf(dp(120f), width - dp(8f))
        val cellWidth = minOf(dp(40f), ((maxStripW - pad * 2) / values.size.coerceAtLeast(1)).coerceAtLeast(dp(28f)))
        val cellHeight = dp(48f)
        val stripW = cellWidth * values.size + pad * 2
        val stripH = cellHeight + pad * 2
        val keyLeft = rk.rowView.left + rk.button.left
        val keyTop = rk.rowView.top + rk.button.top
        val keyCenterX = keyLeft + rk.button.width / 2f
        val rawX = keyCenterX - stripW / 2f
        val minX = dpF(4f)
        val maxX = maxOf(minX, width - stripW - dpF(4f))
        val targetX = rawX.coerceIn(minX, maxX)
        val targetY = (keyTop + topMargin - stripH - dpF(6f)).coerceAtLeast(0f)

        // When the key sits near the right edge or the strip clamps leftward, place default
        // variant (index 0) on the right above the key so the user can smoothly slide left.
        variantReversed = values.size > 1 && (rawX > maxX || keyCenterX > width * 0.72f)
        variantStepPx = minOf(dp(34f), maxOf(dp(24f), (cellWidth * 0.85f).toInt()))
        val displayValues = if (variantReversed) values.asReversed() else values

        strip.removeAllViews()
        val cells = displayValues.map { value ->
            TextView(context).apply {
                text = value; textSize = if (cellWidth < dp(34f)) 19.5f else 22f
                gravity = Gravity.CENTER; includeFontPadding = false
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
                strip.addView(this, LayoutParams(cellWidth, cellHeight))
            }
        }
        variantCells = cells
        highlightVariant(selected)
        val lp = strip.layoutParams
        if (lp.width != stripW || lp.height != stripH) {
            lp.width = stripW; lp.height = stripH; strip.layoutParams = lp
        }

        previewBubble?.animate()?.cancel()
        previewBubble?.visibility = GONE
        strip.animate().cancel()
        strip.pivotX = (keyCenterX - targetX).coerceIn(0f, stripW.toFloat())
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
        val visualSelected = if (variantReversed) variantCells.lastIndex - selected else selected
        variantCells.forEachIndexed { idx, cell ->
            if (idx == visualSelected) {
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
        if (trackpadActive) return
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
                    "SPACE" -> if (!state.committed) {
                        state.lastX = state.currentX
                        state.accumX = 0f
                        state.lastDir = 0
                        haptic(btn)
                        btn.text = "↔"
                        enterTrackpad(state.currentX, state.currentY)
                    }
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
        val holdDelay = when {
            target.spec.value == "DELETE" -> deleteHoldDelayMs
            target.spec.value == "SPACE" -> spaceHoldDelayMs
            target.variants.isNotEmpty() -> variantHoldDelayMs
            else -> longPressTimeout
        }
        handler.postDelayed(hold, holdDelay)
    }

    private fun stepTrackpadCursor(x: Float, state: PointerState, btn: View) {
        val dx = x - state.lastX
        state.lastX = x
        if (dx == 0f) return
        val step = dpF(11.5f)
        // Reversal hysteresis eliminates micro-wobble jitter when thumb pauses or reverses.
        val reversing = state.lastDir != 0 && ((dx > 0f && state.lastDir < 0) || (dx < 0f && state.lastDir > 0))
        val threshold = if (reversing && abs(state.accumX) < dpF(4f)) step + dpF(4f) else step
        state.accumX += dx
        if (abs(state.accumX) < threshold) return
        var stepped = 0
        while (abs(state.accumX) >= step && stepped < 8) {
            val direction = if (state.accumX > 0f) 1 else -1
            state.accumX -= direction * step
            state.lastDir = direction
            move(direction)
            trackpadPulse = 1f
            trackpadStepDir = direction
            stepped++
        }
        if (stepped > 0) haptic(btn, HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun handlePointerMove(event: MotionEvent, index: Int) {
        val pid = event.getPointerId(index)
        val state = pointers[pid] ?: return
        if (state.cancelled || state.committed) return
        val x = event.getX(index)
        val y = event.getY(index)
        state.currentX = x
        state.currentY = y
        val btn = state.key.button
        val localX = (x - (state.key.rowView.left + btn.left)).coerceIn(0f, btn.width.toFloat())
        val localY = (y - (state.key.rowView.top + btn.top)).coerceIn(0f, btn.height.toFloat())
        btn.background?.setHotspot(localX, localY)

        if (state.key.spec.value == "SPACE" && state.longPress) {
            updateTrackpadPoint(x, y)
            stepTrackpadCursor(x, state, btn)
        } else if (state.longPress && state.key.variants.isNotEmpty()) {
            val delta = if (variantReversed) state.downX - x else x - state.downX
            val step = variantStepPx.coerceAtLeast(dp(24f))
            val next = (delta / step).toInt().coerceIn(0, state.key.variants.lastIndex)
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
        val keyValue = state.key.spec.value
        val held = state.longPress && (keyValue == "SPACE" || state.key.variants.isNotEmpty() || event.eventTime - state.downTime >= longPressTimeout)
        val chosenVariant = state.key.variants.getOrNull(state.chosen)
        val emitOutput = state.key.output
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
        var curX = 0f
        var curY = 0f
        var accumX = 0f
        var lastDir = 0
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
                    "SPACE" -> {
                        lastX = curX; accumX = 0f; lastDir = 0
                        haptic(button); button.text = "↔"
                        enterTrackpad(rk.rowView.left + button.left + button.width / 2f, rk.rowView.top + button.top + button.height / 2f)
                    }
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
            if (rk.spec.value == "SPACE") {
                button.text = rk.spec.label
                if (longPress || trackpadActive) exitTrackpad()
            }
            if (overlayOwnerPid == -2) { overlayOwnerPid = -1; hideOverlayViews() }
        }
        button.setOnTouchListener { _, event ->
            if (accessibility.isTouchExplorationEnabled) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    directCancel?.invoke(); directCancel = { cleanup() }
                    active = true; cancelled = false; longPress = false; chosen = 0; repeatCount = 0
                    downX = event.rawX; lastX = downX; curX = downX; downY = event.rawY; curY = downY
                    accumX = 0f; lastDir = 0
                    button.background?.setHotspot(event.x, event.y)
                    button.isPressed = true
                    animateKeyPress(button, true)
                    haptic(button)
                    if (rk.spec.value == "DELETE") { deleteRepeatDepth = 0; emit("DELETE", event.eventTime) }
                    else if (rk.spec.value.length == 1 && !sensitive) showPreview(rk, rk.output, -2)
                    val holdDelay = when {
                        rk.spec.value == "DELETE" -> deleteHoldDelayMs
                        rk.spec.value == "SPACE" -> spaceHoldDelayMs
                        rk.variants.isNotEmpty() -> variantHoldDelayMs
                        else -> longPressTimeout
                    }
                    handler.postDelayed(hold, holdDelay)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    button.background?.setHotspot(event.x, event.y)
                    curX = event.rawX; curY = event.rawY
                    if (active) {
                        if (rk.spec.value == "SPACE" && longPress) {
                            updateTrackpadPoint(rk.rowView.left + button.left + event.x, rk.rowView.top + button.top + event.y)
                            val dx = event.rawX - lastX
                            lastX = event.rawX
                            val step = dpF(11.5f)
                            val reversing = lastDir != 0 && ((dx > 0f && lastDir < 0) || (dx < 0f && lastDir > 0))
                            val threshold = if (reversing && abs(accumX) < dpF(4f)) step + dpF(4f) else step
                            accumX += dx
                            if (abs(accumX) >= threshold) {
                                var stepped = 0
                                while (abs(accumX) >= step && stepped < 8) {
                                    val direction = if (accumX > 0f) 1 else -1
                                    accumX -= direction * step
                                    lastDir = direction
                                    move(direction)
                                    trackpadPulse = 1f
                                    trackpadStepDir = direction
                                    stepped++
                                }
                                if (stepped > 0) haptic(button, HapticFeedbackConstants.CLOCK_TICK)
                            }
                        } else if (longPress && rk.variants.isNotEmpty()) {
                            val delta = if (variantReversed) downX - event.rawX else event.rawX - downX
                            val step = variantStepPx.coerceAtLeast(dp(24f))
                            val next = (delta / step).toInt().coerceIn(0, rk.variants.lastIndex)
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
                    val held = longPress && (rk.spec.value == "SPACE" || rk.variants.isNotEmpty() || event.eventTime - event.downTime >= longPressTimeout)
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
