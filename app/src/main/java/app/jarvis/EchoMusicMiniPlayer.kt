package app.jarvis

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaController
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.provider.Settings
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.os.Handler
import android.os.Looper

class EchoMusicMiniPlayer(context: Context) : LinearLayout(context) {
    private val title = TextView(context)
    private val artist = TextView(context)
    private val play = TextView(context)
    private var controller: MediaController? = null
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            refreshSession()
            handler.postDelayed(this, 1200L)
        }
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(7), dp(10), dp(7))
        setBackgroundColor(Color.rgb(15, 27, 52))
        val info = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        title.apply {
            text = "ECHO MUSIC"
            textSize = 11f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        artist.apply {
            text = "Tap to connect"
            textSize = 9f
            setTextColor(Color.LTGRAY)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        info.addView(title, LayoutParams(-1, -2))
        info.addView(artist, LayoutParams(-1, -2))
        val controls = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
        }
        controls.addView(control("‹") { send { skipToPrevious() } }, LayoutParams(dp(30), dp(32)))
        play.text = "▶"
        styleControl(play)
        play.setOnClickListener {
            val c = controller
            if (c == null) openOrRequestAccess() else {
                val state = c.playbackState?.state
                if (state == android.media.session.PlaybackState.STATE_PLAYING) c.transportControls.pause()
                else c.transportControls.play()
                refreshSession()
            }
        }
        controls.addView(play, LayoutParams(dp(34), dp(32)))
        controls.addView(control("›") { send { skipToNext() } }, LayoutParams(dp(30), dp(32)))
        val row = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(info, LayoutParams(0, -2, 1f))
            addView(controls, LayoutParams(-2, -2))
        }
        addView(row, LayoutParams(-1, -2))
        setOnClickListener { if (controller == null) openOrRequestAccess() else openEcho() }
        handler.post(refresh)
    }

    private fun control(label: String, action: () -> Unit) = TextView(context).apply {
        text = label
        styleControl(this)
        setOnClickListener { action() }
    }

    private fun styleControl(v: TextView) {
        v.gravity = Gravity.CENTER
        v.textSize = 19f
        v.setTextColor(Color.rgb(125, 190, 255))
        v.typeface = Typeface.DEFAULT_BOLD
        v.isClickable = true
    }

    private fun send(action: MediaController.TransportControls.() -> Unit) {
        val c = controller
        if (c == null) openOrRequestAccess()
        else runCatching { c.transportControls.action() }
            .onFailure { Toast.makeText(context, "EchoMusic playback control unavailable", Toast.LENGTH_SHORT).show() }
    }

    private fun refreshSession() {
        if (!EchoMediaListener.hasAccess(context)) {
            controller = null
            title.text = "ECHO MUSIC"
            artist.text = "Tap to enable media access"
            play.text = "▶"
            return
        }
        val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val sessions = runCatching {
            manager.getActiveSessions(ComponentName(context, EchoMediaListener::class.java))
        }.getOrDefault(emptyList())
        val active = sessions.firstOrNull {
            it.packageName.contains("echo", true) || it.packageName.contains("music", true)
        }
        controller = active
        if (active == null) {
            title.text = "ECHO MUSIC"
            artist.text = "Open EchoMusic to play"
            play.text = "▶"
            return
        }
        val metadata = active.metadata
        title.text = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: "EchoMusic"
        artist.text = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }
            ?: "Connected"
        play.text = if (active.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING) "Ⅱ" else "▶"
    }

    private fun openOrRequestAccess() {
        if (!EchoMediaListener.hasAccess(context)) {
            runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        } else openEcho()
    }

    private fun openEcho() {
        val pm = context.packageManager
        val packages = runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList())
        val pkg = packages.firstOrNull {
            val label = runCatching { pm.getApplicationLabel(it).toString() }.getOrDefault("")
            (label.contains("echo", true) && label.contains("music", true)) ||
                it.packageName.contains("echomusic", true)
        }?.packageName
        val launch = pkg?.let { pm.getLaunchIntentForPackage(it) }
        if (launch != null) context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        else Toast.makeText(context, "EchoMusic app not found", Toast.LENGTH_SHORT).show()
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

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
