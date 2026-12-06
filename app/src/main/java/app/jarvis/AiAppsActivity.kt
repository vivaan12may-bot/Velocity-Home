package app.jarvis

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.AlphaAnimation
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

private class AiAppsPageLayout(
    activity: Activity,
    private val onSwipeLeft: () -> Unit
) : FrameLayout(activity) {

    private var downX = 0f
    private var downY = 0f
    private var tracking = false

    private val threshold = 80f * resources.displayMetrics.density

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                tracking = true
            }

            MotionEvent.ACTION_MOVE -> {
                if (tracking) {
                    val dx = event.x - downX
                    val dy = event.y - downY

                    if (dx < -threshold && abs(dx) > abs(dy) * 1.35f) {
                        return true
                    }
                }
            }

            MotionEvent.ACTION_CANCEL -> tracking = false
        }

        return super.onInterceptTouchEvent(event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_UP -> {
                val dx = event.x - downX
                val dy = event.y - downY
                tracking = false

                if (dx < -threshold && abs(dx) > abs(dy) * 1.35f) {
                    onSwipeLeft()
                    return true
                }
            }

            MotionEvent.ACTION_CANCEL -> tracking = false
        }

        return true
    }
}

class AiAppsActivity : Activity() {

    private data class InstalledApp(
        val name: String,
        val packageName: String,
        val icon: Drawable,
        val missing: Boolean = false,
        val storePackage: String? = packageName,
        val downloadUrl: String? = null
    )

    private data class AiAppTarget(
        val name: String,
        val packageName: String,
        val drawableName: String,
        val matchKeys: List<String>,
        val storePackage: String? = packageName,
        val downloadUrl: String? = null
    )

    private val aiAppTargets = listOf(
        AiAppTarget("ChatGPT", "com.openai.chatgpt", "ai_chatgpt",
            listOf("chatgpt", "openai"),
            downloadUrl = "https://play.google.com/store/apps/details?id=com.openai.chatgpt"),
        AiAppTarget("Claude", "com.anthropic.claude", "ai_claude",
            listOf("claude", "anthropic"),
            downloadUrl = "https://play.google.com/store/apps/details?id=com.anthropic.claude"),
        AiAppTarget("Gemini", "com.google.android.apps.bard", "ai_gemini",
            listOf("gemini", "google.android.apps.bard"),
            downloadUrl = "https://play.google.com/store/apps/details?id=com.google.android.apps.bard"),
        AiAppTarget("Perplexity", "ai.perplexity.app.android", "ai_perplexity",
            listOf("perplexity"),
            downloadUrl = "https://play.google.com/store/apps/details?id=ai.perplexity.app.android"),
        AiAppTarget("Groq", "com.groq.app", "ai_groq",
            listOf("groq"), storePackage = null,
            downloadUrl = "https://groq.com/")
    )

    private lateinit var appList: LinearLayout
    private lateinit var page: AiAppsPageLayout

    private var focusedPackage: String? = null
    private var scannedApps: List<InstalledApp> = emptyList()
    private var scanComplete = false

    private val preferences by lazy {
        getSharedPreferences("jarvis_ai_apps", MODE_PRIVATE)
    }

    private val density by lazy {
        resources.displayMetrics.density
    }

    private fun dp(value: Int): Int = (value * density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.rgb(8, 16, 35)
        window.navigationBarColor = Color.rgb(8, 16, 35)
        window.setBackgroundDrawable(backdrop())

        focusedPackage = preferences.getString("focused_package", null)

        buildPage()
        // Render the known AI app icons immediately; replace with real installed apps after scan.
        displayInitialApps()

    }

    override fun onResume() {
        super.onResume()

        if (::appList.isInitialized) {
            refreshAppsAsync()
        }
    }

    private fun buildPage() {
        page = AiAppsPageLayout(this) {
            finish()
            overridePendingTransition(R.anim.slide_enter_from_right, R.anim.slide_exit_to_left)
        }.apply {
            background = backdrop()
            clipChildren = false
            clipToPadding = false
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(24), dp(22), dp(18))
            clipChildren = false
            clipToPadding = false
        }

        val title = TextView(this).apply {
            text = "AI APPS"
            setTextColor(theme().accent)
            textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.15f
        }

        appList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            clipChildren = false
            clipToPadding = false
            addView(appList, FrameLayout.LayoutParams(-1, -2))
        }

        content.addView(title)

        content.addView(
            scroll,
            LinearLayout.LayoutParams(-1, 0, 1f).apply {
                topMargin = dp(20)
            }
        )

        page.addView(content, FrameLayout.LayoutParams(-1, -1))
        setContentView(page)
    }

    private fun displayInitialApps() {
        val placeholders = aiAppTargets.map { target ->
            val iconId = resources.getIdentifier(target.drawableName, "drawable", packageName)
            val icon = if (iconId != 0) {
                getDrawable(iconId) ?: getDrawable(android.R.drawable.sym_def_app_icon)!!
            } else {
                getDrawable(android.R.drawable.sym_def_app_icon)!!
            }

            InstalledApp(
                name = target.name,
                packageName = target.packageName,
                icon = icon,
                missing = true,
                storePackage = target.storePackage,
                downloadUrl = target.downloadUrl
            )
        }

        appList.removeAllViews()
        placeholders.forEach { app ->
            appList.addView(createAppRow(app))
        }
    }

    private fun refreshAppsAsync() {
        focusedPackage = preferences.getString("focused_package", null)
        Thread {
            scanPhone()
            runOnUiThread {
                if (!isFinishing && ::appList.isInitialized) {
                    focusedPackage = preferences.getString("focused_package", null)
                    scanComplete = true
                    displayApps()
                }
            }
        }.start()
    }

    private fun scanPhone() {
        val found = mutableListOf<InstalledApp>()

        try {
            val installed = packageManager.getInstalledApplications(
                PackageManager.GET_META_DATA
            )

            for (info in installed) {
                val pkg = info.packageName

                if (pkg == packageName) continue
                if (packageManager.getLaunchIntentForPackage(pkg) == null) continue

                try {
                    val label = packageManager.getApplicationLabel(info).toString()

                    if (label.isNotBlank()) {
                        found.add(
                            InstalledApp(
                                label,
                                pkg,
                                packageManager.getApplicationIcon(info)
                            )
                        )
                    }
                } catch (_: Exception) {
                    // Android may restrict details for an installed app.
                }
            }
        } catch (_: Exception) {
            runOnUiThread {
                Toast.makeText(
                    this,
                    "Could not scan installed apps",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        scannedApps = found
            .distinctBy { it.packageName }
            .sortedBy { it.name.lowercase() }
    }

    private fun isAiApp(app: InstalledApp): Boolean {
        val name = app.name.lowercase()
        val pkg = app.packageName.lowercase()

        val keys = listOf(
            "chatgpt", "openai", "claude", "anthropic", "gemini", "googleai",
            "copilot", "perplexity", "deepseek", "grok", "x.ai", "character.ai",
            "characterai", "poe", "meta.ai", "metaai", "pi.ai", "inflection",
            "mistral", "qwen", "you.com", "youai", "replika", "ai assistant",
            "ai chatbot", "artificial intelligence", "groq"
        )

        return keys.any { name.contains(it) || pkg.contains(it) }
    }

    private fun customIconResource(app: InstalledApp): Int {
        val key = when {
            app.name.contains("Claude", true) ||
                app.packageName.contains("claude", true) -> "ai_claude"

            app.name.contains("ChatGPT", true) ||
                app.packageName.contains("openai", true) -> "ai_chatgpt"

            app.name.contains("Gemini", true) ||
                app.packageName.contains("gemini", true) -> "ai_gemini"

            app.name.contains("Perplexity", true) ||
                app.packageName.contains("perplexity", true) -> "ai_perplexity"

            app.name.contains("Groq", true) ||
                app.packageName.contains("groq", true) -> "ai_groq"

            else -> ""
        }

        if (key.isBlank()) return 0

        return resources.getIdentifier(key, "drawable", packageName)
    }

    private fun appDrawable(app: InstalledApp): Drawable {
        val id = customIconResource(app)

        return if (id != 0) {
            getDrawable(id) ?: app.icon
        } else {
            app.icon
        }
    }

    private fun displayApps() {
        appList.removeAllViews()

        val focused = focusedPackage?.let { pkg ->
            scannedApps.firstOrNull { it.packageName == pkg }
        }

        if (focused != null) {
            showFocusedApp(focused)
            return
        }

        val aiApps = scannedApps.filter { app ->
            isAiApp(app) || aiAppTargets.any { target ->
                target.matchKeys.any { key ->
                    app.name.contains(key, ignoreCase = true) ||
                        app.packageName.contains(key, ignoreCase = true)
                }
            }
        }

        val missingApps = aiAppTargets.filter { target ->
            aiApps.none { app ->
                target.matchKeys.any { key ->
                    app.name.contains(key, ignoreCase = true) ||
                        app.packageName.contains(key, ignoreCase = true)
                }
            }
        }.map { target ->
            val iconId = resources.getIdentifier(target.drawableName, "drawable", packageName)
            val icon = if (iconId != 0) {
                getDrawable(iconId) ?: getDrawable(android.R.drawable.sym_def_app_icon)!!
            } else {
                getDrawable(android.R.drawable.sym_def_app_icon)!!
            }
            InstalledApp(
                name = target.name,
                packageName = target.packageName,
                icon = icon,
                missing = true,
                storePackage = target.storePackage,
                downloadUrl = target.downloadUrl
            )
        }

        val displayList = aiApps + missingApps

        if (displayList.isEmpty()) {
            appList.addView(TextView(this).apply {
                text = "No AI apps detected yet."
                setTextColor(theme().muted)
                textSize = 13f
                setPadding(0, dp(12), 0, dp(12))
            })

            appList.addView(TextView(this).apply {
                text = "Scanned ${scannedApps.size} launchable apps on this phone."
                setTextColor(theme().muted)
                textSize = 11f
            })

            return
        }

        displayList.forEach { app ->
            appList.addView(createAppRow(app))
        }
    }

    private fun createAppRow(app: InstalledApp): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(0, dp(4), 0, dp(4))
        }

        val iconHolder = FrameLayout(this).apply {
            background = null
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(0, 0, 0, 0)
            clipChildren = false
            clipToPadding = false
        }

        val icon = ImageView(this).apply {
            setImageDrawable(appDrawable(app))
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = null
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(0, 0, 0, 0)
            contentDescription = app.name
        }

        iconHolder.addView(
            icon,
            FrameLayout.LayoutParams(
                dp(58),
                dp(58),
                Gravity.CENTER
            )
        )

        row.addView(
            iconHolder,
            LinearLayout.LayoutParams(dp(64), dp(68))
        )

        val name = TextView(this).apply {
            text = app.name
            setTextColor(theme().text)
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, 0, 0)
            alpha = 1f
        }

        row.addView(
            name,
            LinearLayout.LayoutParams(0, -1, 1f)
        )

        iconHolder.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0f
            private var startY = 0f
            private var maxTravel = 0f
            private var launchThreshold = 0f

            override fun onTouch(view: View, event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = event.rawX
                        startY = event.rawY

                        iconHolder.animate().cancel()
                        name.animate().cancel()

                        maxTravel = (
                            page.width - dp(44) - iconHolder.width
                        ).coerceAtLeast(dp(80)).toFloat()

                        launchThreshold = maxTravel * 0.68f

                        return true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - startX
                        val dy = event.rawY - startY

                        if (dx > dp(8) && abs(dx) > abs(dy) * 1.2f) {
                            val travel = dx.coerceIn(0f, maxTravel)

                            iconHolder.translationX = travel

                            val fade = (travel / dp(100).toFloat())
                                .coerceIn(0f, 1f)

                            name.alpha = 1f - fade
                        }

                        return true
                    }

                    MotionEvent.ACTION_UP -> {
                        val dx = event.rawX - startX
                        val dy = event.rawY - startY

                        if (
                            dx >= launchThreshold &&
                            abs(dx) > abs(dy) * 1.2f
                        ) {
                            if (!scanComplete) {
                                returnIconAndName()
                                Toast.makeText(
                                    this@AiAppsActivity,
                                    "Still scanning installed apps…",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else if (app.missing) {
                                openDownloadPage(app)
                            } else {
                                openAiApp(app)
                            }
                        } else {
                            returnIconAndName()
                        }

                        return true
                    }

                    MotionEvent.ACTION_CANCEL -> {
                        returnIconAndName()
                        return true
                    }
                }

                return true
            }
        })

        if (app.missing) {
            row.alpha = 0.35f
        }

        return row.apply {
            layoutParams = LinearLayout.LayoutParams(-1, dp(76)).apply {
                bottomMargin = dp(4)
            }
        }
    }

    private fun returnIconAndName() {
        val rowCount = appList.childCount

        for (index in 0 until rowCount) {
            val row = appList.getChildAt(index) as? LinearLayout ?: continue
            if (row.childCount < 2) continue

            val iconHolder = row.getChildAt(0)
            val name = row.getChildAt(1)

            iconHolder.animate()
                .translationX(0f)
                .setDuration(220)
                .setInterpolator(DecelerateInterpolator())
                .start()

            name.animate()
                .alpha(1f)
                .setDuration(220)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private fun showFocusedApp(app: InstalledApp) {
        val holder = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP or Gravity.START
            clipChildren = false
            clipToPadding = false
            setPadding(dp(4), dp(4), 0, 0)
        }

        val icon = ImageView(this).apply {
            setImageDrawable(appDrawable(app))
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = null
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(0, 0, 0, 0)
            contentDescription = "Tap to return to AI apps"
            isClickable = true
        }

        icon.startAnimation(
            AlphaAnimation(0.35f, 0.85f).apply {
                duration = 900
                repeatMode = AlphaAnimation.REVERSE
                repeatCount = AlphaAnimation.INFINITE
            }
        )

        icon.setOnClickListener {
            icon.clearAnimation()
            focusedPackage = null
            preferences.edit().remove("focused_package").apply()
            displayApps()
        }

        holder.addView(
            icon,
            LinearLayout.LayoutParams(dp(58), dp(58))
        )

        holder.addView(TextView(this).apply {
            text = app.name.uppercase()
            setTextColor(theme().muted)
            textSize = 9f
            letterSpacing = 0.08f
            setPadding(0, dp(8), 0, 0)
        })

        appList.addView(holder)
    }

    private fun openDownloadPage(app: InstalledApp) {
        preferences.edit().remove("focused_package").apply()
        focusedPackage = null

        val storePackage = app.storePackage
        if (!storePackage.isNullOrBlank()) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$storePackage")))
                return
            } catch (_: Exception) {
                // Fall back to the web listing when Play Store cannot handle the link.
            }
        }

        val url = app.downloadUrl
        if (!url.isNullOrBlank()) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: Exception) {
                Toast.makeText(this, "Could not open the download page for " + app.name,
                    Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun openAiApp(app: InstalledApp) {
        val launchIntent = packageManager.getLaunchIntentForPackage(app.packageName)

        if (launchIntent == null) {
            Toast.makeText(
                this,
                "Cannot open ${app.name}",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        preferences.edit()
            .putString("focused_package", app.packageName)
            .apply()

        focusedPackage = app.packageName

        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        try {
            startActivity(launchIntent)
        } catch (_: Exception) {
            preferences.edit().remove("focused_package").apply()
            focusedPackage = null

            Toast.makeText(
                this,
                "Could not launch ${app.name}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}
