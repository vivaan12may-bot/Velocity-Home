package app.jarvis

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.content.Context
import android.provider.Settings
import android.text.TextUtils

class EchoMediaListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        activeNotifications?.forEach { notification ->
            if (AppMuteManager.isMuted(this, notification.packageName)) {
                cancelNotification(notification.key)
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (AppMuteManager.isMuted(this, sbn.packageName)) {
            cancelNotification(sbn.key)
        }
    }

    companion object {
        fun hasAccess(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val component = android.content.ComponentName(context, EchoMediaListener::class.java)
            return TextUtils.SimpleStringSplitter(':').run {
                setString(enabled)
                while (hasNext()) {
                    if (component.flattenToString() == next()) return true
                }
                false
            }
        }
    }
}
