package app.jarvis

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * A subdued, blurred-feeling gothic stained-glass backdrop for DOOM mode.
 * It is intentionally abstract: no character, lettering, throne, or symbols.
 */
class DoomBackdrop(private val density: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val boundsRect = RectF()

    private fun color(hex: String) = Color.parseColor(hex)

    override fun draw(canvas: Canvas) {
        val b: Rect = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return

        val save = canvas.save()
        canvas.translate(b.left.toFloat(), b.top.toFloat())
        boundsRect.set(0f, 0f, w, h)

        // Deep forest green glow, with the same near-black fade as the approved wallpaper.
        paint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(color("#020503"), color("#06170A"), color("#123D0B"), color("#071709"), Color.BLACK),
            floatArrayOf(0f, 0.28f, 0.55f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(boundsRect, paint)
        paint.shader = RadialGradient(
            w * 0.5f, h * 0.47f, w * 0.72f,
            intArrayOf(color("#663CFF12"), color("#2225A00B"), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(boundsRect, paint)
        paint.shader = null

        // Tall pointed arch: softened broad strokes beneath crisp, low-contrast lead lines.
        val arch = Path().apply {
            moveTo(w * 0.08f, h * 0.92f)
            lineTo(w * 0.08f, h * 0.34f)
            quadTo(w * 0.08f, h * 0.17f, w * 0.5f, h * 0.035f)
            quadTo(w * 0.92f, h * 0.17f, w * 0.92f, h * 0.34f)
            lineTo(w * 0.92f, h * 0.92f)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = w * 0.035f
        paint.color = color("#183E7417")
        canvas.drawPath(arch, paint)
        paint.strokeWidth = w * 0.012f
        paint.color = color("#663B9C20")
        canvas.drawPath(arch, paint)

        // Inner pointed panes.
        val inner = Path().apply {
            moveTo(w * 0.19f, h * 0.88f)
            lineTo(w * 0.19f, h * 0.36f)
            quadTo(w * 0.19f, h * 0.25f, w * 0.5f, h * 0.105f)
            quadTo(w * 0.81f, h * 0.25f, w * 0.81f, h * 0.36f)
            lineTo(w * 0.81f, h * 0.88f)
        }
        paint.strokeWidth = w * 0.018f
        paint.color = color("#553B9C20")
        canvas.drawPath(inner, paint)

        paint.style = Paint.Style.FILL
        val pane = Path().apply {
            moveTo(w * 0.5f, h * 0.11f)
            lineTo(w * 0.69f, h * 0.35f)
            lineTo(w * 0.5f, h * 0.57f)
            lineTo(w * 0.31f, h * 0.35f)
            close()
        }
        paint.shader = LinearGradient(
            w * 0.3f, h * 0.15f, w * 0.7f, h * 0.62f,
            intArrayOf(color("#223F9B12"), color("#5539C80D"), color("#223F9B12")),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawPath(pane, paint)
        paint.shader = null

        // Vertical glass divisions and a few angular lead seams.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = w * 0.009f
        paint.color = color("#553C8D20")
        listOf(0.19f, 0.34f, 0.5f, 0.66f, 0.81f).forEach { x ->
            canvas.drawLine(w * x, h * 0.28f, w * x, h * 0.88f, paint)
        }
        val seams = Path().apply {
            moveTo(w * 0.19f, h * 0.59f); lineTo(w * 0.34f, h * 0.72f)
            moveTo(w * 0.81f, h * 0.59f); lineTo(w * 0.66f, h * 0.72f)
            moveTo(w * 0.34f, h * 0.72f); lineTo(w * 0.5f, h * 0.57f); lineTo(w * 0.66f, h * 0.72f)
        }
        canvas.drawPath(seams, paint)

        // Soft central green-yellow light, kept deliberately dim.
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            w * 0.5f, h * 0.62f, w * 0.42f,
            intArrayOf(color("#3A8C1A08"), color("#183E8D0A"), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(boundsRect, paint)
        paint.shader = null

        // Black vignette around the perimeter and bottom.
        paint.shader = RadialGradient(
            w * 0.5f, h * 0.46f, w * 0.82f,
            intArrayOf(Color.TRANSPARENT, color("#88000402"), Color.BLACK),
            floatArrayOf(0.48f, 0.82f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(boundsRect, paint)
        paint.shader = null
        paint.shader = LinearGradient(
            0f, h * 0.68f, 0f, h,
            intArrayOf(Color.TRANSPARENT, color("#D9000201"), Color.BLACK),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(boundsRect, paint)
        paint.shader = null

        canvas.restoreToCount(save)
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
