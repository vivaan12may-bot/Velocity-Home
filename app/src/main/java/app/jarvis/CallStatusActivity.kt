package app.jarvis

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.SpeechRecognizer
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Read-only live status for cellular-call detection and JARVIS readiness. */
class CallStatusActivity : Activity() {
    private val bg = Color.rgb(7, 15, 29)
    private val panel = Color.rgb(13, 27, 48)
    private val cyan = Color.rgb(110, 220, 255)
    private val green = Color.rgb(80, 220, 150)
    private val red = Color.rgb(255, 105, 115)
    private val muted = Color.rgb(135, 158, 190)
    private lateinit var body: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(24))
            setBackgroundColor(bg)
        }
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(body)
        })
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(refresh)
        refresh.run()
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    private fun render() {
        body.removeAllViews()
        body.addView(TextView(this).apply {
            text = "JARVIS"
            setTextColor(cyan)
            textSize = 26f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        })
        body.addView(TextView(this).apply {
            text = "CALL STATUS"
            setTextColor(muted)
            textSize = 12f
            letterSpacing = 0.18f
            setPadding(0, dp(2), 0, dp(22))
        })

        val call = CallState.read(this)
        val micAllowed = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val phoneAllowed = checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val recognizerAvailable = runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(this) }.getOrDefault(false)
        val serviceRunning = VoiceService.current != null

        status("CELLULAR CALL", when (call) {
            CallState.IDLE -> "IDLE"
            CallState.RINGING -> "RINGING"
            CallState.ACTIVE -> "ACTIVE"
        }, call != CallState.IDLE)
        status("JARVIS VOICE SERVICE", if (serviceRunning) "RUNNING" else "NOT RUNNING", serviceRunning)
        status("MICROPHONE PERMISSION", if (micAllowed) "ALLOWED" else "NOT ALLOWED", micAllowed)
        status("PHONE-STATE PERMISSION", if (phoneAllowed) "ALLOWED" else "NOT ALLOWED", phoneAllowed)
        status("OFFLINE SPEECH RECOGNIZER", if (recognizerAvailable) "AVAILABLE" else "UNAVAILABLE", recognizerAvailable)

        val ready = micAllowed && phoneAllowed && recognizerAvailable && serviceRunning
        status("CALL PHRASE READINESS", if (ready) "PREREQUISITES MET" else "NOT READY", ready)

        body.addView(TextView(this).apply {
            text = "This page reports Android permissions and recognizer availability. It cannot confirm that Android or the OPPO call system is allowing VELOCITY to capture microphone audio during a cellular call. Actual phrase detection still needs an on-device call test."
            setTextColor(muted)
            textSize = 12f
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, dp(18), 0, dp(14))
        })
        body.addView(row("BACK", "Return to settings") { finish() })
    }

    private fun status(title: String, value: String, okay: Boolean) {
        body.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(panel)
                cornerRadius = dp(9).toFloat()
                setStroke(dp(1), Color.argb(75, 110, 220, 255))
            }
            addView(TextView(this@CallStatusActivity).apply {
                text = title
                setTextColor(muted)
                textSize = 10f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            })
            addView(TextView(this@CallStatusActivity).apply {
                text = value
                setTextColor(if (okay) green else red)
                textSize = 16f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(0, dp(5), 0, 0)
            })
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
        })
    }

    private fun row(title: String, detail: String, action: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(13), dp(14), dp(13))
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(panel)
            cornerRadius = dp(9).toFloat()
            setStroke(dp(1), Color.argb(75, Color.red(cyan), Color.green(cyan), Color.blue(cyan)))
        }
        addView(TextView(this@CallStatusActivity).apply {
            text = title
            setTextColor(cyan)
            textSize = 14f
        })
        addView(TextView(this@CallStatusActivity).apply {
            text = detail
            setTextColor(muted)
            textSize = 11f
            setPadding(0, dp(4), 0, 0)
        })
        isClickable = true
        isFocusable = true
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
