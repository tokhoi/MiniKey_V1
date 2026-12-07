package com.minikey.ime

import android.graphics.*
import android.graphics.drawable.Drawable
import kotlin.math.max

/** One cached backdrop for the whole keyboard; keycaps never blur their own layers. */
class GlassBackdropDrawable(private val appearance: KeyboardAppearance, private val density: Float,
    private val photo: Bitmap? = null) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private val clip = Path()
    private val ribbon = Path()
    private var width = -1
    private var height = -1
    private var base: Shader? = null
    private var photoShader: Shader? = null
    private var rim: Shader? = null
    private var glowOne: Shader? = null
    private var glowTwo: Shader? = null
    private var ribbonShader: Shader? = null
    private var globalAlpha = 255
    private fun dp(n: Float) = n * density
    private fun alpha(color: Int, a: Float) = Color.argb((a.coerceIn(0f, 1f) * 255).toInt(), Color.red(color), Color.green(color), Color.blue(color))
    private fun shaders() {
        if (width == bounds.width() && height == bounds.height()) return
        width = bounds.width(); height = bounds.height()
        val palette = GlassScenes.palette(appearance.scene)
        base = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, palette.colors, null, Shader.TileMode.CLAMP)
        if (photo != null) {
            val scale = max(rect.width() / photo.width, rect.height() / photo.height)
            photoShader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply {
                    setScale(scale, scale)
                    postTranslate(rect.left + (rect.width() - photo.width * scale) / 2,
                        rect.top + (rect.height() - photo.height * scale) / 2)
                })
            }
        }
        val strength = GlassScenes.edgeStrength(appearance.edge)
        rim = LinearGradient(rect.centerX(), rect.top, rect.centerX(), rect.bottom,
            intArrayOf(alpha(Color.WHITE, .68f * strength), alpha(Color.WHITE, .14f * strength), Color.TRANSPARENT),
            floatArrayOf(0f, .24f, .68f), Shader.TileMode.CLAMP)
        glowOne = RadialGradient(rect.left + rect.width() * .06f, rect.top + rect.height() * .04f,
            rect.width() * .6f, intArrayOf(alpha(palette.glow[0], .65f), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        glowTwo = RadialGradient(rect.right, rect.bottom, rect.width() * .8f,
            intArrayOf(alpha(palette.glow[1], .65f), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        ribbonShader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(Color.TRANSPARENT, alpha(palette.glow[2], .35f), alpha(palette.glow[1], .18f), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP)
        val x = rect.left; val y = rect.top; val w = rect.width(); val h = rect.height()
        ribbon.reset(); ribbon.moveTo(x - w * .1f, y + h * .58f)
        ribbon.cubicTo(x + w * .18f, y + h * .62f, x + w * .3f, y + h * .3f, x + w * .58f, y + h * .42f)
        ribbon.cubicTo(x + w * .8f, y + h * .56f, x + w, y + h * .32f, x + w * 1.1f, y + h * .25f)
        ribbon.lineTo(x + w * 1.1f, y + h * .8f)
        ribbon.cubicTo(x + w * .6f, y + h * .5f, x + w * .4f, y + h * .9f, x - w * .1f, y + h * .95f)
        ribbon.close()
    }
    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return
        rect.set(bounds.left + dp(3f), bounds.top + dp(1f), bounds.right - dp(3f), bounds.bottom - dp(1f))
        if (rect.width() <= 0 || rect.height() <= 0) return
        shaders()
        val layer = if (globalAlpha < 255) canvas.saveLayerAlpha(rect, globalAlpha) else canvas.save()
        val radius = dp(22f)
        clip.reset(); clip.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.clipPath(clip)
        paint.style = Paint.Style.FILL; paint.shader = photoShader ?: base
        canvas.drawRect(rect, paint)
        if (photo == null) {
            paint.shader = glowOne; canvas.drawRect(rect, paint)
            paint.shader = glowTwo; canvas.drawRect(rect, paint)
            paint.shader = ribbonShader; canvas.drawPath(ribbon, paint)
        }
        paint.shader = null; paint.color = alpha(appearance.background, .42f)
        canvas.drawRect(rect, paint)
        // Single-edge gentle sheen at the top edge, no warped diagonal glare.
        paint.shader = LinearGradient(rect.centerX(), rect.top, rect.centerX(), rect.top + rect.height() * .16f,
            intArrayOf(alpha(Color.WHITE, .07f), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        canvas.drawRect(rect.left, rect.top, rect.right, rect.top + rect.height() * .16f, paint)
        paint.shader = rim; paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(.35f)
        val inset = dp(.2f); rect.inset(inset, inset)
        canvas.drawRoundRect(rect, radius, radius, paint)
        canvas.restoreToCount(layer)
        paint.shader = null; paint.style = Paint.Style.FILL; paint.alpha = 255
    }
    override fun setAlpha(alpha: Int) { globalAlpha = alpha.coerceIn(0, 255); invalidateSelf() }
    override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter; invalidateSelf() }
    @Suppress("DEPRECATION") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
