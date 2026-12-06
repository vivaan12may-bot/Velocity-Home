package app.jarvis

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.Toast
import android.content.pm.PackageManager
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

internal class RadialLauncher(
    private val activity: Activity,
    private val host: FrameLayout,
    private val reactor: View,
    private val onActiveChanged: (Boolean) -> Unit,
    private val onMuteApp: (String, String, Drawable) -> Unit
) {
    private data class AppEntry(
        val label: String,
        val intent: Intent?,
        val icon: Drawable,
        val packageName: String? = null,
        var view: ImageView? = null,
        var pulseAnimator: ObjectAnimator? = null,
        var targetX: Float = 0f,
        var targetY: Float = 0f
    )

    private val handler = Handler(Looper.getMainLooper())
    private val density = activity.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(activity).scaledTouchSlop

    private var active = false
    private var closing = false
    private var normalScaleX = 1f
    private var normalScaleY = 1f
    private var downX = 0f
    private var downY = 0f
    private var downOnCore = false
    private var dragging = false
    private var downEntry: AppEntry? = null
    private var muteGestureHandled = false
    private var longPressRunnable: Runnable? = null

    private val entries = mutableListOf<AppEntry>()

    private fun dp(value: Int): Int = (value * density).toInt()

    private fun packageIntent(packageName: String): Intent? =
        runCatching {
            activity.packageManager.getLaunchIntentForPackage(packageName)
        }.getOrNull()

    private fun packageIcon(packageName: String): Drawable? =
        runCatching {
            activity.packageManager.getApplicationIcon(packageName)
        }.getOrNull()


    private fun actionEntry(label: String, intent: Intent): AppEntry {
        val icon = runCatching {
            val resolved = intent.resolveActivity(activity.packageManager)
            if (resolved != null) {
                activity.packageManager
                    .getActivityIcon(resolved)
            } else {
                activity.packageManager.defaultActivityIcon
            }
        }.getOrElse {
            activity.packageManager.defaultActivityIcon
        }

        val packageName = intent.resolveActivity(activity.packageManager)?.activityInfo?.packageName
        return AppEntry(label, intent, icon, packageName)
    }

    private fun packageEntry(
        label: String,
        packageName: String,
        fallback: Intent
    ): AppEntry {
        val launch = packageIntent(packageName) ?: fallback
        val icon = packageIcon(packageName) ?: runCatching {
            val resolved = launch.resolveActivity(activity.packageManager)
            if (resolved != null) activity.packageManager.getActivityIcon(resolved)
            else activity.packageManager.defaultActivityIcon
        }.getOrElse {
            activity.packageManager.defaultActivityIcon
        }

        return AppEntry(label, launch, icon, packageName)
    }

    private fun customIcon(resourceName: String): Drawable? =
        runCatching {
            val id = activity.resources.getIdentifier(
                resourceName,
                "drawable",
                activity.packageName
            )
            if (id != 0) activity.getDrawable(id) else null
        }.getOrNull()

    private fun customEntry(
        label: String,
        intent: Intent,
        iconName: String,
        fallbackPackage: String? = null
    ): AppEntry {
        val fallback = fallbackPackage?.let { packageIcon(it) }
            ?: activity.packageManager.defaultActivityIcon
        val packageName = fallbackPackage
            ?: intent.resolveActivity(activity.packageManager)?.activityInfo?.packageName
        return AppEntry(label, intent, customIcon(iconName) ?: fallback, packageName)
    }

    private fun buildEntries(): List<AppEntry> {
        val phonePackage = "com.google.android.dialer"
        val whatsappPackage = "com.whatsapp"
        val instagramPackage = "com.instagram.android"
        val googlePackage = "com.google.android.googlequicksearchbox"

        val phoneIntent = packageIntent(phonePackage) ?: Intent(Intent.ACTION_DIAL)
        val whatsappIntent = packageIntent(whatsappPackage)
            ?: Intent(Intent.ACTION_VIEW).apply {
                data = android.net.Uri.parse("https://wa.me/")
            }
        val cameraIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        val instagramIntent = packageIntent(instagramPackage)
            ?: Intent(Intent.ACTION_VIEW).apply {
                data = android.net.Uri.parse("https://www.instagram.com/")
            }
        val googleIntent = packageIntent(googlePackage)
            ?: Intent(Intent.ACTION_WEB_SEARCH)

        // Avoid scanning every installed app during each menu open; use Kite's known package.
        val kitePackage = "com.zerodha.kite3".takeIf { packageIntent(it) != null }
        val kiteIntent = kitePackage?.let { packageIntent(it) }
            ?: Intent(Intent.ACTION_VIEW).apply {
                data = android.net.Uri.parse("https://kite.zerodha.com/")
            }

        return listOf(
            customEntry("Phone", phoneIntent, "radial_phone", phonePackage),
            customEntry("WhatsApp", whatsappIntent, "radial_whatsapp", whatsappPackage),
            customEntry("Camera", cameraIntent, "radial_camera"),
            customEntry("Instagram", instagramIntent, "radial_instagram", instagramPackage),
            customEntry("Google", googleIntent, "radial_google", googlePackage),
            customEntry("Kite", kiteIntent, "radial_kite", kitePackage)
        )
    }
    fun open() {
        if (active) return

        if (host.width <= 0 || host.height <= 0) {
            host.post { open() }
            return
        }

        entries.clear()
        entries.addAll(buildEntries())

        active = true
        onActiveChanged(true)

        val centerX = host.width / 2f
        val centerY = host.height / 2f
        val radius = dp(112).toFloat()
        val bubbleSize = dp(65)

        // Keep the Reactor's continuous orbit/pulse animation running while the menu opens.
        normalScaleX = reactor.scaleX
        normalScaleY = reactor.scaleY

        entries.forEachIndexed { index, entry ->
            val angle = Math.toRadians(-90.0 + index * 60.0)

            entry.targetX = (radius * cos(angle)).toFloat()
            entry.targetY = (radius * sin(angle)).toFloat()

            val bubble = ImageView(activity).apply {
                setImageDrawable(entry.icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(0, 0, 0, 0)
                background = null
                alpha = 0f
                contentDescription = entry.label

                layoutParams = FrameLayout.LayoutParams(
                    bubbleSize,
                    bubbleSize,
                    Gravity.CENTER
                )

                translationX = 0f
                translationY = 0f
            }

            entry.view = bubble
            host.addView(bubble)

            bubble.animate()
                .translationX(entry.targetX)
                .translationY(entry.targetY)
                .alpha(0.92f)
                .setStartDelay(0L)
                .setDuration(95L)
                .setInterpolator(DecelerateInterpolator(1.4f))
                .withEndAction {
                    if (active && entry.view === bubble) {
                        startPulse(entry, bubble)
                    }
                }
                .start()
        }
    }

    private fun startPulse(entry: AppEntry, bubble: ImageView) {
        entry.pulseAnimator?.cancel()

        val pulseIndex = entries.indexOf(entry).coerceAtLeast(0)

        val pulse = ObjectAnimator.ofFloat(
            bubble,
            View.ALPHA,
            0.55f,
            0.92f
        ).apply {
            duration = 720L
            startDelay = pulseIndex * 110L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = android.view.animation.AccelerateDecelerateInterpolator()
        }

        entry.pulseAnimator = pulse
        pulse.start()
    }
    fun close() {
        if (!active) return

        active = false
        closing = true
        cancelLongPress()

        entries.forEachIndexed { index, entry ->
            val bubble = entry.view ?: return@forEachIndexed

            entry.pulseAnimator?.cancel()
            entry.pulseAnimator = null
            bubble.animate().cancel()
            bubble.animate()
                .translationX(0f)
                .translationY(0f)
                .alpha(0f)
                .setStartDelay(0L)
                .setDuration(150)
                .withEndAction {
                    host.removeView(bubble)
                }
                .start()
        }

        entries.clear()

        reactor.animate().cancel()
        reactor.animate()
            .scaleX(normalScaleX)
            .scaleY(normalScaleY)
            .setDuration(320)
            .setInterpolator(DecelerateInterpolator(1.6f))
            .start()

        handler.postDelayed({
            closing = false
            onActiveChanged(false)
        }, 170L)
    }

    private fun cancelLongPress() {
        longPressRunnable?.let(handler::removeCallbacks)
        longPressRunnable = null
    }

    private fun scheduleLongPress() {
        cancelLongPress()

        val runnable = Runnable {
            if (active) close()
        }

        longPressRunnable = runnable
        handler.postDelayed(runnable, 550L)
    }

    private fun hitEntry(x: Float, y: Float): AppEntry? {
        val centerX = host.width / 2f
        val centerY = host.height / 2f
        val hitRadius = dp(37).toFloat()

        return entries.firstOrNull { entry ->
            val dx = x - (centerX + entry.targetX)
            val dy = y - (centerY + entry.targetY)
            dx * dx + dy * dy <= hitRadius * hitRadius
        }
    }

    private fun launch(entry: AppEntry) {
        val intent = entry.intent

        close()

        if (intent == null) {
            Toast.makeText(
                activity,
                "${entry.label} isn't installed",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        handler.postDelayed({
            runCatching {
                activity.startActivity(intent)
            }.onFailure {
                Toast.makeText(
                    activity,
                    "Couldn't open ${entry.label}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }, 120L)
    }

    fun onRootTouch(
        event: MotionEvent,
        hostLocation: IntArray
    ): Boolean {
        if (!active) return closing

        val x = event.rawX - hostLocation[0]
        val y = event.rawY - hostLocation[1]

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = x
                downY = y
                dragging = false
                downEntry = hitEntry(x, y)
                muteGestureHandled = false

                val centerX = host.width / 2f
                val centerY = host.height / 2f
                val coreRadius = dp(78).toFloat()

                val dx = x - centerX
                val dy = y - centerY

                downOnCore = dx * dx + dy * dy <= coreRadius * coreRadius

                scheduleLongPress()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val moveX = x - downX
                val moveY = y - downY
                val moved = sqrt(moveX * moveX + moveY * moveY)

                if (moved > touchSlop) {
                    cancelLongPress()
                }

                val moveX = x - downX
                val moveY = y - downY
                val selectedAtDown = downEntry
                if (!muteGestureHandled && selectedAtDown?.packageName != null &&
                    moveX > dp(54) && moveX > kotlin.math.abs(moveY) * 1.2f
                ) {
                    onMuteApp(selectedAtDown.label, selectedAtDown.packageName!!, selectedAtDown.icon)
                    muteGestureHandled = true
                    dragging = true
                }

                if (downOnCore && moved > dp(20)) {
                    dragging = true
                }

                if (dragging && downEntry == null) {
                    hitEntry(x, y)?.let { launch(it) }
                }

                return true
            }

            MotionEvent.ACTION_UP -> {
                cancelLongPress()

                if (!dragging) {
                    val selected = hitEntry(x, y)

                    if (selected != null) {
                        launch(selected)
                    } else {
                        val centerX = host.width / 2f
                        val centerY = host.height / 2f
                        val dx = x - centerX
                        val dy = y - centerY
                        val closeRadius = dp(88).toFloat()

                        if (dx * dx + dy * dy <= closeRadius * closeRadius) {
                            close()
                        }
                    }
                }

                downOnCore = false
                dragging = false
                downEntry = null
                muteGestureHandled = false
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelLongPress()
                downOnCore = false
                dragging = false
                downEntry = null
                muteGestureHandled = false
                return true
            }
        }

        return true
    }
}


