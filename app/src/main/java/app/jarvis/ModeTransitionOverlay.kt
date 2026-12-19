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
 * One-second assistant-mode transition. Its expanding energy wave uses the
 * incoming AI's identity colour, then fades to reveal the new appearance.
 */
class ModeTransitionOverlay(
    activity: Activity,
    private val originX: Float,
    private val originY: Float,
    private val profile: AIProfile.Profile
) : View(activity) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var waveProgress = 0f
    private var revealProgress = 0f

    private val glowColors: IntArray
        get() = when (profile.id) {
            "friday" -> intArrayOf(
                Color.argb(105, 190, 255, 120),
                Color.argb(145, 57, 255, 20),
                Color.argb(45, 20, 150, 10),
                Color.TRANSPARENT
            )
            "jarvis" -> intArrayOf(
                Color.argb(105, 53, 208, 245),
                Color.argb(145, 0, 140, 255),
                Color.argb(45, 0, 72, 180),
                Color.TRANSPARENT
            )
            else -> {
                val c = profile.color
                intArrayOf(
                    Color.argb(105, Color.red(c), Color.green(c), Color.blue(c)),
                    Color.argb(145, Color.red(c), Color.green(c), Color.blue(c)),
                    Color.argb(45, Color.red(c) / 2, Color.green(c) / 2, Color.blue(c) / 2),
                    Color.TRANSPARENT
                )
            }
        }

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
        val colors = glowColors
        paint.shader = RadialGradient(
            originX,
            originY,
            radius,
            colors.map { color ->
                Color.argb((Color.alpha(color) * glow).toInt(), Color.red(color), Color.green(color), Color.blue(color))
            }.toIntArray(),
            floatArrayOf(0f, 0.70f, 0.90f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(originX, originY, radius, paint)
        paint.shader = null

        if (glow > 0f) {
            val core = profile.color
            paint.shader = RadialGradient(
                originX,
                originY,
                (width.coerceAtMost(height) * 0.30f).coerceAtLeast(1f),
                intArrayOf(
                    Color.argb((105 * glow).toInt(), Color.red(core), Color.green(core), Color.blue(core)),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(originX, originY, width.coerceAtMost(height) * 0.30f, paint)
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

            val overlay = ModeTransitionOverlay(activity, x, y, AIProfile.current(activity))
            content.addView(
                overlay,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
            overlay.play(onReveal)
        }
    }
}
