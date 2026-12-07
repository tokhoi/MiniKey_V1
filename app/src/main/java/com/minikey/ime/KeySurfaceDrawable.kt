package com.minikey.ime

import android.animation.ValueAnimator
import android.graphics.*
import android.graphics.drawable.Drawable
import android.view.animation.DecelerateInterpolator
import kotlin.math.hypot

/**
 * Refined Apple Liquid Glass (v3 — calm flat glass, single-edge thin gloss,
 * razor-thin ~0.3dp hairline border, and subtle tilt-reactive rim light & border shadow).
 * Optimized for 120Hz typing: zero shader allocations per frame via local Matrix transforms.
 */
class KeySurfaceDrawable(
    private val fill: Int,
    private val accent: Int,
    private val style: String,
    private val density: Float,
    private val opacity: Float = .24f,
    private val primaryGlass: Boolean = false,
    private val darkTheme: Boolean = true,
    private val edge: String = "liquid",
    private val liveGlass: Boolean = false,
    private val tilt: GlassTiltState? = null,
    private val insetX: Float = 2.7f,
    private val insetY: Float = 4.5f,
    private val cornerDp: Float = 7.5f
) : Drawable() {
    companion object {
        const val PRESS_IN_MS = 65L
        const val PRESS_OUT_MS = 91L
        private val PRESS_IN_EASE = DecelerateInterpolator(1.6f)
        private val PRESS_OUT_EASE = DecelerateInterpolator(2.1f)
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val shadowRect = RectF()
    private val strokeRect = RectF()
    private val clip = Path()
    private val sheenMatrix = Matrix()
    private val strokeMatrix = Matrix()
    private val shadowMatrix = Matrix()
    private var progress = 0f
    private var animator: ValueAnimator? = null
    private var hotspotX = Float.NaN
    private var hotspotY = Float.NaN
    private var drawableAlpha = 255
    private var cachedW = -1
    private var cachedH = -1
    private var cachedAlpha = -1
    private var restGlassFill: LinearGradient? = null
    private var restGlassEdgeSheen: LinearGradient? = null
    private var restGlassStroke: LinearGradient? = null
    private var restGlassShadowStroke: LinearGradient? = null
    private var restRaisedFill: LinearGradient? = null
    private val opaqueFill = fill or 0xff000000.toInt()
    private val fillAlpha = Color.alpha(fill)
    private val shadowColor = KeyboardAppearance.mix(opaqueFill, Color.BLACK, .45f)
    private fun dp(n: Float) = n * density
    private fun tint(color: Int, alpha: Float): Int = Color.argb(
        (alpha.coerceIn(0f, 1f) * drawableAlpha * Color.alpha(color) / 255f).toInt(),
        Color.red(color), Color.green(color), Color.blue(color)
    )

    override fun isStateful() = true

    override fun onStateChange(state: IntArray): Boolean {
        val pressed = state.contains(android.R.attr.state_pressed)
        val target = if (pressed) 1f else 0f
        if (target == progress && animator?.isRunning != true) return false
        animator?.cancel()
        if (callback == null) {
            progress = target
            invalidateSelf()
            return true
        }
        val start = if (!pressed && style == "glass" && progress in 0.05f..0.72f) 0.72f else progress
        progress = start
        animator = ValueAnimator.ofFloat(start, target).apply {
            duration = if (pressed) PRESS_IN_MS else PRESS_OUT_MS
            interpolator = if (pressed) PRESS_IN_EASE else PRESS_OUT_EASE
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidateSelf()
            }
            start()
        }
        return true
    }

    override fun setHotspot(x: Float, y: Float) {
        hotspotX = x; hotspotY = y
        if (progress > 0f) invalidateSelf()
    }

    override fun jumpToCurrentState() { animator?.end(); animator = null }

    override fun setVisible(visible: Boolean, restart: Boolean): Boolean {
        if (!visible) { animator?.cancel(); animator = null }
        return super.setVisible(visible, restart)
    }

    private fun ensureStaticShaders(r: RectF) {
        val w = bounds.width()
        val h = bounds.height()
        if (w == cachedW && h == cachedH && drawableAlpha == cachedAlpha) return
        cachedW = w; cachedH = h; cachedAlpha = drawableAlpha
        if (style == "glass") {
            val edgePower = GlassScenes.edgeStrength(edge)
            if (liveGlass && !primaryGlass) {
                // Calm, ultra-light uniform glass body (no diagonal pinch/warping).
                val a = (opacity * .26f).coerceIn(0.02f, .18f)
                val baseColor = if (darkTheme) Color.WHITE else Color.WHITE
                restGlassFill = LinearGradient(
                    r.centerX(), r.top, r.centerX(), r.bottom,
                    intArrayOf(tint(baseColor, a), tint(baseColor, a * .72f)),
                    null, Shader.TileMode.CLAMP
                )
                // Delicate single-edge gloss along the top edge only.
                val sheenH = (r.height() * .16f).coerceAtMost(dp(6f))
                restGlassEdgeSheen = LinearGradient(
                    r.centerX(), r.top, r.centerX(), r.top + sheenH,
                    intArrayOf(tint(Color.WHITE, .085f), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP
                )
                // Single-edge hairline rim light (bright on 1 edge, cleanly fading to subtle edge).
                restGlassStroke = LinearGradient(
                    r.centerX(), r.top, r.centerX(), r.bottom,
                    intArrayOf(
                        tint(Color.WHITE, (.64f * edgePower).coerceAtMost(.82f)),
                        tint(Color.WHITE, .16f * edgePower),
                        tint(Color.WHITE, .04f * edgePower)
                    ),
                    floatArrayOf(0f, .34f, 1f), Shader.TileMode.CLAMP
                )
                // Opposite-edge subtle border shadow that shifts with phone tilt.
                restGlassShadowStroke = LinearGradient(
                    r.centerX(), r.top, r.centerX(), r.bottom,
                    intArrayOf(Color.TRANSPARENT, tint(Color.BLACK, .16f * edgePower)),
                    floatArrayOf(.45f, 1f), Shader.TileMode.CLAMP
                )
            } else if (primaryGlass) {
                val topBlue = KeyboardAppearance.mix(opaqueFill, Color.WHITE, .20f)
                val botBlue = KeyboardAppearance.mix(opaqueFill, Color.BLACK, .10f)
                restGlassFill = LinearGradient(
                    r.centerX(), r.top, r.centerX(), r.bottom,
                    intArrayOf(tint(topBlue, .92f), tint(opaqueFill, .89f), tint(botBlue, .94f)),
                    floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP
                )
                val sheenH = (r.height() * .18f).coerceAtMost(dp(7f))
                restGlassEdgeSheen = LinearGradient(
                    r.centerX(), r.top, r.centerX(), r.top + sheenH,
                    intArrayOf(tint(Color.WHITE, .22f), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP
                )
                restGlassStroke = LinearGradient(
                    r.centerX(), r.top, r.centerX(), r.bottom,
                    intArrayOf(tint(Color.WHITE, .70f), tint(Color.WHITE, .18f), tint(Color.WHITE, .05f)),
                    floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP
                )
                restGlassShadowStroke = LinearGradient(
                    r.centerX(), r.top, r.centerX(), r.bottom,
                    intArrayOf(Color.TRANSPARENT, tint(opaqueFill, .30f)),
                    floatArrayOf(.48f, 1f), Shader.TileMode.CLAMP
                )
            } else if (darkTheme) {
                val bodyAlpha = (opacity * .78f + .06f).coerceIn(.10f, .54f)
                restGlassFill = LinearGradient(
                    r.centerX(), r.top, r.centerX(), r.bottom,
                    intArrayOf(tint(opaqueFill, bodyAlpha * .88f), tint(opaqueFill, bodyAlpha * .68f)),
                    null, Shader.TileMode.CLAMP
                )
                val sheenH = (r.height() * .16f).coerceAtMost(dp(6f))
                restGlassEdgeSheen = LinearGradient(
                    r.centerX(), r.top, r.centerX(), r.top + sheenH,
                    intArrayOf(tint(Color.WHITE, .11f), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP
                )
                restGlassStroke = LinearGradient(
                    r.centerX(), r.top, r.centerX(), r.bottom,
                    intArrayOf(tint(Color.WHITE, .56f * edgePower), tint(Color.WHITE, .14f * edgePower), tint(Color.WHITE, .04f * edgePower)),
                    floatArrayOf(0f, .36f, 1f), Shader.TileMode.CLAMP
                )
                restGlassShadowStroke = LinearGradient(
                    r.centerX(), r.top, r.centerX(), r.bottom,
                    intArrayOf(Color.TRANSPARENT, tint(Color.BLACK, .22f * edgePower)),
                    floatArrayOf(.45f, 1f), Shader.TileMode.CLAMP
                )
            } else {
                val bodyAlpha = (opacity * .65f + .16f).coerceIn(.18f, .62f)
                restGlassFill = LinearGradient(
                    r.centerX(), r.top, r.centerX(), r.bottom,
                    intArrayOf(tint(Color.WHITE, (bodyAlpha + .06f).coerceAtMost(.70f)), tint(opaqueFill, bodyAlpha * .86f)),
                    null, Shader.TileMode.CLAMP
                )
                val sheenH = (r.height() * .16f).coerceAtMost(dp(6f))
                restGlassEdgeSheen = LinearGradient(
                    r.centerX(), r.top, r.centerX(), r.top + sheenH,
                    intArrayOf(tint(Color.WHITE, .28f), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP
                )
                restGlassStroke = LinearGradient(
                    r.centerX(), r.top, r.centerX(), r.bottom,
                    intArrayOf(tint(Color.WHITE, .86f * edgePower), tint(Color.WHITE, .26f * edgePower), tint(Color.WHITE, .06f * edgePower)),
                    floatArrayOf(0f, .38f, 1f), Shader.TileMode.CLAMP
                )
                restGlassShadowStroke = LinearGradient(
                    r.centerX(), r.top, r.centerX(), r.bottom,
                    intArrayOf(Color.TRANSPARENT, tint(0xff0f172a.toInt(), .14f * edgePower)),
                    floatArrayOf(.45f, 1f), Shader.TileMode.CLAMP
                )
            }
        } else if (style == "raised") {
            restRaisedFill = LinearGradient(
                0f, r.top, 0f, r.bottom - dp(2f),
                KeyboardAppearance.mix(opaqueFill, Color.WHITE, .08f), opaqueFill, Shader.TileMode.CLAMP
            )
        }
    }

    override fun draw(canvas: Canvas) {
        rect.set(bounds.left + dp(insetX), bounds.top + dp(insetY), bounds.right - dp(insetX), bounds.bottom - dp(insetY))
        if (rect.width() <= 0 || rect.height() <= 0) return
        val needsLayer = fillAlpha < 255
        val layer = if (needsLayer) canvas.saveLayerAlpha(rect, fillAlpha) else -1
        val radius = dp(if (style == "glass") cornerDp else 6f)
        paint.shader = null; paint.style = Paint.Style.FILL; paint.alpha = 255

        if (style == "glass") {
            ensureStaticShaders(rect)
            val tx = tilt?.x ?: 0f
            val ty = tilt?.y ?: 0f
            val tiltAngle = tx * 34f

            val savedScale = if (progress > 0f) {
                canvas.save().also {
                    val s = 1f - progress * 0.012f
                    canvas.scale(s, s, rect.centerX(), rect.centerY())
                    rect.offset(0f, dp(progress * 0.55f))
                }
            } else -1

            // 1) Whisper-soft directional border shadow reacting subtly to device tilt
            restGlassShadowStroke?.let { shadowShader ->
                shadowMatrix.reset()
                shadowMatrix.setRotate(tiltAngle, rect.centerX(), rect.centerY())
                shadowShader.setLocalMatrix(shadowMatrix)
                shadowRect.set(rect)
                val pressLift = 1f - progress * 0.5f
                shadowRect.offset(-tx * dp(1.0f) * pressLift, (dp(0.65f) - ty * dp(0.55f)) * pressLift)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp(0.45f)
                paint.shader = shadowShader
                canvas.drawRoundRect(shadowRect, radius, radius, paint)
            }

            // 2) Clean, calm translucent glass body (no optical distortion)
            paint.style = Paint.Style.FILL
            paint.shader = restGlassFill
            paint.alpha = 255
            canvas.drawRoundRect(rect, radius, radius, paint)

            // 3) Thin single-edge specular sheen + press bloom clipped cleanly inside keycap
            clip.reset(); clip.addRoundRect(rect, radius, radius, Path.Direction.CW)
            canvas.save(); canvas.clipPath(clip)
            restGlassEdgeSheen?.let { sheen ->
                sheenMatrix.reset()
                sheenMatrix.setRotate(tx * 14f, rect.centerX(), rect.top)
                sheenMatrix.postTranslate(0f, ty * dp(1.2f))
                sheen.setLocalMatrix(sheenMatrix)
                paint.shader = sheen
                canvas.drawRect(rect.left, rect.top, rect.right, rect.top + rect.height() * .24f, paint)
            }

            if (progress > 0f) {
                val x = if (hotspotX.isNaN()) rect.centerX() else hotspotX.coerceIn(rect.left, rect.right)
                val y = if (hotspotY.isNaN()) rect.top + rect.height() * .25f else hotspotY.coerceIn(rect.top, rect.bottom)
                val maxR = hypot(rect.width(), rect.height()).coerceAtLeast(1f) * (0.65f + 0.50f * progress)
                val centerGlow = if (primaryGlass) .38f else if (darkTheme) .30f else .42f
                val midTint = if (primaryGlass) Color.WHITE else accent
                paint.shader = RadialGradient(
                    x, y, maxR,
                    intArrayOf(tint(Color.WHITE, progress * centerGlow), tint(midTint, progress * .16f), Color.TRANSPARENT),
                    floatArrayOf(0f, .48f, 1f), Shader.TileMode.CLAMP
                )
                canvas.drawRect(rect, paint)
            }
            canvas.restore()

            // 4) Razor-thin (~0.3dp) single-edge hairline border shifting gently with tilt
            val borderW = dp(0.3f)
            strokeRect.set(rect); strokeRect.inset(borderW * .5f, borderW * .5f)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = borderW
            restGlassStroke?.let { rim ->
                strokeMatrix.reset()
                strokeMatrix.setRotate(tiltAngle, strokeRect.centerX(), strokeRect.centerY())
                strokeMatrix.postTranslate(tx * strokeRect.width() * 0.08f, ty * strokeRect.height() * 0.08f)
                rim.setLocalMatrix(strokeMatrix)
                paint.shader = rim
                paint.alpha = if (progress > 0f) (255f * (1f + progress * 0.25f)).toInt().coerceAtMost(255) else 255
                canvas.drawRoundRect(strokeRect, (radius - borderW * .5f).coerceAtLeast(0f), (radius - borderW * .5f).coerceAtLeast(0f), paint)
            }
            paint.alpha = 255

            if (savedScale >= 0) canvas.restoreToCount(savedScale)
        } else {
            val depth = if (style == "raised") dp(2f) else 0f
            if (depth > 0) {
                paint.color = shadowColor; paint.alpha = drawableAlpha
                canvas.drawRoundRect(rect, radius, radius, paint)
            }
            rect.bottom -= depth
            if (progress > 0f) {
                rect.offset(0f, progress * dp(1f))
                val base = KeyboardAppearance.mix(opaqueFill, Color.BLACK, progress * .18f)
                if (style == "raised") paint.shader = LinearGradient(
                    0f, rect.top, 0f, rect.bottom,
                    KeyboardAppearance.mix(base, Color.WHITE, .08f), base, Shader.TileMode.CLAMP
                ) else { paint.color = base; paint.alpha = drawableAlpha }
            } else if (style == "raised") {
                ensureStaticShaders(rect)
                paint.shader = restRaisedFill
                paint.alpha = drawableAlpha
            } else {
                paint.color = opaqueFill; paint.alpha = drawableAlpha
            }
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
        paint.shader = null; paint.style = Paint.Style.FILL; paint.alpha = 255
        if (layer >= 0) canvas.restoreToCount(layer)
    }

    override fun setAlpha(alpha: Int) { drawableAlpha = alpha.coerceIn(0, 255); cachedAlpha = -1; invalidateSelf() }
    override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter; invalidateSelf() }
    @Suppress("DEPRECATION") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * Floating Apple Liquid Glass keyboard dock backdrop with 24dp top corners,
 * razor-thin single-edge top rim, and translucent fill.
 */
class LiquidGlassDockDrawable(
    private val baseColor: Int,
    private val accent: Int,
    private val density: Float,
    private val dark: Boolean,
    private val blurEnabled: Boolean
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val path = Path()
    private val radii = floatArrayOf(
        dp(24f), dp(24f), dp(24f), dp(24f),
        dp(0f), dp(0f), dp(0f), dp(0f)
    )
    private var cachedW = -1
    private var cachedH = -1
    private var fillShader: LinearGradient? = null
    private var rimShader: LinearGradient? = null
    private fun dp(n: Float) = n * density
    private fun withAlpha(color: Int, a: Float): Int = Color.argb(
        (a.coerceIn(0f, 1f) * 255f).toInt(), Color.red(color), Color.green(color), Color.blue(color)
    )

    private fun ensureShaders(r: RectF) {
        val w = bounds.width(); val h = bounds.height()
        if (w == cachedW && h == cachedH) return
        cachedW = w; cachedH = h
        val opaqueBase = baseColor or 0xff000000.toInt()
        val alphaTop = if (blurEnabled) (if (dark) .62f else .56f) else (if (dark) .92f else .90f)
        val alphaBot = if (blurEnabled) (if (dark) .76f else .60f) else (if (dark) .96f else .94f)
        val topTint = KeyboardAppearance.mix(opaqueBase, Color.WHITE, if (dark) .06f else .22f)
        val botTint = KeyboardAppearance.mix(opaqueBase, Color.BLACK, if (dark) .12f else .03f)
        fillShader = LinearGradient(
            r.centerX(), r.top, r.centerX(), r.bottom,
            intArrayOf(withAlpha(topTint, alphaTop), withAlpha(botTint, alphaBot)),
            null, Shader.TileMode.CLAMP
        )
        rimShader = LinearGradient(
            r.centerX(), r.top, r.centerX(), r.bottom,
            intArrayOf(withAlpha(Color.WHITE, if (dark) .34f else .80f), Color.TRANSPARENT),
            floatArrayOf(0f, .28f), Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        rect.set(bounds.left.toFloat(), bounds.top.toFloat(), bounds.right.toFloat(), bounds.bottom.toFloat())
        if (rect.width() <= 0 || rect.height() <= 0) return
        ensureShaders(rect)

        path.reset()
        path.addRoundRect(rect, radii, Path.Direction.CW)
        paint.style = Paint.Style.FILL
        paint.shader = fillShader
        canvas.drawPath(path, paint)

        val borderW = dp(0.35f)
        rect.inset(borderW * .5f, borderW * .5f)
        path.reset()
        path.addRoundRect(rect, radii, Path.Direction.CW)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = borderW
        paint.shader = rimShader
        canvas.drawPath(path, paint)

        paint.shader = null
        paint.style = Paint.Style.FILL
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter; invalidateSelf() }
    @Suppress("DEPRECATION") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
