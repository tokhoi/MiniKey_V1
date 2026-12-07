package com.minikey.ime

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.widget.TextView

/** Google Material Symbols Outlined, bundled subset; no network lookup at runtime. */
object MaterialIcons {
    private val codepoints = mapOf(
        "arrow_back" to "\ue5c4",
        "arrow_forward" to "\ue5c8",
        "arrow_upward" to "\ue5d8",
        "auto_awesome" to "\ue65f",
        "backspace" to "\ue14a",
        "check" to "\ue668",
        "close" to "\ue5cd",
        "content_copy" to "\ue14d",
        "content_cut" to "\ue14e",
        "content_paste" to "\ue14f",
        "delete" to "\ue92e",
        "expand_more" to "\ue5cf",
        "height" to "\uea16",
        "history" to "\ue8b3",
        "keyboard" to "\ue312",
        "keyboard_capslock" to "\ue318",
        "keyboard_hide" to "\ue31a",
        "keyboard_return" to "\ue31b",
        "language" to "\uea07",
        "mood" to "\uea22",
        "more_horiz" to "\ue5d3",
        "palette" to "\ue40a",
        "push_pin" to "\uf10d",
        "select_all" to "\ue162",
        "settings" to "\ue8b8",
        "timer" to "\ue425")
    @Volatile private var cached: Typeface? = null
    fun typeface(context: Context): Typeface = cached ?: context.resources.getFont(R.font.material_symbols_ui).also { cached = it }
    fun glyph(name: String): String = requireNotNull(codepoints[name]) { "Unknown Material Symbol" }
}
class MaterialIconView(context: Context, iconName: String, private val sizeDp: Float = 24f) : TextView(context) {
    var icon: String = iconName
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas: Canvas) {
        iconPaint.typeface = MaterialIcons.typeface(context)
        iconPaint.textSize = sizeDp * resources.displayMetrics.density
        iconPaint.color = currentTextColor
        iconPaint.textAlign = Paint.Align.CENTER
        val metrics = iconPaint.fontMetrics
        val glyph = MaterialIcons.glyph(icon)
        val baseline = height / 2f - (metrics.ascent + metrics.descent) / 2
        if (shadowRadius > 0f) {
            iconPaint.style = Paint.Style.STROKE
            iconPaint.strokeWidth = resources.displayMetrics.density * .65f
            iconPaint.color = shadowColor
            canvas.drawText(glyph, width / 2f, baseline, iconPaint)
        }
        iconPaint.style = Paint.Style.FILL
        iconPaint.color = currentTextColor
        iconPaint.setShadowLayer(shadowRadius, shadowDx, shadowDy, shadowColor)
        canvas.drawText(glyph, width / 2f, baseline, iconPaint)
    }
}
