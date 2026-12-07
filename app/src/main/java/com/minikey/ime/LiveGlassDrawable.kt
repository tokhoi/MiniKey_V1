package com.minikey.ime

import android.graphics.*
import android.graphics.drawable.Drawable

/**
 * Optical hairline dock rim with zero opaque backdrop pixels.
 * Keeps lighting strictly to a single top edge with subtle tilt-reactive shift & drop shadow.
 */
class LiveGlassDrawable(
    private val density: Float,
    private val edge: String,
    private val tilt: GlassTiltState? = null
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val shadowRect = RectF()
    private val rimMatrix = Matrix()
    private val shadowMatrix = Matrix()
    private var opacity = 255
    private var cachedW = -1
    private var cachedH = -1
    private var cachedAlpha = -1
    private var rimShader: LinearGradient? = null
    private var shadowShader: LinearGradient? = null

    private fun ensureShaders(r: RectF) {
        val w = bounds.width(); val h = bounds.height()
        if (w == cachedW && h == cachedH && opacity == cachedAlpha) return
        cachedW = w; cachedH = h; cachedAlpha = opacity
        val strength = GlassScenes.edgeStrength(edge)
        val topAlpha = (opacity * .34f * strength).toInt().coerceIn(0, 255)
        val midAlpha = (opacity * .06f * strength).toInt().coerceIn(0, 255)
        // Strictly single-edge light: bright along top edge, tapering cleanly to transparent.
        rimShader = LinearGradient(
            r.centerX(), r.top, r.centerX(), r.bottom,
            intArrayOf(Color.argb(topAlpha, 255, 255, 255), Color.argb(midAlpha, 255, 255, 255), Color.TRANSPARENT),
            floatArrayOf(0f, .28f, .72f), Shader.TileMode.CLAMP
        )
        val shAlpha = (opacity * .12f * strength).toInt().coerceIn(0, 255)
        shadowShader = LinearGradient(
            r.centerX(), r.top, r.centerX(), r.bottom,
            intArrayOf(Color.TRANSPARENT, Color.argb(shAlpha, 0, 0, 0)),
            floatArrayOf(.58f, 1f), Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        rect.set(bounds.left + 3 * density, bounds.top + density, bounds.right - 3 * density, bounds.bottom - density)
        if (rect.width() <= 0 || rect.height() <= 0) return
        ensureShaders(rect)
        val radius = 22f * density
        val tx = tilt?.x ?: 0f
        val ty = tilt?.y ?: 0f
        val angle = tx * 24f

        // Subtle directional outer border shadow on opposite edge
        shadowShader?.let { shader ->
            shadowMatrix.reset()
            shadowMatrix.setRotate(angle, rect.centerX(), rect.centerY())
            shader.setLocalMatrix(shadowMatrix)
            shadowRect.set(rect)
            shadowRect.offset(-tx * 0.8f * density, (0.5f - ty * 0.4f) * density)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 0.45f * density
            paint.shader = shader
            canvas.drawRoundRect(shadowRect, radius, radius, paint)
        }

        // Ultra-thin (~0.3dp hairline) single-edge specular rim
        rimShader?.let { shader ->
            rimMatrix.reset()
            rimMatrix.setRotate(angle, rect.centerX(), rect.centerY())
            rimMatrix.postTranslate(tx * rect.width() * 0.06f, ty * rect.height() * 0.04f)
            shader.setLocalMatrix(rimMatrix)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 0.3f * density
            paint.shader = shader
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
        paint.shader = null
    }

    override fun setAlpha(alpha: Int) { opacity = alpha.coerceIn(0, 255); cachedAlpha = -1; invalidateSelf() }
    override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter; invalidateSelf() }
    @Suppress("DEPRECATION") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
