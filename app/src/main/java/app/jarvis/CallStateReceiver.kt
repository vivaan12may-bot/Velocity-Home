package app.jarvis

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager

/**
 * Stores only the current cellular-call state.
 * It deliberately does not read or persist caller IDs, phone numbers, or call audio.
 */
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

        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_STATE, stored.value)
            .putLong(KEY_UPDATED_AT, System.currentTimeMillis())
            .apply()
    }

    companion object {
        private const val PREFERENCES = "jarvis_call_state"
        private const val KEY_STATE = "state"
        private const val KEY_UPDATED_AT = "updated_at"
    }
}

/** Shared call-state values for later integration with AssistActivity and VoiceService. */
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
