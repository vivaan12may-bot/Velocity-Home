package app.jarvis

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.speech.tts.TextToSpeech
import android.telecom.Call
import android.telecom.CallScreeningService
import java.util.Locale

/**
 * Android caller identification. The user must explicitly grant the Call Screening role.
 * Every incoming call is immediately allowed; this service never blocks or rejects calls.
 */
class IncomingCallScreeningService : CallScreeningService() {
    override fun onScreenCall(callDetails: Call.Details) {
        if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) return

        // Respond first so caller identification cannot delay the phone from ringing.
        respondToCall(
            callDetails,
            CallResponse.Builder()
                .setDisallowCall(false)
                .setRejectCall(false)
                .setSkipCallLog(false)
                .setSkipNotification(false)
                .build()
        )

        val handle = callDetails.handle
        if (handle?.scheme != "tel") return
        val number = handle.schemeSpecificPart?.trim().orEmpty()
        if (number.isBlank()) return

        val prefs = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
        val previous = prefs.getString(KEY_NUMBER, null)
        val previousAt = prefs.getLong(KEY_TIME, 0L)
        if (previous == number && System.currentTimeMillis() - previousAt < DEDUPE_MS) return
        prefs.edit().putString(KEY_NUMBER, number).putLong(KEY_TIME, System.currentTimeMillis()).apply()

        val name = lookupName(number) ?: "an unknown number"
        speak("Sir, you have a call from $name.")
    }

    private fun lookupName(number: String): String? {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        return runCatching {
            val lookup = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            contentResolver.query(
                lookup,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.trim()?.takeIf { it.isNotBlank() } else null
            }
        }.getOrNull()
    }

    private fun speak(message: String) {
        try {
            lateinit var tts: TextToSpeech
            tts = TextToSpeech(this) { status ->
                if (status != TextToSpeech.SUCCESS) {
                    runCatching { tts.shutdown() }
                    return@TextToSpeech
                }
                val language = tts.setLanguage(Locale.getDefault())
                if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.US)
                }
                tts.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) { tts.shutdown() }
                    @Deprecated("Deprecated in Android")
                    override fun onError(utteranceId: String?) { tts.shutdown() }
                })
                if (tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_ID) == TextToSpeech.ERROR) {
                    tts.shutdown()
                }
            }
        } catch (_: Exception) {
            // Identification must never interfere with the incoming call.
        }
    }

    companion object {
        private const val PREFERENCES = "jarvis_call_state"
        private const val KEY_NUMBER = "announced_screened_call"
        private const val KEY_TIME = "announced_screened_call_at"
        private const val DEDUPE_MS = 10_000L
        private const val UTTERANCE_ID = "velocity-incoming-caller"
    }
}
