package app.jarvis

import android.content.Context
import org.json.JSONObject

/**
 * Per-app, user-calibrated game touch points. Coordinates are stored as normalised
 * fractions of the display, never supplied by a language model.
 */
internal object GameControlMap {
    data class Point(val x: Float, val y: Float)

    private const val PREFS = "velocity_game_control_maps"
    private val allowed = setOf(
        "joystick_center", "move_left", "move_right", "move_up", "move_down", "jump", "boost", "accelerate", "brake", "gear_up", "gear_down"
    )

    private fun key(packageName: String, control: String) = "$packageName:$control"

    fun save(context: Context, packageName: String, control: String, x: Float, y: Float): Boolean {
        if (packageName.isBlank() || control !in allowed || !x.isFinite() || !y.isFinite() ||
            x !in 0f..1f || y !in 0f..1f
        ) return false
        val value = JSONObject().put("x", x.toDouble()).put("y", y.toDouble()).toString()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(key(packageName, control), value).apply()
        return true
    }

    fun get(context: Context, packageName: String, control: String): Point? {
        if (control !in allowed) return null
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(key(packageName, control), null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            val x = json.getDouble("x").toFloat()
            val y = json.getDouble("y").toFloat()
            if (x.isFinite() && y.isFinite() && x in 0f..1f && y in 0f..1f) Point(x, y) else null
        }.getOrNull()
    }

    fun availableControls(context: Context, packageName: String): String {
        val joystickReady = get(context, packageName, "joystick_center") != null
        val controls = buildList {
            if (joystickReady) {
                addAll(listOf("move_left", "move_right", "move_up", "move_down")
                    .filter { get(context, packageName, it) != null })
            }
            addAll(listOf("jump", "boost", "accelerate", "brake", "gear_up", "gear_down").filter { get(context, packageName, it) != null })
        }
        return controls.joinToString(", ").ifBlank { "none; user calibration required" }
    }

    fun clear(context: Context, packageName: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        allowed.forEach { editor.remove(key(packageName, it)) }
        editor.apply()
    }
}
