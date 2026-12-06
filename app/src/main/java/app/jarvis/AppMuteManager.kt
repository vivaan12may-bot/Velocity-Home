package app.jarvis

import android.content.Context
import android.media.AudioManager

internal object AppMuteManager {
    private const val PREFS = "radial_app_mutes"
    private const val KEY_PACKAGES = "muted_packages"
    private const val KEY_PHONE_VOLUME = "phone_ringer_before_mute"
    private const val PHONE_PACKAGE = "com.google.android.dialer"
    private val PHONE_NOTIFICATION_PACKAGES = setOf(
        "com.google.android.dialer", "com.android.phone", "com.android.dialer",
        "com.oplus.dialer", "com.coloros.dialer"
    )

    fun mutedPackages(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_PACKAGES, emptySet())?.toSet() ?: emptySet()

    fun isMuted(context: Context, packageName: String): Boolean {
        val muted = mutedPackages(context)
        return packageName in muted ||
            (PHONE_PACKAGE in muted && packageName in PHONE_NOTIFICATION_PACKAGES)
    }

    fun mute(context: Context, packageName: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val packages = mutedPackages(context).toMutableSet()
        val added = packages.add(packageName)
        if (added) prefs.edit().putStringSet(KEY_PACKAGES, packages).apply()

        if (packageName == PHONE_PACKAGE) {
            val audio = context.getSystemService(AudioManager::class.java)
            if (!prefs.contains(KEY_PHONE_VOLUME)) {
                prefs.edit().putInt(KEY_PHONE_VOLUME, audio.getStreamVolume(AudioManager.STREAM_RING)).apply()
            }
            audio.setStreamVolume(AudioManager.STREAM_RING, 0, 0)
        }
    }

    fun unmute(context: Context, packageName: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val packages = mutedPackages(context).toMutableSet()
        if (!packages.remove(packageName)) return
        prefs.edit().putStringSet(KEY_PACKAGES, packages).apply()

        if (packageName == PHONE_PACKAGE && prefs.contains(KEY_PHONE_VOLUME)) {
            val previous = prefs.getInt(KEY_PHONE_VOLUME, 0)
            val audio = context.getSystemService(AudioManager::class.java)
            audio.setStreamVolume(
                AudioManager.STREAM_RING,
                previous.coerceIn(0, audio.getStreamMaxVolume(AudioManager.STREAM_RING)),
                0
            )
            prefs.edit().remove(KEY_PHONE_VOLUME).apply()
        }
    }
}
