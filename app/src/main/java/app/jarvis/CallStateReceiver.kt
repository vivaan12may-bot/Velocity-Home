package app.jarvis

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.telephony.TelephonyManager
import java.util.Locale

/** Announces the incoming caller once per ringing call when Android exposes caller information. */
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

        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        preferences.edit()
            .putString(KEY_STATE, stored.value)
            .putLong(KEY_UPDATED_AT, System.currentTimeMillis())
            .apply()

        if (stored == CallState.IDLE) {
            preferences.edit().remove(KEY_ANNOUNCED_CALL).apply()
            return
        }
        if (stored != CallState.RINGING) return

        // Android 10+ and some carrier/OEM builds redact this broadcast extra.
        // Never guess a caller's identity when the number is unavailable.
        @Suppress("DEPRECATION")
        val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
            .orEmpty()
            .trim()
        val callToken = incomingNumber.ifBlank { PRIVATE_CALL_TOKEN }
        if (preferences.getString(KEY_ANNOUNCED_CALL, null) == callToken) return
        preferences.edit().putString(KEY_ANNOUNCED_CALL, callToken).apply()

        val caller = when {
            incomingNumber.isBlank() -> "a private or unavailable number"
            else -> lookupCallerName(context, incomingNumber) ?: "an unknown number"
        }
        announce(context.applicationContext, "Sir, you have a call from $caller.")
    }

    private fun lookupCallerName(context: Context, number: String): String? {
        if (context.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return null

        return runCatching {
            val uri = Uri.withAppendedPath(
                android.provider.ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(number)
            )
            context.contentResolver.query(
                uri,
                arrayOf(android.provider.ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.trim()?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun announce(context: Context, phrase: String) {
        val pending = goAsync()
        try {
            lateinit var engine: TextToSpeech
            engine = TextToSpeech(context) { result ->
                if (result != TextToSpeech.SUCCESS) {
                    runCatching { engine.shutdown() }
                    pending.finish()
                    return@TextToSpeech
                }

                engine.language = Locale.getDefault()
                engine.setOnUtteranceProgressListener(
                    object : android.speech.tts.UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit

                        override fun onDone(utteranceId: String?) {
                            engine.shutdown()
                            pending.finish()
                        }

                        @Deprecated("Deprecated in Android")
                        override fun onError(utteranceId: String?) {
                            engine.shutdown()
                            pending.finish()
                        }
                    }
                )
                val status = engine.speak(
                    phrase,
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    UTTERANCE_ID
                )
                if (status == TextToSpeech.ERROR) {
                    engine.shutdown()
                    pending.finish()
                }
            }
        } catch (_: Exception) {
            pending.finish()
        }
    }

    companion object {
        private const val PREFERENCES = "jarvis_call_state"
        private const val KEY_STATE = "state"
        private const val KEY_UPDATED_AT = "updated_at"
        private const val KEY_ANNOUNCED_CALL = "announced_call"
        private const val PRIVATE_CALL_TOKEN = "private"
        private const val UTTERANCE_ID = "velocity-incoming-caller"
    }
}

/** Shared call-state values for integration with AssistActivity and VoiceService. */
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
