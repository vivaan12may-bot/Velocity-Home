package app.jarvis

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.math.max
import kotlin.math.min

/**
 * EchoMusic-inspired home widget. Uses Android's active media session for real playback controls.
 * Artwork supplies the widget's accent/background colour when available.
 */
class EchoMusicMiniPlayer(context: Context) : LinearLayout(context) {
    private val artwork = ImageView(context)
    private val title = TextView(context)
    private val artist = TextView(context)
    private val previous = ImageView(context)
    private val playPause = ImageView(context)
    private val next = ImageView(context)
    private var controller: MediaController? = null
    private var currentArtwork: Bitmap? = null
    private var launchRequestedAt = 0L
    private var autoPlayWhenSessionAppears = false
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            refreshSession()
            handler.postDelayed(this, 900L)
        }
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(9), dp(8), dp(8), dp(8))
        minimumHeight = dp(70)
        background = rounded(Color.rgb(29, 38, 61), dp(22).toFloat())

        artwork.scaleType = ImageView.ScaleType.CENTER_CROP
        artwork.background = rounded(Color.rgb(53, 64, 91), dp(15).toFloat())
        artwork.clipToOutline = true
        artwork.setImageDrawable(RecordIcon(RecordIcon.Kind.MUSIC, Color.WHITE))
        addView(artwork, LayoutParams(dp(48), dp(48)))

        val info = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(9), 0, dp(4), 0)
        }
        title.apply {
            text = "EchoMusic"
            textSize = 12.5f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        artist.apply {
            text = "Tap to open"
            textSize = 10f
            setTextColor(Color.rgb(220, 225, 237))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        info.addView(title, LayoutParams(-1, -2))
        info.addView(artist, LayoutParams(-1, -2))
        addView(info, LayoutParams(0, -1, 1f))

        val controls = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
        }
        styleButton(previous, RecordIcon.Kind.PREVIOUS, 23)
        styleButton(playPause, RecordIcon.Kind.PLAY, 29)
        styleButton(next, RecordIcon.Kind.NEXT, 23)
        controls.addView(previous, LayoutParams(dp(30), dp(38)))
        controls.addView(playPause, LayoutParams(dp(36), dp(42)))
        controls.addView(next, LayoutParams(dp(30), dp(38)))
        addView(controls, LayoutParams(-2, -1))

        previous.setOnClickListener { control { skipToPrevious() } }
        next.setOnClickListener { control { skipToNext() } }
        playPause.setOnClickListener {
            val c = controller
            if (c == null) launchEchoForPlayback()
            else {
                val state = c.playbackState?.state
                runCatching {
                    if (state == android.media.session.PlaybackState.STATE_PLAYING ||
                        state == android.media.session.PlaybackState.STATE_BUFFERING
                    ) c.transportControls.pause() else c.transportControls.play()
                }.onFailure { launchEchoForPlayback() }
                handler.postDelayed(refresh, 250L)
            }
        }
        setOnClickListener { if (controller == null) launchEchoForPlayback() else openEcho() }
        handler.post(refresh)
    }

    private fun styleButton(view: ImageView, kind: RecordIcon.Kind, size: Int) {
        view.setImageDrawable(RecordIcon(kind, Color.WHITE))
        view.scaleType = ImageView.ScaleType.CENTER_INSIDE
        view.setPadding(dp(3), dp(3), dp(3), dp(3))
        view.contentDescription = when (kind) {
            RecordIcon.Kind.PREVIOUS -> "Previous track"
            RecordIcon.Kind.NEXT -> "Next track"
            RecordIcon.Kind.PLAY -> "Play or pause EchoMusic"
            else -> "EchoMusic control"
        }
        view.isClickable = true
        view.isFocusable = true
    }

    private fun control(action: MediaController.TransportControls.() -> Unit) {
        val c = controller
        if (c == null) {
            launchEchoForPlayback()
            return
        }
        runCatching { c.transportControls.action() }
            .onFailure { launchEchoForPlayback() }
    }

    private fun refreshSession() {
        if (!EchoMediaListener.hasAccess(context)) {
            controller = null
            title.text = "EchoMusic"
            artist.text = "Tap to enable media access"
            playPause.setImageDrawable(RecordIcon(RecordIcon.Kind.PLAY, Color.WHITE))
            return
        }
        val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val sessions = runCatching {
            manager.getActiveSessions(ComponentName(context, EchoMediaListener::class.java))
        }.getOrDefault(emptyList())
        // Match EchoMusic by app label/package; do not accidentally bind another music player.
        val echoPackage = findEchoPackage()
        val active = sessions.firstOrNull { session ->
            echoPackage != null && session.packageName == echoPackage
        } ?: sessions.firstOrNull { it.packageName.contains("echomusic", true) }
        controller = active
        if (active == null) {
            title.text = "EchoMusic"
            artist.text = if (System.currentTimeMillis() - launchRequestedAt < 12_000L)
                "Starting playback…" else "Tap to open and play"
            playPause.setImageDrawable(RecordIcon(RecordIcon.Kind.PLAY, Color.WHITE))
            return
        }
        if (autoPlayWhenSessionAppears) {
            autoPlayWhenSessionAppears = false
            runCatching { active.transportControls.play() }
        }
        val metadata = active.metadata
        title.text = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: "EchoMusic"
        artist.text = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }
            ?: "Now playing"
        val art = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART) 
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        if (art !== currentArtwork) {
            currentArtwork = art
            if (art != null) {
                artwork.setImageBitmap(art)
                applyArtworkColour(art)
            } else {
                artwork.setImageDrawable(RecordIcon(RecordIcon.Kind.MUSIC, Color.WHITE))
                background = rounded(Color.rgb(29, 38, 61), dp(22).toFloat())
            }
        }
        val state = active.playbackState?.state
        val playing = state == android.media.session.PlaybackState.STATE_PLAYING ||
            state == android.media.session.PlaybackState.STATE_BUFFERING
        playPause.setImageDrawable(RecordIcon(if (playing) RecordIcon.Kind.PAUSE else RecordIcon.Kind.PLAY, Color.WHITE))
        playPause.contentDescription = if (playing) "Pause EchoMusic" else "Play EchoMusic"
    }

    private fun applyArtworkColour(bitmap: Bitmap) {
        runCatching {
            val xStep = max(1, bitmap.width / 18)
            val yStep = max(1, bitmap.height / 18)
            var red = 0L; var green = 0L; var blue = 0L; var count = 0L
            for (y in 0 until bitmap.height step yStep) for (x in 0 until bitmap.width step xStep) {
                val pixel = bitmap.getPixel(x, y)
                if (Color.alpha(pixel) > 100) {
                    red += Color.red(pixel); green += Color.green(pixel); blue += Color.blue(pixel); count++
                }
            }
            if (count > 0) {
                val r = (red / count).toInt()
                val g = (green / count).toInt()
                val b = (blue / count).toInt()
                // Deepened colour keeps white metadata and controls readable.
                val bg = Color.rgb((r * .42f).toInt(), (g * .42f).toInt(), (b * .42f).toInt())
                background = rounded(bg, dp(22).toFloat())
                playPause.background = rounded(Color.argb(60, 255, 255, 255), dp(13).toFloat())
            }
        }
    }

    private fun launchEchoForPlayback() {
        if (!EchoMediaListener.hasAccess(context)) {
            runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return
        }
        launchRequestedAt = System.currentTimeMillis()
        autoPlayWhenSessionAppears = true
        openEcho()
        // The session is polled until EchoMusic registers; then the real session receives PLAY.
        // Android may bring EchoMusic forward when its UI must be launched (see platform limits).
        handler.postDelayed(refresh, 400L)
    }

    private fun openEcho() {
        val pkg = findEchoPackage()
        val launch = pkg?.let { context.packageManager.getLaunchIntentForPackage(it) }
        if (launch != null) context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        else Toast.makeText(context, "EchoMusic app not found", Toast.LENGTH_SHORT).show()
    }

    private fun findEchoPackage(): String? {
        val pm = context.packageManager
        return runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList()).firstOrNull {
            val label = runCatching { pm.getApplicationLabel(it).toString() }.getOrDefault("")
            (label.contains("echo", true) && label.contains("music", true)) ||
                it.packageName.contains("echomusic", true)
        }?.packageName
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        handler.removeCallbacks(refresh)
        handler.post(refresh)
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(refresh)
        super.onDetachedFromWindow()
    }

    private fun rounded(color: Int, radius: Float) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(color)
        cornerRadius = radius
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    /** Draws standard media symbols as Android Drawables, not text glyphs. */
    private class RecordIcon(private val kind: Kind, private val colour: Int) : Drawable() {
        enum class Kind { MUSIC, PREVIOUS, PLAY, PAUSE, NEXT }
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colour
            style = Paint.Style.FILL
            strokeWidth = 2.8f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        override fun draw(canvas: Canvas) {
            val b = bounds
            val w = b.width().toFloat()
            val h = b.height().toFloat()
            val cx = b.exactCenterX()
            val cy = b.exactCenterY()
            val unit = min(w, h) * .34f
            when (kind) {
                Kind.PLAY -> {
                    val p = Path().apply {
                        moveTo(cx - unit * .65f, cy - unit)
                        lineTo(cx + unit, cy)
                        lineTo(cx - unit * .65f, cy + unit)
                        close()
                    }
                    canvas.drawPath(p, paint)
                }
                Kind.PAUSE -> {
                    val bar = unit * .42f
                    canvas.drawRoundRect(RectF(cx - unit, cy - unit, cx - unit + bar, cy + unit), bar * .2f, bar * .2f, paint)
                    canvas.drawRoundRect(RectF(cx + unit - bar, cy - unit, cx + unit, cy + unit), bar * .2f, bar * .2f, paint)
                }
                Kind.PREVIOUS, Kind.NEXT -> {
                    val direction = if (kind == Kind.PREVIOUS) -1f else 1f
                    val p = Path().apply {
                        moveTo(cx + direction * unit, cy - unit)
                        lineTo(cx - direction * unit * .65f, cy)
                        lineTo(cx + direction * unit, cy + unit)
                        close()
                    }
                    canvas.drawPath(p, paint)
                    val x = cx - direction * unit * .72f
                    canvas.drawRoundRect(RectF(x - 1.5f, cy - unit, x + 1.5f, cy + unit), 1.5f, 1.5f, paint)
                }
                Kind.MUSIC -> {
                    val p = Path().apply {
                        moveTo(cx - unit * .5f, cy - unit * .65f)
                        lineTo(cx + unit * .65f, cy - unit)
                        lineTo(cx + unit * .65f, cy + unit * .35f)
                        lineTo(cx - unit * .5f, cy + unit * .65f)
                        close()
                    }
                    canvas.drawPath(p, paint)
                    canvas.drawCircle(cx - unit * .55f, cy + unit * .8f, unit * .28f, paint)
                    canvas.drawCircle(cx + unit * .6f, cy + unit * .5f, unit * .28f, paint)
                }
            }
        }
        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter }
        override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    }
}
