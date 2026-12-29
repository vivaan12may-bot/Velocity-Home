package app.jarvis

import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * A full Android Settings-style directory for device settings.
 *
 * Device-wide controls are delegated to Android's own Settings app. VELOCITY
 * does not pretend it can silently change protected system settings.
 */
class JarvisSettingsActivity : Activity() {
    private val page = Color.rgb(247, 247, 251)
    private val surface = Color.WHITE
    private val ink = Color.rgb(28, 29, 33)
    private val muted = Color.rgb(94, 99, 108)
    private val accent = Color.rgb(54, 96, 174)
    private val line = Color.rgb(232, 233, 238)
    private lateinit var list: LinearLayout
    private lateinit var search: EditText
    private val entries by lazy { settingsEntries() }

    private data class SettingEntry(
        val icon: String,
        val title: String,
        val summary: String,
        val action: String,
        val data: String? = null,
        val fallback: String = Settings.ACTION_SETTINGS
    )

    private data class SettingSection(
        val title: String,
        val entries: List<SettingEntry>
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = page
        window.navigationBarColor = page
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(page)
        }
        root.addView(TextView(this).apply {
            text = "Settings"
            textSize = 30f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            setTextColor(ink)
            setPadding(dp(22), dp(22), dp(22), dp(14))
        })

        search = EditText(this).apply {
            hint = "Search settings"
            textSize = 15f
            setSingleLine(true)
            setTextColor(ink)
            setHintTextColor(muted)
            setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_search, 0, 0, 0)
            compoundDrawablePadding = dp(12)
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            background = rounded(Color.rgb(235, 237, 244), 28)
            setPadding(dp(18), dp(4), dp(18), dp(4))
        }
        root.addView(search, LinearLayout.LayoutParams(-1, dp(52)).apply {
            leftMargin = dp(18)
            rightMargin = dp(18)
            bottomMargin = dp(12)
        })

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
        }
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(4), dp(18), dp(28))
        }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                render(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        render()
    }

    private fun settingsEntries(): List<SettingSection> = listOf(
        SettingSection("Network & internet", listOf(
            SettingEntry("◉", "Internet", "Wi-Fi, mobile data and network preferences", "android.settings.WIFI_SETTINGS", fallback = Settings.ACTION_WIRELESS_SETTINGS),
            SettingEntry("▥", "SIMs & mobile network", "Mobile network and operator settings", "android.settings.NETWORK_OPERATOR_SETTINGS", fallback = Settings.ACTION_WIRELESS_SETTINGS),
            SettingEntry("⌁", "Hotspot & tethering", "Share your phone's internet connection", "android.settings.TETHER_SETTINGS", fallback = Settings.ACTION_WIRELESS_SETTINGS),
            SettingEntry("✈", "Airplane mode", "Wireless radios and airplane mode", Settings.ACTION_AIRPLANE_MODE_SETTINGS, fallback = Settings.ACTION_WIRELESS_SETTINGS)
        )),
        SettingSection("Connected devices", listOf(
            SettingEntry("ᛒ", "Bluetooth", "Pair and manage nearby devices", Settings.ACTION_BLUETOOTH_SETTINGS),
            SettingEntry("⌕", "Connection preferences", "Bluetooth, NFC and nearby sharing", Settings.ACTION_WIRELESS_SETTINGS)
        )),
        SettingSection("Apps", listOf(
            SettingEntry("▦", "Recently opened apps", "Manage installed apps and app permissions", Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS, fallback = Settings.ACTION_APPLICATION_SETTINGS),
            SettingEntry("⊞", "Default apps", "Choose browser, phone, assistant and other defaults", "android.settings.MANAGE_DEFAULT_APPS_SETTINGS", fallback = Settings.ACTION_APPLICATION_SETTINGS),
            SettingEntry("⛨", "App permissions", "Review permissions granted to applications", "android.settings.APP_PERMISSION_SETTINGS", fallback = Settings.ACTION_APPLICATION_SETTINGS)
        )),
        SettingSection("Home screen", listOf(
            SettingEntry("⌂", "Home screen", "Choose the default home app and launcher", Settings.ACTION_HOME_SETTINGS, fallback = Settings.ACTION_APPLICATION_SETTINGS)
        )),
        SettingSection("Notifications", listOf(
            SettingEntry("♧", "Notifications", "Notification history, conversations and app alerts", "android.settings.NOTIFICATION_SETTINGS", fallback = Settings.ACTION_APP_NOTIFICATION_SETTINGS),
            SettingEntry("◷", "Do Not Disturb", "Set schedules and interruption rules", "android.settings.ZEN_MODE_SETTINGS", fallback = "android.settings.NOTIFICATION_SETTINGS")
        )),
        SettingSection("Battery", listOf(
            SettingEntry("▰", "Battery", "Battery usage, saver and background activity", Settings.ACTION_BATTERY_SAVER_SETTINGS, fallback = Settings.ACTION_SETTINGS)
        )),
        SettingSection("Storage", listOf(
            SettingEntry("▤", "Storage", "Space used by apps, photos and files", Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
        )),
        SettingSection("Sound & vibration", listOf(
            SettingEntry("♫", "Sound & vibration", "Volume, ringtone, vibration and audio settings", Settings.ACTION_SOUND_SETTINGS)
        )),
        SettingSection("Display", listOf(
            SettingEntry("☼", "Display", "Brightness, screen timeout, font and display size", Settings.ACTION_DISPLAY_SETTINGS),
            SettingEntry("▣", "Wallpaper & style", "Wallpaper, colours and themed icons", "android.settings.WALLPAPER_SETTINGS", fallback = Settings.ACTION_DISPLAY_SETTINGS),
            SettingEntry("⌖", "Dark theme", "Display appearance and dark theme preferences", Settings.ACTION_DISPLAY_SETTINGS)
        )),
        SettingSection("Security & privacy", listOf(
            SettingEntry("⛨", "Security", "Screen lock and device security settings", Settings.ACTION_SECURITY_SETTINGS),
            SettingEntry("◈", "Privacy", "Privacy controls and permission dashboard", "android.settings.PRIVACY_SETTINGS", fallback = Settings.ACTION_SECURITY_SETTINGS),
            SettingEntry("⌖", "Location", "Location access and app location permissions", Settings.ACTION_LOCATION_SOURCE_SETTINGS),
            SettingEntry("⊙", "Safety & emergency", "Emergency information and safety settings", "android.settings.SAFETY_CENTER", fallback = Settings.ACTION_SECURITY_SETTINGS)
        )),
        SettingSection("Passwords & accounts", listOf(
            SettingEntry("◎", "Passwords, passkeys & accounts", "Password manager and accounts on this device", Settings.ACTION_SYNC_SETTINGS)
        )),
        SettingSection("Digital wellbeing", listOf(
            SettingEntry("◷", "Digital Wellbeing", "Screen time, app timers and focus settings", "android.settings.DIGITAL_WELLBEING_SETTINGS", fallback = Settings.ACTION_SETTINGS)
        )),
        SettingSection("System", listOf(
            SettingEntry("⌨", "Languages & input", "Language, keyboard and voice input", Settings.ACTION_LOCALE_SETTINGS, fallback = Settings.ACTION_SETTINGS),
            SettingEntry("◷", "Date & time", "Time zone, clock and date preferences", Settings.ACTION_DATE_SETTINGS),
            SettingEntry("♿", "Accessibility", "Screen reader, display and interaction controls", Settings.ACTION_ACCESSIBILITY_SETTINGS),
            SettingEntry("⌖", "Navigation & gestures", "System navigation and gesture preferences", "android.settings.SYSTEM_NAVIGATION_SETTINGS", fallback = Settings.ACTION_SETTINGS),
            SettingEntry("↻", "System update", "Check Android system update options", "android.settings.SYSTEM_UPDATE_SETTINGS", fallback = Settings.ACTION_SETTINGS)
        )),
        SettingSection("About phone", listOf(
            SettingEntry("ⓘ", "About phone", "Device name, Android version and device information", Settings.ACTION_DEVICE_INFO_SETTINGS)
        )),
        SettingSection("VELOCITY", listOf(
            SettingEntry("◉", "VELOCITY app permissions", "Manage microphone, calendar and other app permissions", Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName"),
            SettingEntry("▣", "Screen control access", "Open Android Accessibility settings for VELOCITY screen tools", Settings.ACTION_ACCESSIBILITY_SETTINGS),
            SettingEntry("◷", "Call diagnostics", "View call-state diagnostics and assistant readiness", "velocity.internal.CALL_DIAGNOSTICS"),
            SettingEntry("▤", "Offline AI models", "Open VELOCITY's on-device model library", "velocity.internal.OFFLINE_MODELS")
        ))
    )

    private fun render(query: String = "") {
        list.removeAllViews()
        val q = query.trim().lowercase()
        var sectionCount = 0
        entries.forEach { section ->
            val matching = section.entries.filter {
                q.isEmpty() || it.title.lowercase().contains(q) ||
                    it.summary.lowercase().contains(q) || section.title.lowercase().contains(q)
            }
            if (matching.isEmpty()) return@forEach
            sectionCount++
            list.addView(TextView(this).apply {
                text = section.title
                textSize = 14f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(accent)
                setPadding(dp(8), dp(17), dp(8), dp(8))
            })
            val group = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(surface, 20)
                clipToOutline = true
            }
            matching.forEachIndexed { index, entry ->
                group.addView(settingRow(entry))
                if (index != matching.lastIndex) {
                    group.addView(View(this).apply {
                        setBackgroundColor(line)
                        layoutParams = LinearLayout.LayoutParams(-1, dp(1)).apply {
                            leftMargin = dp(70)
                        }
                    })
                }
            }
            list.addView(group, LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(5)
            })
        }
        if (sectionCount == 0) {
            list.addView(TextView(this).apply {
                text = "No settings found"
                textSize = 15f
                setTextColor(muted)
                gravity = Gravity.CENTER
                setPadding(0, dp(42), 0, dp(42))
            })
        }
    }

    private fun settingRow(entry: SettingEntry): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(15), dp(13), dp(14), dp(13))
            background = selectable()
            isClickable = true
            isFocusable = true
            addView(TextView(this@JarvisSettingsActivity).apply {
                text = entry.icon
                textSize = 22f
                setTextColor(accent)
                gravity = Gravity.CENTER
                background = rounded(Color.rgb(239, 243, 251), 15)
            }, LinearLayout.LayoutParams(dp(42), dp(42)))
            addView(LinearLayout(this@JarvisSettingsActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(15), 0, dp(8), 0)
                addView(TextView(this@JarvisSettingsActivity).apply {
                    text = entry.title
                    textSize = 15f
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(ink)
                })
                addView(TextView(this@JarvisSettingsActivity).apply {
                    text = entry.summary
                    textSize = 12f
                    setTextColor(muted)
                    setPadding(0, dp(3), 0, 0)
                    maxLines = 2
                })
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(TextView(this@JarvisSettingsActivity).apply {
                text = "›"
                textSize = 25f
                setTextColor(muted)
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(dp(20), dp(40)))
            setOnClickListener { openEntry(entry) }
        }

    private fun openEntry(entry: SettingEntry) {
        when (entry.action) {
            "velocity.internal.CALL_DIAGNOSTICS" -> {
                startActivity(Intent(this, CallStatusActivity::class.java))
                return
            }
            "velocity.internal.OFFLINE_MODELS" -> {
                runCatching {
                    startActivity(Intent(this, app.jarvis.brain.OfflineModelsActivity::class.java))
                }.onFailure { unavailable() }
                return
            }
        }
        val intent = Intent(entry.action).apply {
            if (entry.data != null) data = Uri.parse(entry.data)
            if (entry.action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
                data = Uri.parse("package:$packageName")
            }
            if (entry.action == Settings.ACTION_APP_NOTIFICATION_SETTINGS) {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            }
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            try {
                startActivity(Intent(entry.fallback))
            } catch (_: Exception) {
                unavailable()
            }
        }
    }

    private fun unavailable() {
        Toast.makeText(this, "This settings page is not provided by this Android version or device. Open the main Android Settings app instead.", Toast.LENGTH_LONG).show()
        runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun selectable(): android.graphics.drawable.Drawable? {
        val value = android.util.TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)
        return if (value.resourceId != 0) getDrawable(value.resourceId) else null
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
