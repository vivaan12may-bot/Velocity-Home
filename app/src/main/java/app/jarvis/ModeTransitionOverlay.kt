package app.jarvis

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import kotlin.math.hypot

/**
 * One-second assistant-mode transition:
 * a green energy wave expands from the reactor, the new appearance is revealed,
 * then the light fades away to expose the new background and reactor colour.
 */
class ModeTransitionOverlay(
    activity: Activity,
    private val originX: Float,
    private val originY: Float
) : View(activity) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var waveProgress = 0f
    private var revealProgress = 0f

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val maxRadius = hypot(width.toFloat(), height.toFloat()) * 0.62f
        if (maxRadius <= 0f) return

        val radius = (maxRadius * waveProgress).coerceAtLeast(1f)
        val glow = (1f - revealProgress).coerceIn(0f, 1f)
        paint.shader = RadialGradient(
            originX,
            originY,
            radius,
            intArrayOf(
                Color.argb((105 * glow).toInt(), 75, 255, 35),
                Color.argb((145 * glow).toInt(), 55, 255, 15),
                Color.argb((45 * glow).toInt(), 30, 180, 10),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.70f, 0.90f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(originX, originY, radius, paint)
        paint.shader = null

        // A soft centre flash makes the wave visibly originate from the reactor.
        if (glow > 0f) {
            paint.shader = RadialGradient(
                originX,
                originY,
                (width.coerceAtMost(height) * 0.30f).coerceAtLeast(1f),
                intArrayOf(Color.argb((105 * glow).toInt(), 105, 255, 75), Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(originX, originY, (width.coerceAtMost(height) * 0.30f), paint)
            paint.shader = null
        }
    }

    fun play(onReveal: () -> Unit) {
        val wave = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 420L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                waveProgress = it.animatedValue as Float
                invalidate()
            }
        }
        wave.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                onReveal()
                ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 580L
                    interpolator = DecelerateInterpolator()
                    addUpdateListener {
                        revealProgress = it.animatedValue as Float
                        alpha = 1f - revealProgress
                        invalidate()
                    }
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            (parent as? ViewGroup)?.removeView(this@ModeTransitionOverlay)
                        }
                    })
                    start()
                }
            }
        })
        wave.start()
    }

    companion object {
        fun run(activity: Activity, anchor: View?, onReveal: () -> Unit) {
            val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return onReveal()
            val point = IntArray(2)
            val contentPoint = IntArray(2)
            if (anchor != null && anchor.isAttachedToWindow) anchor.getLocationOnScreen(point)
            else {
                point[0] = content.width / 2
                point[1] = content.height / 2
            }
            content.getLocationOnScreen(contentPoint)
            val x = if (anchor != null && anchor.isAttachedToWindow) {
                point[0] - contentPoint[0] + anchor.width / 2f
            } else content.width / 2f
            val y = if (anchor != null && anchor.isAttachedToWindow) {
                point[1] - contentPoint[1] + anchor.height / 2f
            } else content.height / 2f

            val overlay = ModeTransitionOverlay(activity, x, y)
            content.addView(
                overlay,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
            overlay.play(onReveal)
        }
    }
}
