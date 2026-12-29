package app.jarvis

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.app.role.RoleManager
import android.widget.EditText
import android.text.InputType
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import app.jarvis.brain.OfflineModelsActivity

/** JARVIS's own settings hub. System access pages are opened only from their matching controls. */
class JarvisSettingsActivity : Activity() {
    private val bg = Color.rgb(7, 15, 29)
    private val panel = Color.rgb(13, 27, 48)
    private val cyan = Color.rgb(110, 220, 255)
    private val textColor = Color.rgb(225, 237, 255)
    private val muted = Color.rgb(135, 158, 190)
    private val profiles = AIProfile.profiles
    private lateinit var body: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(24))
            setBackgroundColor(bg)
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(body)
        }
        setContentView(scroll)
        render()
    }

    private fun render() {
        body.removeAllViews()
        body.addView(TextView(this).apply {
            text = "VELOCITY"
            setTextColor(cyan)
            textSize = 26f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        })
        body.addView(TextView(this).apply {
            text = "SETTINGS"
            setTextColor(muted)
            textSize = 12f
            letterSpacing = 0.18f
            setPadding(0, dp(2), 0, dp(22))
        })

        body.addView(section("AI MODELS"))
        body.addView(row("Offline model library", "Install and verify specialist models on demand", cyan) {
            startActivity(Intent(this, OfflineModelsActivity::class.java))
        })

        val credentialStore = OpenRouterCredentialStore(this)
        body.addView(row(
            "Online AI connection",
            if (credentialStore.hasCredential()) "OpenRouter key saved securely on this device" else "Add an account-owner-managed OpenRouter key for online specialists",
            cyan
        ) {
            showOpenRouterKeyDialog()
        })

        body.addView(section("ACTIVE ASSISTANT").apply { setPadding(0, dp(24), 0, dp(10)) })
        body.addView(TextView(this).apply {
            text = "Choose which assistant profile JARVIS uses for voice and chat."
            setTextColor(muted)
            textSize = 13f
            setPadding(0, 0, 0, dp(10))
        })
        val active = AIProfile.current(this)
        profiles.forEach { profile ->
            body.addView(row(profile.name, if (profile.id == active.id) "ACTIVE" else profile.id.uppercase(), profile.color) {
                AIProfile.select(this, profile)
                Toast.makeText(this, "${profile.name} selected", Toast.LENGTH_SHORT).show()
                render()
            })
        }

        body.addView(section("ACCESS & PERMISSIONS").apply { setPadding(0, dp(24), 0, dp(10)) })
        body.addView(row("Notification access", "Manage muted app notifications", cyan) {
            openSystem(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        })
        body.addView(row("Usage access", "Enable Screen Time statistics", cyan) {
            openSystem(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        })
        body.addView(row("Calendar access", "Allow all six AI profiles to read events; event creation opens a reviewable draft", cyan) {
            requestCalendarPermissions()
        })
        body.addView(row("Caller identification", callerScreeningStatus(), cyan) {
            requestCallerScreeningRole()
        })
        body.addView(row("Call status", "Live cellular call and JARVIS readiness", cyan) {
            startActivity(Intent(this, CallStatusActivity::class.java))
        })
        body.addView(row("Accessibility control", accessibilityStatus(), cyan) {
            openSystem(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        })
        body.addView(row("App permissions", "Microphone and other permissions", cyan) {
            openSystem(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName")
        })

        body.addView(section("JARVIS").apply { setPadding(0, dp(24), 0, dp(10)) })
        body.addView(row("About this app", "Version and Android app details", cyan) {
            openSystem(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName")
        })
        body.addView(TextView(this).apply {
            text = "Tap a profile to make it active. Access controls open the relevant Android permission page."
            setTextColor(muted)
            textSize = 11f
            setPadding(0, dp(18), 0, dp(12))
        })
        body.addView(row("BACK TO HOME", "Return to VELOCITY launcher", textColor) { finish() })
    }

    private fun showOpenRouterKeyDialog() {
        val field = EditText(this).apply {
            hint = "OpenRouter API key"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Configure online AI")
            .setMessage("The key is encrypted with Android Keystore and stored on this device. When online AI is used, your prompt, relevant conversation/context and any attached image are sent to OpenRouter and the selected model provider. Online model usage may cost money: the account owner must set a strict credit limit before saving a key. Do not share the key in chat or commit it to source control. Use offline models to avoid provider calls.")
            .setView(field)
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Remove key", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                runCatching { OpenRouterCredentialStore(this).save(field.text.toString()) }
                    .onSuccess {
                        Toast.makeText(this, "Online AI key saved securely", Toast.LENGTH_SHORT).show()
                        dialog.dismiss()
                        render()
                    }
                    .onFailure {
                        field.error = it.message ?: "Could not save the key"
                    }
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                OpenRouterCredentialStore(this).clear()
                Toast.makeText(this, "Online AI key removed", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                render()
            }
        }
        dialog.show()
    }

    private fun section(label: String) = TextView(this).apply {
        text = label
        setTextColor(cyan)
        textSize = 11f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        setPadding(0, dp(2), 0, dp(10))
    }

    private fun row(title: String, detail: String, accent: Int, action: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(13), dp(14), dp(13))
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(panel)
            cornerRadius = dp(9).toFloat()
            setStroke(dp(1), Color.argb(75, Color.red(accent), Color.green(accent), Color.blue(accent)))
        }
        val heading = TextView(this@JarvisSettingsActivity).apply {
            text = title
            setTextColor(accent)
            textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val sub = TextView(this@JarvisSettingsActivity).apply {
            text = detail
            setTextColor(muted)
            textSize = 11f
            setPadding(0, dp(4), 0, 0)
        }
        addView(heading)
        addView(sub)
        isClickable = true
        isFocusable = true
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
    }

    private fun openSystem(action: String, data: String? = null) {
        runCatching {
            startActivity(Intent(action).apply {
                if (data != null) this.data = android.net.Uri.parse(data)
            })
        }.onFailure {
            Toast.makeText(this, "That settings page isn't available on this device", Toast.LENGTH_SHORT).show()
        }
    }


    private fun accessibilityStatus(): String {
        val service = android.content.ComponentName(this, WatcherService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty().split(':').any { it.equals(service, ignoreCase = true) }
        return if (enabled) {
            "Enabled · screen reading and supported app controls are available"
        } else {
            "Not enabled · tap to open Android Accessibility Settings"
        }
    }

    private fun callerScreeningStatus(): String {
        val manager = getSystemService(RoleManager::class.java)
        return if (manager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) {
            "Enabled · Android caller identification is connected"
        } else {
            "Not enabled · tap to grant Android's Call Screening role"
        }
    }

    private fun requestCallerScreeningRole() {
        val manager = getSystemService(RoleManager::class.java)
        if (!manager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
            Toast.makeText(this, "Caller identification is unavailable on this device", Toast.LENGTH_LONG).show()
            return
        }
        if (manager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) {
            Toast.makeText(this, "Caller identification is already enabled", Toast.LENGTH_SHORT).show()
            return
        }
        if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.READ_CONTACTS), 4103)
            return
        }
        startActivityForResult(manager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), 4104)
    }

    private fun requestCalendarPermissions() {
        // Reading events needs READ_CALENDAR. Creating an event uses ACTION_INSERT,
        // so Android's calendar app owns the save step and no WRITE_CALENDAR grant is needed.
        val permissions = arrayOf(android.Manifest.permission.READ_CALENDAR)
        val missing = permissions.filter {
            checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            Toast.makeText(this, "Calendar access is already enabled", Toast.LENGTH_SHORT).show()
        } else {
            requestPermissions(missing.toTypedArray(), 4102)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 4103) {
            val granted = permissions.indices.any { index ->
                permissions[index] == android.Manifest.permission.READ_CONTACTS &&
                    grantResults.getOrNull(index) == android.content.pm.PackageManager.PERMISSION_GRANTED
            }
            if (granted) requestCallerScreeningRole()
            else Toast.makeText(this, "Contacts access is needed to match incoming numbers to saved names.", Toast.LENGTH_LONG).show()
            render()
        }
        if (requestCode == 4102) {
            val readGranted = permissions.indices.any { index ->
                permissions[index] == android.Manifest.permission.READ_CALENDAR &&
                    grantResults.getOrNull(index) == android.content.pm.PackageManager.PERMISSION_GRANTED
            }
            Toast.makeText(
                this,
                if (readGranted) "Calendar reading enabled. Event drafts can be reviewed and saved in your calendar app."
                else "Calendar reading was not granted. You can enable it later in VELOCITY Settings; event drafts still open for review.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 4104) {
            val enabled = getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
            Toast.makeText(this, if (enabled) "Caller identification enabled" else "Caller identification role was not granted", Toast.LENGTH_LONG).show()
            render()
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
