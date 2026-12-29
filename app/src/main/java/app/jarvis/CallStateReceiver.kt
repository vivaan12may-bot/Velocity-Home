package app.jarvis

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager

/** Stores cellular call state; IncomingCallScreeningService handles caller identification. */
class CallStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        val stored = when (state) {
            TelephonyManager.EXTRA_STATE_IDLE -> CallState.IDLE
            TelephonyManager.EXTRA_STATE_RINGING -> CallState.RINGING
            TelephonyManager.EXTRA_STATE_OFFHOOK -> CallState.ACTIVE
            else -> return
        }
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_STATE, stored.value)
            .putLong(KEY_UPDATED_AT, System.currentTimeMillis()).apply()
        if (stored == CallState.IDLE) {
            prefs.edit().remove(KEY_ANNOUNCED_CALL).remove(KEY_ANNOUNCED_AT).apply()
        }
    }

    companion object {
        private const val PREFERENCES = "jarvis_call_state"
        private const val KEY_STATE = "state"
        private const val KEY_UPDATED_AT = "updated_at"
        private const val KEY_ANNOUNCED_CALL = "announced_screened_call"
        private const val KEY_ANNOUNCED_AT = "announced_screened_call_at"
    }
}

enum class CallState(val value: String) {
    IDLE("idle"),
    RINGING("ringing"),
    ACTIVE("active");

    companion object {
        fun read(context: Context): CallState {
            val value = context.getSharedPreferences("jarvis_call_state", Context.MODE_PRIVATE)
                .getString("state", IDLE.value)
            return entries.firstOrNull { it.value == value } ?: IDLE
        }
    }
}
