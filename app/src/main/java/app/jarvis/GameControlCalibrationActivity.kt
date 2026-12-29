package app.jarvis

import android.app.Activity
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

/**
 * User calibration screen. The screenshot is captured by the accessibility service
 * before this activity opens; taps on it save real, user-selected control positions.
 */
class GameControlCalibrationActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var image: ImageView
    private lateinit var packageNameForMap: String
    private var selectedControl = "joystick_center"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        packageNameForMap = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        val screenshotPath = intent.getStringExtra(EXTRA_SCREENSHOT).orEmpty()
        if (packageNameForMap.isBlank() || screenshotPath.isBlank() || !File(screenshotPath).isFile) {
            finish()
            return
        }
        val bitmap = BitmapFactory.decodeFile(screenshotPath)
        if (bitmap == null) {
            finish()
            return
        }

        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF080D16.toInt())
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val title = TextView(this).apply {
            text = "GAME CONTROL CALIBRATION"
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 16f
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            setTextColor(0xFFB8C7D9.toInt())
            textSize = 12f
            gravity = Gravity.CENTER
            text = "Select a control below, then tap its exact position on the screenshot."
            setPadding(0, dp(6), 0, dp(8))
        }
        root.addView(title, LinearLayout.LayoutParams(-1, dp(32)))
        root.addView(status, LinearLayout.LayoutParams(-1, -2))

        val controls = listOf(
            "joystick_center", "move_left", "move_right", "move_up", "move_down", "jump", "boost", "accelerate", "brake", "gear_up", "gear_down"
        )
        val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        controls.forEach { control ->
            val button = Button(this).apply {
                text = control.replace('_', ' ').uppercase()
                textSize = 10f
                isAllCaps = false
                setOnClickListener {
                    selectedControl = control
                    status.text = "Selected: ${control.replace('_', ' ').uppercase()} — tap its position below."
                }
            }
            strip.addView(button, LinearLayout.LayoutParams(-2, dp(46)).apply {
                marginEnd = dp(4)
            })
        }
        val horizontal = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(strip)
        }
        root.addView(horizontal, LinearLayout.LayoutParams(-1, dp(50)))

        image = ImageView(this).apply {
            setImageBitmap(bitmap)
            scaleType = ImageView.ScaleType.FIT_XY
            contentDescription = "Current game screenshot. Tap to mark the selected control."
            setOnTouchListener { _, event ->
                if (event.action != MotionEvent.ACTION_UP || width <= 0 || height <= 0) return@setOnTouchListener true
                val x = (event.x / width.toFloat()).coerceIn(0f, 1f)
                val y = (event.y / height.toFloat()).coerceIn(0f, 1f)
                val saved = GameControlMap.save(this@GameControlCalibrationActivity, packageNameForMap, selectedControl, x, y)
                if (saved) {
                    status.text = "Saved ${selectedControl.replace('_', ' ').uppercase()} at ${(x * 100).toInt()}%, ${(y * 100).toInt()}%. Select the next control."
                } else {
                    status.text = "Could not save this point. Please try again."
                }
                true
            }
        }
        root.addView(image, LinearLayout.LayoutParams(-1, 0, 1f))

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        footer.addView(Button(this).apply {
            text = "RESET"
            setOnClickListener {
                GameControlMap.clear(this@GameControlCalibrationActivity, packageNameForMap)
                status.text = "Saved points cleared. Calibrate the controls again."
            }
        }, LinearLayout.LayoutParams(0, dp(52), 1f))
        footer.addView(Button(this).apply {
            text = "SAVE & CLOSE"
            setOnClickListener {
                status.text = "Calibration saved for this game."
                finish()
            }
        }, LinearLayout.LayoutParams(0, dp(52), 1f))
        root.addView(footer, LinearLayout.LayoutParams(-1, dp(56)))
        setContentView(root)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_PACKAGE = "velocity.game_calibration.package"
        const val EXTRA_SCREENSHOT = "velocity.game_calibration.screenshot"
    }
}
