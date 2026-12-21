package app.jarvis

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import app.jarvis.brain.OfflineModelsActivity

/**
 * VELOCITY's settings hub.
 *
 * Uses platform views so the screen remains lightweight and does not add a UI dependency.
 * System-managed permissions are always handed off to their matching Android settings page.
 */
class JarvisSettingsActivity : Activity() {
    private val background = Color.rgb(8, 13, 23)
    private val surface = Color.rgb(17, 25, 39)
    private val elevated = Color.rgb(23, 33, 49)
    private val accent = Color.rgb(94, 183, 255)
    private val primaryText = Color.rgb(239, 244, 252)
    private val secondaryText = Color.rgb(151, 166, 187)
    private val dividerColor = Color.rgb(39, 51, 69)
    private val profiles = AIProfile.profiles
    private lateinit var content: LinearLayout
    private lateinit var scroll: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = background
        window.navigationBarColor = background
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = 0

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), 0, dp(20), dp(28))
            setBackgroundColor(background)
        }
        scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(content)
        }
        setContentView(scroll)
        render()
    }

    override fun onResume() {
        super.onResume()
        if (::content.isInitialized) render()
    }

    private fun render() {
        content.removeAllViews()

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, dp(18), 0, dp(20))
        }
        toolbar.addView(TextView(this).apply {
            text = "‹"
            textSize = 34f
            setTextColor(primaryText)
            gravity = android.view.Gravity.CENTER
            setOnClickListener { finish() }
            contentDescription = "Back"
        }, LinearLayout.LayoutParams(dp(42), dp(48)))
        toolbar.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(label("Settings", 25f, primaryText, true))
            addView(label("Personalise your VELOCITY experience", 12f, secondaryText))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(toolbar)

        val active = AIProfile.current(this)
        content.addView(activeProfileCard(active))

        content.addView(sectionTitle("AI & INTELLIGENCE", "Manage your assistants and model connections"))
        val aiCard = card()
        addRow(aiCard, "◎", "AI profiles", "Choose the active assistant", active.name, active.color) {
            showProfilePicker()
        }
        addDivider(aiCard)
        addRow(
            aiCard, "◈", "Online AI connection",
            if (OpenRouterCredentialStore(this).hasCredential()) "A provider key is saved securely on this device"
            else "Connect online specialists with your own provider key",
            if (OpenRouterCredentialStore(this).hasCredential()) "Connected" else "Not set up",
            accent
        ) { showOpenRouterKeyDialog() }
        addDivider(aiCard)
        addRow(aiCard, "▤", "Offline model library", "Install and manage on-device AI models", "Manage", accent) {
            startActivity(Intent(this, OfflineModelsActivity::class.java))
        }
        content.addView(aiCard)

        content.addView(sectionTitle("DEVICE ACCESS", "Permissions and Android integrations"))
        val accessCard = card()
        addRow(accessCard, "▣", "Accessibility", accessibilityStatus(), "Open", accent) {
            openSystem(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        }
        addDivider(accessCard)
        addRow(accessCard, "◉", "Notifications", "Manage notification access for app controls", "Open", accent) {
            openSystem(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }
        addDivider(accessCard)
        addRow(accessCard, "◷", "Usage access", "Allow Screen Time statistics", "Open", accent) {
            openSystem(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        }
        addDivider(accessCard)
        addRow(accessCard, "▦", "Calendar", calendarStatus(), "Manage", accent) {
            requestCalendarPermissions()
        }
        addDivider(accessCard)
        addRow(accessCard, "⌁", "Call status", "View call-state diagnostics and assistant readiness", "View", accent) {
            startActivity(Intent(this, CallStatusActivity::class.java))
        }
        addDivider(accessCard)
        addRow(accessCard, "⚙", "App permissions", "Microphone and other VELOCITY permissions", "Android", accent) {
            openSystem(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName")
        }
        content.addView(accessCard)

        content.addView(sectionTitle("ABOUT", "App information and support"))
        val aboutCard = card()
        addRow(aboutCard, "ⓘ", "About VELOCITY", "Version, build and application information", "View", accent) {
            openSystem(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName")
        }
        content.addView(aboutCard)

        content.addView(TextView(this).apply {
            text = "Some options open Android system settings. VELOCITY cannot grant itself protected permissions."
            setTextColor(secondaryText)
            textSize = 11f
            setPadding(dp(4), dp(18), dp(4), dp(12))
        })
        content.addView(TextView(this).apply {
            text = "VELOCITY"
            setTextColor(Color.rgb(91, 111, 137))
            textSize = 11f
            letterSpacing = 0.18f
            gravity = android.view.Gravity.CENTER
            setPadding(0, dp(8), 0, dp(4))
        })
    }

    private fun activeProfileCard(profile: AIProfile.Profile): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(17), dp(18), dp(17))
            background = rounded(elevated, 18, profile.color)
            addView(label("ACTIVE ASSISTANT", 10f, secondaryText, true).apply {
                letterSpacing = 0.13f
            })
            val line = LinearLayout(this@JarvisSettingsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(0, dp(10), 0, dp(2))
            }
            line.addView(TextView(this@JarvisSettingsActivity).apply {
                text = profile.name.take(1)
                textSize = 23f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(this@JarvisSettingsActivity.background)
                gravity = android.view.Gravity.CENTER
                background = rounded(profile.color, 50)
            }, LinearLayout.LayoutParams(dp(48), dp(48)))
            line.addView(LinearLayout(this@JarvisSettingsActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(13), 0, 0, 0)
                addView(label(profile.name, 19f, primaryText, true))
                addView(label("Your current VELOCITY assistant", 12f, secondaryText))
            }, LinearLayout.LayoutParams(0, -2, 1f))
            line.addView(TextView(this@JarvisSettingsActivity).apply {
                text = "CHANGE  ›"
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(profile.color)
                setOnClickListener { showProfilePicker() }
            })
            addView(line)
            setOnClickListener { showProfilePicker() }
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(26) }
        }
    }

    private fun sectionTitle(title: String, subtitle: String): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(3), dp(2), dp(10))
            addView(label(title, 11f, accent, true).apply { letterSpacing = 0.12f })
            addView(label(subtitle, 12f, secondaryText).apply { setPadding(0, dp(3), 0, 0) })
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) }
        }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(surface, 16)
        setPadding(dp(14), dp(3), dp(14), dp(3))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(23) }
    }

    private fun addRow(
        parent: LinearLayout,
        glyph: String,
        title: String,
        detail: String,
        status: String,
        tint: Int,
        action: () -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, dp(13), 0, dp(13))
            isClickable = true
            isFocusable = true
            background = selectableBackground()
            setOnClickListener { action() }
        }
        row.addView(TextView(this).apply {
            text = glyph
            textSize = 19f
            setTextColor(tint)
            gravity = android.view.Gravity.CENTER
            background = rounded(Color.argb(28, Color.red(tint), Color.green(tint), Color.blue(tint)), 12)
        }, LinearLayout.LayoutParams(dp(40), dp(40)))
        row.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
            addView(label(title, 14f, primaryText, true))
            addView(label(detail, 11f, secondaryText).apply {
                maxLines = 2
                setPadding(0, dp(3), 0, 0)
            })
        }, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(TextView(this).apply {
            text = status
            textSize = 10f
            setTextColor(tint)
            gravity = android.view.Gravity.CENTER
            maxLines = 1
            setPadding(dp(7), dp(5), dp(2), dp(5))
        })
        row.addView(TextView(this).apply {
            text = "›"
            textSize = 23f
            setTextColor(secondaryText)
            gravity = android.view.Gravity.CENTER
        }, LinearLayout.LayoutParams(dp(19), dp(36)))
        parent.addView(row)
    }

    private fun addDivider(parent: LinearLayout) {
        parent.addView(android.view.View(this).apply {
            setBackgroundColor(dividerColor)
            layoutParams = LinearLayout.LayoutParams(-1, dp(1)).apply {
                leftMargin = dp(52)
                rightMargin = dp(2)
            }
        })
    }

    private fun showProfilePicker() {
        val active = AIProfile.current(this)
        val names = profiles.map { profile ->
            if (profile.id == active.id) "✓  ${profile.name}  ·  Current" else profile.name
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Choose assistant")
            .setItems(names) { _, which ->
                AIProfile.select(this, profiles[which])
                Toast.makeText(this, "${profiles[which].name} selected", Toast.LENGTH_SHORT).show()
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showOpenRouterKeyDialog() {
        val field = EditText(this).apply {
            hint = "OpenRouter API key"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        val store = OpenRouterCredentialStore(this)
        val dialog = AlertDialog.Builder(this)
            .setTitle("Online AI connection")
            .setMessage(
                "The key is encrypted with Android Keystore and stored on this device. " +
                    "When online AI is used, prompts and relevant context are sent to OpenRouter and the selected model provider. " +
                    "Online model usage may cost money. The account owner should set a strict credit limit before saving a key. " +
                    "Never share the key or commit it to source control. Offline models avoid provider calls."
            )
            .setView(field)
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Remove key", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                runCatching { store.save(field.text.toString()) }
                    .onSuccess {
                        Toast.makeText(this, "Online AI key saved securely", Toast.LENGTH_SHORT).show()
                        dialog.dismiss()
                        render()
                    }
                    .onFailure { field.error = it.message ?: "Could not save the key" }
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                store.clear()
                Toast.makeText(this, "Online AI key removed", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                render()
            }
        }
        dialog.show()
    }

    private fun accessibilityStatus(): String {
        val component = android.content.ComponentName(this, WatcherService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty().split(':').any { it.equals(component, ignoreCase = true) }
        return if (enabled) "Enabled · screen tools available" else "Not enabled · required for screen tools"
    }

    private fun calendarStatus(): String =
        if (checkSelfPermission(android.Manifest.permission.READ_CALENDAR) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) "Calendar read access granted" else "Grant access to read calendar events"

    private fun requestCalendarPermissions() {
        val permission = android.Manifest.permission.READ_CALENDAR
        if (checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Calendar access is already enabled", Toast.LENGTH_SHORT).show()
        } else {
            requestPermissions(arrayOf(permission), 4102)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 4102) {
            val granted = permissions.indices.any { index ->
                permissions[index] == android.Manifest.permission.READ_CALENDAR &&
                    grantResults.getOrNull(index) == android.content.pm.PackageManager.PERMISSION_GRANTED
            }
            Toast.makeText(
                this,
                if (granted) "Calendar reading enabled"
                else "Calendar permission was not granted. You can enable it later in Android settings.",
                Toast.LENGTH_LONG
            ).show()
            render()
        }
    }

    private fun openSystem(action: String, data: String? = null) {
        runCatching {
            startActivity(Intent(action).apply {
                if (data != null) this.data = Uri.parse(data)
            })
        }.onFailure {
            Toast.makeText(this, "That Android settings page isn't available on this device", Toast.LENGTH_SHORT).show()
        }
    }

    private fun label(
        value: String,
        size: Float,
        color: Int,
        bold: Boolean = false
    ) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        includeFontPadding = true
    }

    private fun rounded(color: Int, radiusDp: Int, stroke: Int? = null) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
            if (stroke != null) setStroke(dp(1), Color.argb(115, Color.red(stroke), Color.green(stroke), Color.blue(stroke)))
        }

    private fun selectableBackground(): android.graphics.drawable.Drawable? {
        val out = android.util.TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, out, true)
        return if (out.resourceId != 0) getDrawable(out.resourceId) else null
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
