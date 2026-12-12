package app.jarvis

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.text.DateFormat
import java.util.Date

/** Temporary on-device diagnostic screen for the cellular call-state receiver. */
class CallStateDiagnosticActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var stateView: TextView
    private lateinit var updatedView: TextView

    private val refreshTask = object : Runnable {
        override fun run() {
            refreshState()
            handler.postDelayed(this, 750L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val background = Color.rgb(10, 16, 30)
        val textColor = Color.rgb(235, 241, 255)
        val mutedColor = Color.rgb(155, 170, 195)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 56, 28, 32)
            setBackgroundColor(background)
        }

        fun text(value: String, size: Float, color: Int, bold: Boolean = false): TextView {
            return TextView(this).apply {
                this.text = value
                textSize = size
                setTextColor(color)
                gravity = Gravity.CENTER
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(0, 10, 0, 10)
            }
        }

        root.addView(text("JARVIS", 18f, mutedColor, true))
        root.addView(text("CALL DETECTION TEST", 24f, textColor, true))

        stateView = text("CHECKING…", 34f, textColor, true)
        val stateParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 44 }
        root.addView(stateView, stateParams)

        updatedView = text("Reading saved call state…", 14f, mutedColor)
        root.addView(updatedView)

        val refreshButton = Button(this).apply {
            this.text = "REFRESH NOW"
            setOnClickListener { refreshState() }
        }
        val buttonParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 28 }
        root.addView(refreshButton, buttonParams)

        val note = text(
            "Keep this screen open while testing. It checks the value saved by CallStateReceiver every 0.75 seconds.\n\nExpected: IDLE → RINGING → ACTIVE → IDLE.\n\nThis test checks call-state detection only; it does not access call audio.",
            14f,
            mutedColor
        )
        val noteParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 30 }
        root.addView(note, noteParams)

        setContentView(root)
        refreshState()
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(refreshTask)
        handler.post(refreshTask)
    }

    override fun onPause() {
        handler.removeCallbacks(refreshTask)
        super.onPause()
    }

    private fun refreshState() {
        val prefs = getSharedPreferences("jarvis_call_state", MODE_PRIVATE)
        val savedState = prefs.getString("state", null)
        val updatedAt = prefs.getLong("updated_at", 0L)

        val displayState = when (savedState) {
            "idle" -> "IDLE"
            "ringing" -> "RINGING"
            "active" -> "ACTIVE"
            null -> "NO STATE SAVED"
            else -> "UNKNOWN: $savedState"
        }

        stateView.text = displayState
        stateView.setTextColor(
            when (savedState) {
                "ringing" -> Color.rgb(255, 183, 77)
                "active" -> Color.rgb(105, 220, 145)
                "idle" -> Color.rgb(125, 190, 255)
                else -> Color.rgb(255, 120, 120)
            }
        )

        updatedView.text = if (updatedAt > 0L) {
            "Last saved: " + DateFormat.getDateTimeInstance().format(Date(updatedAt))
        } else {
            "No PHONE_STATE update has been saved yet."
        }
    }
}
