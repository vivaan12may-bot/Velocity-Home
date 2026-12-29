package app.jarvis

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Base64
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.inputmethod.EditorInfo
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import kotlin.concurrent.thread

class ChatActivity : Activity() {
    private lateinit var face: LinearLayout
    private lateinit var status: TextView
    private lateinit var log: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var composer: LinearLayout
    private lateinit var rootView: LinearLayout
    private lateinit var identityTag: TextView
    private lateinit var bridge: Bridge
    private lateinit var store: Store
    private lateinit var cfg: Config
    private lateinit var jarvis: Jarvis
    private var voicePlanning = false
    private var swipeStartX = 0f
    private var swipeStartY = 0f
    private var lastSpoken: String? = null
    private lateinit var tabs: LinearLayout
    private lateinit var tabScroll: HorizontalScrollView
    /** The session on screen; lines going into any other are written there but not shown here. */
    private lateinit var shown: ChatSession
    private val onBrainStatus: (String) -> Unit = { value ->
        if (::status.isInitialized) status.text = "$bridgeStatus | $value"
    }
    private val onLine: (ChatLine, String) -> Unit = { line, session ->
        if (session == shown.id) {
            if (line.tone != null) showTone(line.tone)
            bubble(line)
            scrollDown()
        }
    }
    private var online: Boolean? = null
    private var bridgeStatus = "BRIDGE: CHECKING"
    private var planning = false
    private var planDraft = ""
    private var pendingImageBase64: String? = null
    private var pendingImageMimeType = "image/jpeg"
    private var pendingCameraUri: Uri? = null
    private var pendingCameraPrompt: String? = null
    private var imageChip: TextView? = null
    private val main = Handler(Looper.getMainLooper())
    private val poll = object : Runnable {
        override fun run() {
            thread {
                val up = bridge.isUp()
                if (up) jarvis.pullNews()
                runOnUiThread { setOnline(up) }
            }
            main.postDelayed(this, POLL_MS)
        }
    }
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            swipeStartX = event.x
            swipeStartY = event.y
        }

        val handled = super.dispatchTouchEvent(event)

        if (event.action == MotionEvent.ACTION_UP) {
            val dx = event.x - swipeStartX
            val dy = event.y - swipeStartY
            if (dx > dp(110) && dx > kotlin.math.abs(dy) * 1.3f) {
                finish()
                overridePendingTransition(R.anim.slide_enter_from_left, R.anim.slide_exit_to_right)
            }
        }
        return handled
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        pendingCameraUri = s?.getString(STATE_VISION_CAMERA_URI)?.let { Uri.parse(it) }
        pendingCameraPrompt = s?.getString(STATE_VISION_CAMERA_PROMPT)
        cfg = Config(this); store = Store(this); bridge = Bridge(cfg.bridgeUrl); jarvis = Jarvis(this)
        Live.lines.add(onLine)
        Live.brainStatusLines.add(onBrainStatus)
        Live.appearance.add(appearanceChanged)
        paintBars()
        rootView = column().apply {
            background = backdrop()
            setPadding(dp(10), dp(14), dp(10), dp(8))
        }
        val root = rootView
        face = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            // Touch only: focused, the keyboard's Enter would press it and start him listening.
            isFocusable = false
            setOnClickListener {
                val running = VoiceService.current
                if (running != null) running.toggle() else VoiceService.ensure(this@ChatActivity, store, listen = true)
            }
        }
        status = mono("", 11f, theme().muted)
        val selectedModel = app.jarvis.brain.SpecialistModelRegistry.forProfile(AIProfile.current(this).id)
        Live.brainStatusChanged("BRAIN: ${selectedModel.relativePath}")
        log = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll = ScrollView(this).apply {
            defaultFocusHighlightEnabled = false
            addView(log)
        }
        composer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(face, LinearLayout.LayoutParams(dp(96), dp(96)))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                identityTag = tag(">> ${assistantName()}.exe")
                addView(identityTag, LinearLayout.LayoutParams(-2, -2))
                addView(status.apply { setPadding(0, dp(6), dp(6), 0) })
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(10) })
        })
        root.addView(Barcode(this, faded(theme().accent, 90)), LinearLayout.LayoutParams(-1, dp(6)).apply { setMargins(0, dp(6), 0, dp(6)) })
        tabs = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        tabScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(tabs)
        }
        root.addView(tabScroll, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(composer)
        setContentView(rootView)
        // Jarvis starting the talk, or planning tomorrow, are today's business.
        if (intent.hasExtra(EXTRA_OPENING) || intent.getBooleanExtra(EXTRA_PLAN_TOMORROW, false)) {
            store.chooseChat(daySessionId(store.today))
        }
        show(store.activeChat())
        intent.getStringExtra(EXTRA_OPENING)?.let { ask(it, shown = false) }
        if (intent.getBooleanExtra(EXTRA_PLAN_TOMORROW, false) && store.planningDue(cfg)) planning = true
        voicePlanning = planning && intent.getBooleanExtra(EXTRA_VOICE, false)
        refreshComposer()
    }

    /** Puts [session] on screen: its tab lit, its conversation in the log. */
    private fun show(session: ChatSession) {
        shown = session
        log.removeAllViews()
        val history = store.chatHistory(session.id)
        showTone(history.lastOrNull { it.tone != null }?.tone ?: "normal")
        history.forEach(::bubble)
        scrollDown()
        drawTabs()
    }

    private fun pick(session: ChatSession) {
        store.chooseChat(session.id)
        show(session)
    }

    private fun drawTabs() {
        tabs.removeAllViews()
        val all = store.chatSessions()
        val today = store.today
        var lit: TextView? = null
        all.forEach { s ->
            val on = s.id == shown.id
            val t = tag(sessionTitle(s, all, today), if (on) theme().accent else theme().muted).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(10), dp(6), dp(16), dp(6))
                setOnClickListener { if (!on) pick(s) }
                setOnLongClickListener { chatMenu(s, all, today); true }
            }
            if (on) lit = t
            tabs.addView(t, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(6) })
        }
        tabs.addView(tag("+ NEW", theme().alt).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(10), dp(6), dp(16), dp(6))
            setOnClickListener { newSession() }
        })
        // The open one in view, wherever it sits on the strip.
        tabScroll.post { lit?.let { tabScroll.smoothScrollTo((it.left - dp(24)).coerceAtLeast(0), 0) } }
    }

    private fun newSession() {
        val name = field("Name (optional)").apply { setSingleLine() }
        formDialog("New session", "Open", listOf(name)) { show(store.newChat(name.text.toString())) }
    }

    private fun chatMenu(s: ChatSession, all: List<ChatSession>, today: String) {
        menuDialog(sessionTitle(s, all, today),
            Choice("Rename") { renameTab(s, all, today) },
            Choice("Delete chat", true) {
                AlertDialog.Builder(this)
                    .setTitle("Delete chat?")
                    .setMessage("Delete this conversation and its messages? This cannot be undone.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Delete") { _, _ ->
                        val next = store.deleteChat(s.id)
                        if (shown.id == s.id) show(next) else drawTabs()
                    }
                    .show()
            }
        )
    }
    private fun renameTab(s: ChatSession, all: List<ChatSession>, today: String) {
        val name = field("Name (leave empty for the default)").apply {
            setSingleLine()
            setText(s.name.orEmpty())
        }
        formDialog("Rename: ${sessionTitle(s, all, today)}", "Save", listOf(name)) {
            store.renameChat(s.id, name.text.toString())
            drawTabs()
        }
    }

    override fun onResume() {
        super.onResume()
        // A new day may have begun, or the voice may have moved him on, while this screen was away.
        val now = store.activeChat()
        if (now.id != shown.id) show(now) else drawTabs()
        main.post(poll)
        Live.answer = ::spokenAnswer
    }

    /** While tomorrow is being planned, what's said is the plan; otherwise it's for Jarvis as usual. */
    private fun spokenAnswer(text: String): Boolean {
        if (!planning || !store.planningDue(cfg)) return false
        voicePlanning = true
        if (isOnlyMoodWord(text)) {
            // Just a word on how today went: kept, and the question about tomorrow still stands.
            replied(text)
            store.selfMood = moodWord(text)
            VoiceService.current?.speakAndListen("Noted, sir. What is on for tomorrow?")
            return true
        }
        finishPlanning(spokenPlan(text).joinToString("\n"))
        store.chatHistory().lastOrNull()?.let { VoiceService.current?.speak(it.text) }
        return true
    }

    override fun onPause() {
        main.removeCallbacks(poll)
        Live.answer = null
        super.onPause()
    }

    override fun onDestroy() {
        Live.lines.remove(onLine)
        Live.brainStatusLines.remove(onBrainStatus)
        Live.appearance.remove(appearanceChanged)
        super.onDestroy()
    }

    private fun setOnline(up: Boolean) {
        if (online == up) return
        online = up
        bridgeStatus = if (up) "BRIDGE: ON // PC reachable" else "BRIDGE: OFF // local mode"
        status.text = "$bridgeStatus | ${Live.brainStatus}"
        refreshComposer()
    }

    private fun refreshComposer() {
        composer.removeAllViews()
        if (planning && store.planningDue(cfg)) return planStep()
        planning = false
        if (store.planningDue(cfg)) composer.addView(button("Plan tomorrow") {
            planning = true
            refreshComposer()
        })
        when (online) {
            true -> showInput()
            false -> {
                showInput()
            }
            null -> {}
        }
    }

    /**
     * The evening's only step: tomorrow's work, spoken or typed. Works the same with the bridge on or off.
     * How today went is one optional tap; left out, it is read from the day's tasks when the day turns over.
     */
    private fun planStep() {
        asks("normal", PLAN_QUESTION)
        val plan = field("Tomorrow's tasks").apply { minLines = 3; setText(planDraft) }
        composer.addView(plan)
        composer.addView(button("Save the plan") { finishPlanning(plan.text.toString()) })
        val picked = store.selfMood
        composer.addView(mono("How did today go (optional):", 11f, theme().muted).apply { setPadding(0, dp(8), 0, dp(2)) })
        composer.addView(LinearLayout(this).apply {
            MOOD_CHOICES.forEach { (mood, label) ->
                addView(chip(if (mood == picked) "[$label]" else label) {
                    // Redrawing would otherwise drop what was already typed for tomorrow.
                    planDraft = plan.text.toString()
                    store.selfMood = if (mood == picked) null else mood
                    refreshComposer()
                }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(6) })
            }
        })
        composer.addView(chip("Later") {
            planning = false
            store.eveningSnoozedUntil = System.currentTimeMillis() + WatcherService.EVENING_SNOOZE_MS
            refreshComposer()
        })
    }

    /** Coming back to a question shouldn't repeat it in the conversation. */
    private fun asks(tone: String, question: String) {
        if (store.chatHistory(shown.id).lastOrNull()?.text != question) say(ChatLine("jarvis", tone, question))
        // Mid-conversation by voice: he reads it out and waits, so his name needn't be called again.
        if (voicePlanning && question != lastSpoken) {
            lastSpoken = question
            VoiceService.current?.speakAndListen(question)
        }
    }

    private fun replied(text: String) = say(ChatLine("me", null, text))

    private fun finishPlanning(planText: String) {
        val plan = planText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (plan.isNotEmpty()) replied(plan.joinToString("\n"))
        // Whatever he was already asked to add for tomorrow stays alongside tonight's list.
        val all = (store.plan() + plan).distinctBy(::normalize)
        store.savePlan(all)
        if (plan.isNotEmpty()) store.logJournal(JSONObject().put("plan", plan.joinToString("\n")))
        store.tomorrowPlannedOn = store.today
        planning = false
        planDraft = ""
        say(ChatLine("jarvis", "positive", planSavedLine(all.size)))
        refreshComposer()
    }

    private fun showInput() {
        val input = field(if (pendingImageBase64 == null) "Message" else "Ask about the attached image").apply {
            imeOptions = EditorInfo.IME_ACTION_SEND
            setSingleLine()
        }
        fun send() {
            val image = pendingImageBase64
            val mime = pendingImageMimeType
            val message = input.text.toString().trim().ifEmpty {
                if (image != null) "Please analyse this image and describe what you observe." else ""
            }
            if (message.isEmpty()) return
            input.setText("")
            if (image == null && AIProfile.current(this).id == "vision" && isCameraAnalysisRequest(message)) {
                pendingCameraPrompt = message
                captureVisionImage()
                return
            }
            pendingImageBase64 = null
            imageChip?.text = "IMAGE"
            ask(message, shown = true, imageBase64 = image, imageMimeType = mime)
        }
        input.setOnEditorActionListener { _, _, _ -> send(); true }
        val row = LinearLayout(this)
        if (AIProfile.current(this).id == "vision") {
            val camera = TextView(this).apply {
                text = "CAM"
                setTextColor(theme().accent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding(dp(9), dp(10), dp(9), dp(10))
                background = frame(edge = theme().accent)
                contentDescription = "Capture a photo for VISION to analyse"
                setOnClickListener { captureVisionImage() }
            }
            row.addView(camera, LinearLayout.LayoutParams(dp(54), -2).apply { rightMargin = dp(5) })
            val attachImage = TextView(this).apply {
                text = if (pendingImageBase64 == null) "IMAGE" else "IMAGE ✓"
                setTextColor(theme().accent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding(dp(8), dp(10), dp(8), dp(10))
                background = frame(edge = theme().accent)
                setOnClickListener { pickVisionImage() }
            }
            imageChip = attachImage
            row.addView(attachImage, LinearLayout.LayoutParams(dp(76), -2).apply { rightMargin = dp(6) })
        } else {
            imageChip = null
        }
        row.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(chip("Send") { send() }, LinearLayout.LayoutParams(dp(72), -2).apply { leftMargin = dp(6) })
        composer.addView(row)
    }

    private fun isCameraAnalysisRequest(message: String): Boolean {
        val value = message.lowercase(java.util.Locale.ROOT)
        return listOf(
            "look through the camera", "use the camera", "analyse this with the camera",
            "analyze this with the camera", "what am i looking at", "what is in front of me",
            "what's in front of me", "what is around me", "look around",
            "analyse what you see", "analyze what you see", "inspect my surroundings"
        ).any { it in value }
    }

    private fun pickVisionImage() {
        if (AIProfile.current(this).id != "vision") return
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        startActivityForResult(intent, PICK_VISION_IMAGE)
    }

    private fun captureVisionImage() {
        if (AIProfile.current(this).id != "vision") return
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        if (intent.resolveActivity(packageManager) == null) {
            pendingCameraPrompt = null
            status.text = "CAMERA: NO CAMERA APP AVAILABLE"
            return
        }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "velocity-vision-${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/VELOCITY")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val output = runCatching {
            contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        }.getOrNull()
        if (output == null) {
            pendingCameraPrompt = null
            status.text = "CAMERA: COULD NOT PREPARE PHOTO"
            return
        }
        pendingCameraUri = output
        intent.putExtra(MediaStore.EXTRA_OUTPUT, output)
        intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivityForResult(intent, CAPTURE_VISION_IMAGE)
        } catch (_: android.content.ActivityNotFoundException) {
            contentResolver.delete(output, null, null)
            pendingCameraUri = null
            pendingCameraPrompt = null
            status.text = "CAMERA: UNAVAILABLE"
        } catch (_: SecurityException) {
            contentResolver.delete(output, null, null)
            pendingCameraUri = null
            pendingCameraPrompt = null
            status.text = "CAMERA: PERMISSION DENIED"
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            PICK_VISION_IMAGE -> {
                if (resultCode != RESULT_OK) return
                val uri = data?.data ?: return
                status.text = "IMAGE: PROCESSING"
                thread {
                    val encoded = runCatching { encodeVisionImage(uri) }.getOrNull()
                    runOnUiThread { setPendingVisionImage(encoded) }
                }
            }
            CAPTURE_VISION_IMAGE -> {
                val uri = pendingCameraUri
                pendingCameraUri = null
                if (resultCode != RESULT_OK || uri == null) {
                    uri?.let { contentResolver.delete(it, null, null) }
                    pendingCameraPrompt = null
                    status.text = "CAMERA: CAPTURE CANCELLED"
                    return
                }
                status.text = "CAMERA: PROCESSING FULL PHOTO"
                thread {
                    val encoded = runCatching { encodeVisionImage(uri) }.getOrNull()
                    runOnUiThread {
                        setPendingVisionImage(encoded)
                        if (encoded == null) {
                            contentResolver.delete(uri, null, null)
                            pendingCameraPrompt = null
                        } else {
                            runCatching {
                                contentResolver.update(
                                    uri,
                                    ContentValues().apply {
                                        put(MediaStore.Images.Media.IS_PENDING, 0)
                                    },
                                    null,
                                    null
                                )
                            }
                            val requestedAnalysis = pendingCameraPrompt
                            pendingCameraPrompt = null
                            if (requestedAnalysis != null) {
                                pendingImageBase64 = null
                                imageChip?.text = "IMAGE"
                                ask(
                                    requestedAnalysis,
                                    shown = true,
                                    imageBase64 = encoded,
                                    imageMimeType = "image/jpeg"
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_VISION_CAMERA_URI, pendingCameraUri?.toString())
        outState.putString(STATE_VISION_CAMERA_PROMPT, pendingCameraPrompt)
        super.onSaveInstanceState(outState)
    }

    private fun setPendingVisionImage(encoded: String?) {
        if (encoded == null) {
            status.text = "VISION: COULD NOT LOAD IMAGE"
        } else {
            pendingImageBase64 = encoded
            pendingImageMimeType = "image/jpeg"
            imageChip?.text = "IMAGE ✓"
            status.text = "IMAGE READY // VISION"
        }
    }

    private fun encodeVisionImage(uri: Uri): String {
        val source = ImageDecoder.createSource(contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val longest = maxOf(info.size.width, info.size.height).coerceAtLeast(1)
            val scale = minOf(1f, 1280f / longest)
            decoder.setTargetSize(
                (info.size.width * scale).coerceAtLeast(1f).toInt(),
                (info.size.height * scale).coerceAtLeast(1f).toInt()
            )
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE)
            decoder.isMutableRequired = false
        }
        return try {
            encodeVisionBitmap(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private fun encodeVisionBitmap(bitmap: Bitmap): String {
        val longest = maxOf(bitmap.width, bitmap.height).coerceAtLeast(1)
        val scale = minOf(1f, 1280f / longest)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).coerceAtLeast(1f).toInt(),
                (bitmap.height * scale).coerceAtLeast(1f).toInt(),
                true
            )
        } else bitmap

        try {
            for (quality in listOf(82, 72, 62, 52)) {
                val bytes = ByteArrayOutputStream().use { output ->
                    if (!scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
                        error("Image compression failed")
                    }
                    output.toByteArray()
                }
                if (bytes.size <= MAX_VISION_IMAGE_BYTES) {
                    return Base64.encodeToString(bytes, Base64.NO_WRAP)
                }
            }
            error("Image is too large after compression")
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    private fun showTone(tone: String) {
        face.removeAllViews()
        face.addView(Reactor(this, tone), LinearLayout.LayoutParams(dp(96), dp(96)))
    }

    private val appearanceChanged: () -> Unit = { refreshAppearance() }

    private fun refreshAppearance() {
        if (!::rootView.isInitialized) return
        ModeTransitionOverlay.run(this, if (::face.isInitialized) face else null) {
            rootView.crossfadeBackground(backdrop())
            if (::identityTag.isInitialized) identityTag.text = ">> ${assistantName()}.exe"
            if (::face.isInitialized) showTone("normal")
        }
    }

    /**
     * Talking here keeps him in the session on screen. Past midnight, an old day left open stays
     * the conversation until another tab is picked, instead of the next line landing in a new day.
     */
    private fun hold() {
        if (store.activeChat().id != shown.id) store.chooseChat(shown.id)
    }

    private fun say(line: ChatLine) {
        hold()
        jarvis.say(line)
    }

    private fun ask(
        message: String,
        shown: Boolean,
        imageBase64: String? = null,
        imageMimeType: String = "image/jpeg"
    ) {
        hold()
        val requestedProfile = AIProfile.callCommand(message)
        if (requestedProfile != null) {
            if (shown) say(ChatLine("me", null, message))
            AIProfile.select(this, requestedProfile)
            if (requestedProfile.id != "vision") {
                pendingImageBase64 = null
                imageChip = null
            }
            refreshComposer()
            val reply = "${requestedProfile.name} activated. I'm ready."
            say(ChatLine("jarvis", "normal", reply))
            VoiceService.current?.takeIf { shown }?.speak(reply)
            return
        }
        // Typed questions get written answers. The exception starts a long recording, which waits for him to finish saying so.
        jarvis.ask(message, shown, onReply = { reply, actions ->
            if (Action.Listen in actions || Action.ListenPlan in actions) VoiceService.current?.speak(reply)
        }, unreachable = {
            if (shown) jarvis.offline(message) else say(ChatLine("jarvis", "caution", "I cannot reach the bridge, sir. We can continue with the buttons."))
            setOnline(false)
        }, imageBase64 = imageBase64, imageMimeType = imageMimeType)
    }

    private fun bubble(line: ChatLine) {
        val mine = line.who == "me"
        val text = label(line.text, 16f).apply {
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = frame(if (mine) theme().mine else null, edge = if (mine) theme().accent else if (cyber()) toneColor(line.tone) else null)
            maxWidth = (resources.displayMetrics.widthPixels * 0.72).toInt()
        }
        val row = LinearLayout(this).apply {
            gravity = if (mine) Gravity.END else Gravity.START or Gravity.BOTTOM
            setPadding(0, dp(3), 0, dp(3))
        }
        row.addView(text)
        log.addView(row, LinearLayout.LayoutParams(-1, -2))
    }

    private fun scrollDown() = scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }

    companion object {
        const val EXTRA_OPENING = "opening"
        const val EXTRA_PLAN_TOMORROW = "planTomorrow"
        const val EXTRA_VOICE = "voice"
        const val POLL_MS = 30_000L
        const val PICK_VISION_IMAGE = 4201
        const val CAPTURE_VISION_IMAGE = 4202
        const val MAX_VISION_IMAGE_BYTES = 5 * 1024 * 1024
        private const val STATE_VISION_CAMERA_URI = "vision_camera_uri"
        private const val STATE_VISION_CAMERA_PROMPT = "vision_camera_prompt"
        const val PLAN_QUESTION = "What is on for tomorrow, sir? Tell me, or write one task per line. If you like, tell me in a word how today went."
        private val MOOD_CHOICES = listOf(DayMood.PROUD to "Good", DayMood.MIXED to "Mixed", DayMood.DISAPPOINTED to "Bad")
    }
}



