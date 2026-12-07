package com.minikey.ime

import android.app.AlertDialog
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.widget.*

/** Offline HSV plane + full RGB/alpha controls. No image or network access. */
object RgbColorPicker {
    fun show(context: Context, title: String, initial: Int, apply: (Int) -> Unit): AlertDialog {
        val dark = context.getSharedPreferences("offline_keyboard", 0).getBoolean("dark", true)
        val themed = android.view.ContextThemeWrapper(context,
            if (dark) android.R.style.Theme_Material_Dialog_Alert else android.R.style.Theme_Material_Light_Dialog_Alert)
        val ink = if (dark) Color.WHITE else Color.BLACK
        fun dp(n: Int) = (n * context.resources.displayMetrics.density + .5f).toInt()
        val body = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(8)) }
        val swatch = TextView(themed).apply { gravity = android.view.Gravity.CENTER; textSize = 18f; minHeight = dp(52) }
        body.addView(swatch)
        var color = initial
        var syncing = false
        val labels = mutableListOf<TextView>()
        val bars = mutableListOf<SeekBar>()
        val plane = ColorPlane(themed, initial) { value ->
            color = Color.argb(Color.alpha(color), Color.red(value), Color.green(value), Color.blue(value))
        }
        lateinit var refresh: () -> Unit
        plane.changed = { value ->
            color = Color.argb(Color.alpha(color), Color.red(value), Color.green(value), Color.blue(value))
            refresh()
        }
        body.addView(plane, LinearLayout.LayoutParams(-1, dp(168)))
        val hue = SeekBar(themed).apply {
            contentDescription = "Sắc màu"; max = 360
            progress = plane.hue.toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, user: Boolean) {
                    if (user) { plane.setHue(value.toFloat()); color = plane.colorWithAlpha(Color.alpha(color)); refresh() }
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        }
        body.addView(TextView(themed).apply { text = "Sắc màu"; setTextColor(ink) })
        body.addView(hue, LinearLayout.LayoutParams(-1, dp(40)))
        listOf("R • Đỏ", "G • Lục", "B • Lam", "Opacity").forEachIndexed { index, name ->
            val label = TextView(themed).apply { setTextColor(ink); textSize = 14f }
            labels += label; body.addView(label)
            val bar = SeekBar(themed).apply {
                contentDescription = name; max = if (index == 3) 100 else 255
                minHeight = dp(44)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar?, value: Int, user: Boolean) {
                        if (!user || syncing) return
                        color = Color.argb(if (index == 3) (value * 255 + 50) / 100 else Color.alpha(color),
                            if (index == 0) value else Color.red(color), if (index == 1) value else Color.green(color),
                            if (index == 2) value else Color.blue(color))
                        plane.setColor(color); refresh()
                    }
                    override fun onStartTrackingTouch(bar: SeekBar?) {}
                    override fun onStopTrackingTouch(bar: SeekBar?) {}
                })
            }
            bars += bar; body.addView(bar, LinearLayout.LayoutParams(-1, dp(40)))
        }
        refresh = {
            syncing = true
            val values = intArrayOf(Color.red(color), Color.green(color), Color.blue(color), (Color.alpha(color) * 100 + 127) / 255)
            values.forEachIndexed { i, v -> bars[i].progress = v; labels[i].text = listOf("R • Đỏ", "G • Lục", "B • Lam", "Opacity")[i] + ": " + v + if (i == 3) " %" else "" }
            hue.progress = plane.hue.toInt()
            // Composite the swatch over gray so transparent colors remain visible.
            val a = Color.alpha(color) / 255f
            val display = Color.rgb((Color.red(color) * a + 128 * (1 - a)).toInt(),
                (Color.green(color) * a + 128 * (1 - a)).toInt(), (Color.blue(color) * a + 128 * (1 - a)).toInt())
            swatch.background = GradientDrawable().apply { setColor(display); cornerRadius = dp(12).toFloat() }
            swatch.text = String.format("#%08X", color); swatch.setTextColor(KeyboardAppearance.ink(display))
            syncing = false
        }
        refresh()
        return AlertDialog.Builder(themed).setTitle(title).setView(ScrollView(themed).apply { addView(body) })
            .setNegativeButton("Hủy", null).setPositiveButton("Áp dụng") { _, _ -> apply(color) }.show()
    }
}

class ColorPlane(context: Context, initial: Int, var changed: (Int) -> Unit) : View(context) {
    private val hsv = FloatArray(3).apply { Color.colorToHSV(initial, this) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val hue get() = hsv[0]
    init { contentDescription = "Bảng màu: chạm để chọn độ bão hòa và độ sáng; có thể dùng thanh RGB bên dưới"; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES }
    fun setColor(color: Int) { Color.colorToHSV(color, hsv); invalidate() }
    fun setHue(hue: Float) { hsv[0] = hue; invalidate() }
    fun colorWithAlpha(alpha: Int) = Color.HSVToColor(alpha, hsv)
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return
        val hueColor = Color.HSVToColor(floatArrayOf(hsv[0], 1f, 1f))
        // Source-over in two passes works identically on hardware and software Canvas.
        paint.shader = LinearGradient(0f, 0f, width.toFloat(), 0f, Color.WHITE, hueColor, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null; paint.style = Paint.Style.STROKE; paint.strokeWidth = 3 * resources.displayMetrics.density
        paint.color = Color.BLACK; canvas.drawCircle(hsv[1] * width, (1 - hsv[2]) * height, 8 * resources.displayMetrics.density, paint)
        paint.strokeWidth = resources.displayMetrics.density; paint.color = Color.WHITE
        canvas.drawCircle(hsv[1] * width, (1 - hsv[2]) * height, 8 * resources.displayMetrics.density, paint)
        paint.style = Paint.Style.FILL
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP)) {
            parent?.requestDisallowInterceptTouchEvent(true)
            hsv[1] = (event.x / width.coerceAtLeast(1)).coerceIn(0f, 1f)
            hsv[2] = 1 - (event.y / height.coerceAtLeast(1)).coerceIn(0f, 1f)
            invalidate(); changed(Color.HSVToColor(hsv))
            if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
            return true
        }
        return event.actionMasked == MotionEvent.ACTION_CANCEL
    }
    override fun performClick(): Boolean { super.performClick(); return true }
}
