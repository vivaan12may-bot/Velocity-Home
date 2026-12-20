package app.jarvis.brain

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.app.AlertDialog
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import app.jarvis.AIProfile
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * User-controlled offline model library. Nothing is downloaded automatically.
 * A single worker installs one specialist at a time; .part files can resume.
 */
class OfflineModelsActivity : Activity() {
    private val background = Color.rgb(7, 15, 29)
    private val panel = Color.rgb(13, 27, 48)
    private val cyan = Color.rgb(110, 220, 255)
    private val primary = Color.rgb(225, 237, 255)
    private val muted = Color.rgb(135, 158, 190)
    private lateinit var body: LinearLayout
    private lateinit var storageLine: TextView
    private val statusViews = mutableMapOf<String, TextView>()
    private val actionButtons = mutableMapOf<String, Button>()
    private val removeButtons = mutableMapOf<String, Button>()
    private val cancelRequested = AtomicBoolean(false)
    @Volatile private var activeProfile: String? = null
    @Volatile private var worker: Thread? = null

    private val modelRoot: File
        get() = getExternalFilesDir("models") ?: File(filesDir, "models")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = background
        window.navigationBarColor = background
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(28))
            setBackgroundColor(this@OfflineModelsActivity.background)
        }
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(body)
        })
        render()
    }

    override fun onDestroy() {
        cancelRequested.set(true)
        super.onDestroy()
    }

    private fun render() {
        body.removeAllViews()
        statusViews.clear()
        actionButtons.clear()
        removeButtons.clear()

        body.addView(TextView(this).apply {
            text = "VELOCITY"
            setTextColor(cyan)
            textSize = 25f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        })
        body.addView(TextView(this).apply {
            text = "OFFLINE MODEL LIBRARY"
            setTextColor(muted)
            textSize = 11f
            letterSpacing = 0.18f
            setPadding(0, dp(3), 0, dp(16))
        })
        body.addView(TextView(this).apply {
            text = "Install only the specialists you want available offline. Downloads are never automatic. " +
                "VELOCITY keeps one local model loaded at a time; installed files remain on storage until you remove them from Android app storage."
            setTextColor(primary)
            textSize = 13f
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, 0, 0, dp(14))
        })

        storageLine = TextView(this).apply {
            setTextColor(cyan)
            textSize = 12f
            setPadding(0, 0, 0, dp(18))
        }
        body.addView(storageLine)
        refreshStorage()

        AIProfile.profiles.forEach { profile -> addModelCard(profile) }

        body.addView(TextView(this).apply {
            text = "ONLINE + OFFLINE"
            setTextColor(cyan)
            textSize = 11f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(0, dp(20), 0, dp(8))
        })
        body.addView(TextView(this).apply {
            text = "Online inference remains the preferred route when the specialist gateway is reachable. " +
                "If it is unavailable, VELOCITY can use that same specialist's installed local model. " +
                "A missing local model is reported clearly; another AI's weights are never substituted."
            setTextColor(muted)
            textSize = 12f
            setLineSpacing(dp(3).toFloat(), 1f)
        })
        val back = Button(this).apply {
            text = "BACK TO SETTINGS"
            setOnClickListener { finish() }
        }
        body.addView(back, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(22)
        })
    }

    private fun addModelCard(profile: AIProfile.Profile) {
        val assets = OfflineModelCatalog.forProfile(profile.id)
        val modelFile = File(modelRoot, assets.model.relativePath)
        val projectorFile = assets.projector?.let { File(modelRoot, it.relativePath) }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(13), dp(14), dp(13))
            setBackground(android.graphics.drawable.GradientDrawable().apply {
                setColor(panel)
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.argb(75, Color.red(profile.color), Color.green(profile.color), Color.blue(profile.color)))
            })
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(10)
            }
        }
        card.addView(TextView(this).apply {
            text = profile.name
            setTextColor(profile.color)
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        })
        val size = when (profile.id) {
            "jarvis" -> "Approx. 484 MB"
            "ultron" -> "Approx. 1.28 GB"
            "friday" -> "Approx. 1.12 GB"
            "ava" -> "Approx. 1.06 GB"
            "edith" -> "Approx. 806 MB"
            "vision" -> "Approx. 546 MB total (model + projector)"
            else -> "Size varies"
        }
        card.addView(TextView(this).apply {
            text = size
            setTextColor(muted)
            textSize = 11f
            setPadding(0, dp(4), 0, dp(8))
        })
        val status = TextView(this).apply {
            setTextColor(primary)
            textSize = 12f
            setPadding(0, 0, 0, dp(10))
        }
        statusViews[profile.id] = status
        card.addView(status)

        val button = Button(this).apply {
            text = if (activeProfile == profile.id && worker?.isAlive == true) "CANCEL DOWNLOAD" else "INSTALL / VERIFY"
            setOnClickListener { installOrCancel(profile.id) }
        }
        actionButtons[profile.id] = button
        card.addView(button, LinearLayout.LayoutParams(-1, -2))

        val remove = Button(this).apply {
            text = "REMOVE OFFLINE FILES"
            setOnClickListener { confirmRemove(profile.id) }
        }
        removeButtons[profile.id] = remove
        card.addView(remove, LinearLayout.LayoutParams(-1, -2))
        body.addView(card)
        refreshProfileStatus(profile.id)
    }

    private fun refreshProfileStatus(profileId: String) {
        val assets = OfflineModelCatalog.forProfile(profileId)
        val model = File(modelRoot, assets.model.relativePath)
        val projector = assets.projector?.let { File(modelRoot, it.relativePath) }
        val modelReady = model.isFile && model.length() > 0L
        val projectorReady = projector == null || (projector.isFile && projector.length() > 0L)
        val label = when {
            modelReady && projectorReady -> "Files present · use INSTALL / VERIFY to validate file integrity"
            modelReady -> "Model present · matching VISION projector still missing"
            else -> "Not installed · online specialist can still be used"
        }
        statusViews[profileId]?.text = label
        val hasFiles = model.exists() || projector?.exists() == true ||
            File(modelRoot, assets.model.relativePath + ".part").exists() ||
            assets.projector?.let { File(modelRoot, it.relativePath + ".part").exists() } == true
        removeButtons[profileId]?.visibility = if (hasFiles) View.VISIBLE else View.GONE
    }

    private fun confirmRemove(profileId: String) {
        if (worker?.isAlive == true) {
            Toast.makeText(this, "Wait for the current model operation to finish.", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Remove ${profileId.uppercase()} offline files?")
            .setMessage("This removes the downloaded model and any partial download for this specialist. Online inference is not affected.")
            .setNegativeButton("KEEP", null)
            .setPositiveButton("REMOVE") { _, _ -> removeOfflineFiles(profileId) }
            .show()
    }

    private fun removeOfflineFiles(profileId: String) {
        if (worker?.isAlive == true) return
        activeProfile = profileId
        removeButtons[profileId]?.isEnabled = false
        actionButtons[profileId]?.isEnabled = false
        worker = Thread {
            try {
                LocalBrain.unload()
                val assets = OfflineModelCatalog.forProfile(profileId)
                val files = mutableListOf(
                    File(modelRoot, assets.model.relativePath),
                    File(modelRoot, assets.model.relativePath + ".part")
                )
                assets.projector?.let {
                    files += File(modelRoot, it.relativePath)
                    files += File(modelRoot, it.relativePath + ".part")
                }
                val failures = files.filter { it.exists() && !it.delete() }
                check(failures.isEmpty()) { "Could not remove: ${failures.joinToString { it.name }}" }
                runOnUiThread {
                    Toast.makeText(this, "${profileId.uppercase()} offline files removed.", Toast.LENGTH_SHORT).show()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    statusViews[profileId]?.text = "Removal failed: ${error.message ?: error.javaClass.simpleName}"
                }
            } finally {
                activeProfile = null
                runOnUiThread {
                    removeButtons[profileId]?.isEnabled = true
                    actionButtons[profileId]?.isEnabled = true
                    refreshProfileStatus(profileId)
                    refreshStorage()
                }
            }
        }.apply {
            name = "velocity-model-remove"
            start()
        }
    }

    private fun refreshStorage() {
        val used = OfflineModelInstaller(modelRoot).installedBytes()
        storageLine.text = "Model storage used: ${formatBytes(used)}    ·    Free: ${formatBytes(modelRoot.usableSpace)}"
    }

    private fun installOrCancel(profileId: String) {
        if (worker?.isAlive == true) {
            if (activeProfile == profileId) {
                cancelRequested.set(true)
                statusViews[profileId]?.text = "Cancelling after the current download chunk… partial data will be kept for resume."
            } else {
                Toast.makeText(this, "One model download is already running.", Toast.LENGTH_SHORT).show()
            }
            return
        }

        cancelRequested.set(false)
        activeProfile = profileId
        actionButtons[profileId]?.text = "CANCEL DOWNLOAD"
        statusViews[profileId]?.text = "Preparing secure download…"

        worker = Thread {
            val installer = OfflineModelInstaller(modelRoot)
            try {
                // Release any mmap/native handle before replacing a model file on disk.
                LocalBrain.unload()
                installer.install(profileId, OfflineModelInstaller.Component.MODEL) { progress ->
                    val keepGoing = !cancelRequested.get()
                    runOnUiThread {
                        statusViews[profileId]?.text =
                            "Downloading model: ${formatBytes(progress.downloadedBytes)}" +
                                (progress.totalBytes?.let { " / ${formatBytes(it)}" } ?: "")
                    }
                    keepGoing
                }
                if (profileId == "vision") {
                    installer.install(profileId, OfflineModelInstaller.Component.PROJECTOR) { progress ->
                        val keepGoing = !cancelRequested.get()
                        runOnUiThread {
                            statusViews[profileId]?.text =
                                "Downloading VISION projector: ${formatBytes(progress.downloadedBytes)}" +
                                    (progress.totalBytes?.let { " / ${formatBytes(it)}" } ?: "")
                        }
                        keepGoing
                    }
                }
                runOnUiThread {
                    statusViews[profileId]?.text = "Installed and SHA-256 verified."
                    Toast.makeText(this, "${profileId.uppercase()} offline model installed.", Toast.LENGTH_SHORT).show()
                }
            } catch (error: InterruptedException) {
                runOnUiThread {
                    statusViews[profileId]?.text = "Download paused. The partial file is retained and can resume."
                }
            } catch (error: Exception) {
                runOnUiThread {
                    statusViews[profileId]?.text = "Install failed: ${error.message ?: error.javaClass.simpleName}"
                }
            } finally {
                activeProfile = null
                runOnUiThread {
                    actionButtons[profileId]?.text = "INSTALL / VERIFY"
                    refreshProfileStatus(profileId)
                    refreshStorage()
                }
            }
        }.apply {
            name = "velocity-model-download"
            start()
        }
    }

    private fun formatBytes(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) String.format(java.util.Locale.ROOT, "%.2f GB", mb / 1024.0)
        else String.format(java.util.Locale.ROOT, "%.0f MB", mb)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
