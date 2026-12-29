package app.jarvis

import app.jarvis.brain.LocalBrain

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.concurrent.thread
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class WatcherService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var cfg: Config
    private lateinit var store: Store
    private lateinit var shorts: ShortsTracker
    private lateinit var policy: MorningPolicy

    private var foreground: String? = null
    private var lastUrl: String? = null
    private var browserSince = 0L
    private var inShorts = false
    private var lastSwipe = 0L
    private var lastTick = 0L
    private val isAppCache = HashMap<String, Boolean>()

    override fun onServiceConnected() {
        active = this
        cfg = Config(this)
        store = Store(this)
        store.purgeUnloggedActivity()
        shorts = ShortsTracker(cfg.swipesAllowed, cfg.nagMs, onSwiped = { store.shortsSwiped += 1 })
        policy = MorningPolicy(
            alwaysAllowed = ALWAYS_ALLOWED + NEVER_BLOCKED + packageName,
            allowedPackages = cfg.allowedPackages,
            allowedPrefixes = cfg.allowedPrefixes,
            allowedUrls = cfg.allowedUrls,
            browsers = URL_BARS.keys,
            whatsappLimitMs = cfg.whatsappMs,
        )
        lastTick = System.currentTimeMillis()
        main.post(ticker)
        main.postDelayed({ restoreHomeIfOnLauncher() }, 500)
        main.postDelayed({ restoreHomeIfOnLauncher() }, 2_000)
    }

    private val ticker = object : Runnable {
        override fun run() {
            tick()
            main.postDelayed(this, TICK_MS)
        }
    }

    /** The phone's own launchers, which the system falls back to when home has died. */
    private val otherHomes by lazy {
        packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .filter { it.activityInfo.packageName != packageName }
            .map { it.activityInfo }
    }

    /** Brings home back if it died, as an update does. Does nothing while it is alive. */
    private fun restoreHome() {
        if (HomeActivity.alive) return
        startActivity(Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }

    /** An update restarts this service after the launcher has come up, so no window change will ever tell us. */
    private fun restoreHomeIfOnLauncher() {
        val on = rootInActiveWindow?.packageName?.toString() ?: return
        if (otherHomes.any { it.packageName == on }) restoreHome()
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: return
        // A ringing alarm or a call always wins: clear any cover at once, even for window-less packages.
        if (pkg in URGENT && e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) clearOverlay()
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && otherHomes.any { it.name == e.className?.toString() }) restoreHome()
        // Keyboards, the status bar and other window-less packages are not "where the user is".
        if (!isApp(pkg)) return
        // After a service restart the app on top sends no window change, so also trust the active window.
        val switched = e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || rootInActiveWindow?.packageName == pkg
        if (switched && pkg != foreground) {
            foreground = pkg
            lastUrl = null
            inShorts = false
            browserSince = System.currentTimeMillis()
            store.logActivity(pkg, null)
            enforce()
        }
        if (pkg != foreground) return
        when {
            pkg in URL_BARS -> readBrowser(pkg)
            pkg == YOUTUBE -> readYoutube(e)
            pkg == MONEY_TRACKER -> readMoney()
        }
    }

    private var lastMoneyRead = 0L
    private var moneyPending = false

    /**
     * The spending app: what its list shows goes into the spending measure, and a payment's own page settles
     * its category. Reads at most every so often, once the screen has settled, since scrolling floods events.
     */
    private fun readMoney() {
        if (moneyPending) return
        moneyPending = true
        val wait = (lastMoneyRead + MONEY_READ_MS - System.currentTimeMillis()).coerceAtLeast(MONEY_SETTLE_MS)
        main.postDelayed({
            moneyPending = false
            lastMoneyRead = System.currentTimeMillis()
            val root = rootInActiveWindow?.takeIf { it.packageName == MONEY_TRACKER } ?: return@postDelayed
            val labels = mutableListOf<String>()
            val texts = mutableListOf<String>()
            fun walk(n: android.view.accessibility.AccessibilityNodeInfo?) {
                n ?: return
                n.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let(labels::add)
                (n.text ?: n.contentDescription)?.toString()?.takeIf { it.isNotBlank() }?.let(texts::add)
                for (i in 0 until n.childCount) walk(n.getChild(i))
            }
            walk(root)
            val changed = runCatching {
                val detail = parseMoneyDetail(texts)
                if (detail != null) store.fileExpense(detail)
                else store.importExpenses(rowsAsExpenses(parseMoneyList(labels), store.expenses())) > 0
            }.getOrDefault(false)
            if (changed) Live.tasksChanged()
        }, wait)
    }

    private fun isApp(pkg: String) = isAppCache.getOrPut(pkg) {
        val keyboards = getSystemService(InputMethodManager::class.java).inputMethodList.map { it.packageName }
        pkg != SYSTEM_UI && pkg !in keyboards &&
            (pkg == packageName || pkg in ALWAYS_ALLOWED || packageManager.getLaunchIntentForPackage(pkg) != null)
    }

    private fun readBrowser(pkg: String) {
        val url = rootInActiveWindow
            ?.findAccessibilityNodeInfosByViewId(URL_BARS.getValue(pkg))
            ?.firstOrNull()?.text?.toString() ?: return
        // The bar holds what is being typed while focused; only complete-looking addresses count.
        if (url == lastUrl || !url.contains('.') || url.contains(' ')) return
        lastUrl = url
        store.logActivity(pkg, url)
        val id = shortsId(url)
        inShorts = id != null
        if (id != null) act(shorts.onUrl(id, System.currentTimeMillis()))
        enforce()
    }

    private fun readYoutube(e: AccessibilityEvent) {
        val root = rootInActiveWindow ?: return
        inShorts = YOUTUBE_REEL_IDS.any { root.findAccessibilityNodeInfosByViewId(it).isNotEmpty() }
        if (!inShorts || e.eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED) return
        val now = System.currentTimeMillis()
        if (now - lastSwipe < SWIPE_DEBOUNCE_MS) return
        lastSwipe = now
        act(shorts.onSwipe(now))
    }

    private fun tick() {
        val now = System.currentTimeMillis()
        val elapsed = now - lastTick
        lastTick = now
        val awake = getSystemService(PowerManager::class.java).isInteractive
        if (!awake) return
        if (foreground == policy.whatsapp && store.phase(cfg) == Phase.MORNING && now >= store.graceUntil) {
            store.whatsappSpentMs += elapsed
        }
        enforce()
        if (inShorts) act(shorts.tick(now))
        // The evening no longer covers the screen to call him over: closing the day is offered in the chat.
    }

    private fun enforce() {
        val pkg = foreground ?: return
        val now = System.currentTimeMillis()
        if (store.phase(cfg) != Phase.MORNING || now < store.graceUntil) return
        // A browser gets a moment to show its address before it is judged.
        if (pkg in URL_BARS && lastUrl == null && now - browserSince < BROWSER_GRACE_MS) return
        when (morningVerdict(pkg, lastUrl, store.whatsappSpentMs, policy)) {
            Verdict.ALLOW -> {}
            Verdict.KICK -> goHome()
            Verdict.KICK_LIMIT -> { store.limitHit = true; goHome() }
        }
    }

    private fun goHome() {
        foreground = packageName
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    private fun act(a: ShortsAction) {
        if (overlay != null) return
        val now = { System.currentTimeMillis() }
        val keepWatching = { shorts.chooseToContinue(now()) }
        when (a) {
            ShortsAction.NONE -> {}
            ShortsAction.WARN -> showOverlay(
                "caution", "SHORTS.exe", "Sir, that is the second swipe. Is this part of what you intended for today?\n\n${nudge(store)}",
                "You stopped me while I was watching Shorts, let's talk.", keepWatching,
                Choice("Yes, I'm watching on purpose", "normal", "Understood, sir. I will ask again in five minutes.") {
                    store.shortsChosen += 1
                    keepWatching()
                },
                Choice("You're right, I'm leaving", "positive", "A wise decision, sir.") { goHome() },
            )
            ShortsAction.NAG -> showOverlay(
                "caution", "SHORTS.exe", "Five more minutes have passed, sir. Is your intent still the same?\n\n${nudge(store)}",
                "I'm still watching Shorts, you came back.", {},
                Choice("A bit more", "normal", "Noted, sir.") {},
                Choice("OK, I'm leaving", "positive", "Thank you, sir.") { goHome() },
            )
        }
    }

    private class Choice(val name: String, val tone: String?, val reaction: String?, val run: () -> Unit)

    /**
     * Covers the screen and swallows touches; the choices appear only after the block ends.
     * Buttons always work. Talking is offered on top of them only while the bridge answers.
     */
    private fun showOverlay(tone: String, window: String, text: String, talkOpening: String?, onTalk: () -> Unit, vararg choices: Choice) {
        val fancy = cyber()
        val color = toneColor(tone)
        fun body(t: String, title: String?, line: String): Pair<View, LinearLayout> =
            if (fancy) alertBody(t, title, line)
            else column(center = true).let { c ->
                c.background = backdrop()
                c.addView(speech(t, line))
                c to c
            }
        // Touches stop here, whichever page is showing.
        val box = FrameLayout(this).apply { isClickable = true }
        val (page, slot) = body(tone, window, text)
        box.addView(page)
        if (fancy) slot.addView(LockTimer(this, BLOCK_MS, color), LinearLayout.LayoutParams(-1, dp(82)))
        val wm = getSystemService(WindowManager::class.java)
        val params = WindowManager.LayoutParams(
            -1, -1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.OPAQUE,
        )
        wm.addView(box, params)
        overlay = box
        val close = {
            if (overlay === box) {
                wm.removeView(box)
                overlay = null
            }
        }
        fun option(name: String, glyph: Char, run: () -> Unit) =
            if (fancy) choiceRow(name, glyph, color, run) else button(name, run)
        var bridgeUp = false
        if (talkOpening != null) thread { bridgeUp = Bridge(cfg.bridgeUrl).isUp() }
        main.postDelayed({
            if (overlay === box) {
                if (fancy) slot.removeAllViews()
                choices.forEach { c ->
                    slot.addView(option(c.name, if (c.reaction == null || c.tone == "positive") 'v' else 'x') {
                        if (c.reaction == null) {
                            close()
                            c.run()
                        } else {
                            box.removeAllViews()
                            box.addView(body(c.tone ?: "normal", null, c.reaction).first)
                            main.postDelayed({
                                close()
                                c.run()
                            }, REACTION_MS)
                        }
                    })
                }
                if (bridgeUp) slot.addView(option("Let's talk", '>') {
                    close()
                    onTalk()
                    startActivity(
                        Intent(this, ChatActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            .putExtra(ChatActivity.EXTRA_OPENING, talkOpening),
                    )
                })
            }
        }, BLOCK_MS)
    }

    override fun onInterrupt() {}

    /** Reads only visible, non-editable, non-password accessibility text after an explicit chat command. */
    private fun visibleScreenText(): String? {
        val root = rootInActiveWindow ?: return null
        val lines = LinkedHashSet<String>()
        val queue = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && lines.sumOf { it.length } < 2_500) {
            val node = queue.removeFirst()
            val className = node.className?.toString().orEmpty()
            if (!node.isPassword && !node.isEditable && !className.endsWith("EditText")) {
                node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(lines::add)
                node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(lines::add)
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::addLast)
        }
        return lines.joinToString("\n").take(2_500).ifBlank { null }
    }

    @Volatile private var phoneTaskToken = 0

    /** Starts a bounded, user-requested YouTube search workflow. Each step waits for the expected UI state. */
    private fun startYoutubeWorkflow(query: String, position: Int): Boolean {
        if (query.isBlank() || query.length > 120 || position !in 1..5) return false
        val token = ++phoneTaskToken
        val launch = packageManager.getLaunchIntentForPackage(YOUTUBE) ?: return false
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(launch)
        fun valid() = token == phoneTaskToken
        fun findResults(attempt: Int) {
            if (!valid() || attempt >= 30) return
            if (playVisibleVideoResult(position)) return
            main.postDelayed({ findResults(attempt + 1) }, 500)
        }
        fun submit(attempt: Int) {
            if (!valid() || attempt >= 12) return
            if (submitYoutubeSearch()) main.postDelayed({ findResults(0) }, 1_200)
            else main.postDelayed({ submit(attempt + 1) }, 300)
        }
        fun typeQuery(attempt: Int) {
            if (!valid() || attempt >= 20) return
            if (typeIntoYoutubeSearch(query)) main.postDelayed({ submit(0) }, 300)
            else main.postDelayed({ typeQuery(attempt + 1) }, 300)
        }
        fun findSearch(attempt: Int) {
            if (!valid() || attempt >= 20) return
            if (rootInActiveWindow?.packageName?.toString() == YOUTUBE &&
                (tapVisibleLabel("Search") || tapVisibleLabel("Search YouTube"))) {
                main.postDelayed({ typeQuery(0) }, 450)
            } else main.postDelayed({ findSearch(attempt + 1) }, 400)
        }
        main.postDelayed({ findSearch(0) }, 900)
        return true
    }

    /**
     * Opens a screenshot-based calibration for the currently visible game. If chat is
     * foreground, Rocket League Sideswipe is launched first as the default calibration target.
     */
    private fun startGameControlCalibration(): Boolean {
        val currentPackage = rootInActiveWindow?.packageName?.toString()
        val alreadyInGame = !currentPackage.isNullOrBlank() && currentPackage != packageName
        val targetPackage = if (alreadyInGame) {
            currentPackage!!
        } else {
            val matches = runCatching {
                packageManager.getInstalledApplications(0).mapNotNull { info ->
                    val label = packageManager.getApplicationLabel(info).toString()
                    if (normalize(label).contains("rocket league sideswipe")) info.packageName else null
                }
            }.getOrDefault(emptyList())
            if (matches.size != 1) return false
            val launch = packageManager.getLaunchIntentForPackage(matches.single()) ?: return false
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { startActivity(launch) }.getOrElse { return false }
            matches.single()
        }

        phoneTaskToken++
        val preparationDelay = if (alreadyInGame) 1_600L else 20_000L
        if (!alreadyInGame) {
            Live.line(ChatLine("jarvis", "caution", "I opened Rocket League Sideswipe. Enter a practice match now; the calibration screen will appear in about 20 seconds."), Store(this).activeChat().id)
        }
        fun captureWhenReady(attempt: Int) {
            if (rootInActiveWindow?.packageName?.toString() != targetPackage) {
                if (attempt < 30) {
                    main.postDelayed({ captureWhenReady(attempt + 1) }, 500)
                } else {
                    Live.line(ChatLine("jarvis", "caution", "The game did not become visible, so I could not start calibration."), Store(this).activeChat().id)
                }
                return
            }
            // Let the game's menu finish rendering before recording the calibration image.
            main.postDelayed({
                thread(name = "velocity-game-calibration-capture") {
                    val bytes = ScreenVision.captureImageBytes(this)
                    if (bytes == null) {
                        Live.line(ChatLine("jarvis", "caution", "I could not capture the game screen for calibration. Keep the game visible and try again."), Store(this).activeChat().id)
                        return@thread
                    }
                    val file = runCatching {
                        java.io.File(cacheDir, "velocity-game-calibration-${System.currentTimeMillis()}.jpg").apply {
                            writeBytes(bytes)
                        }
                    }.getOrNull() ?: return@thread
                    main.post {
                        val intent = Intent(this, GameControlCalibrationActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            putExtra(GameControlCalibrationActivity.EXTRA_PACKAGE, targetPackage)
                            putExtra(GameControlCalibrationActivity.EXTRA_SCREENSHOT, file.absolutePath)
                        }
                        runCatching { startActivity(intent) }
                    }
                }
            }, preparationDelay)
        }
        main.postDelayed({ captureWhenReady(0) }, 500)
        return true
    }

    /** Executes only saved, user-calibrated points for the exact foreground game package. */
    private fun performCalibratedGameControl(targetPackage: String, control: String, durationMs: Long): Boolean {
        if (rootInActiveWindow?.packageName?.toString() != targetPackage ||
            durationMs !in 100L..1_800L
        ) return false
        val allowed = setOf("move_left", "move_right", "move_up", "move_down", "jump", "boost", "accelerate", "brake", "gear_up", "gear_down")
        if (control !in allowed) return false
        val metrics = resources.displayMetrics
        fun point(name: String): android.graphics.PointF? {
            val saved = GameControlMap.get(this, targetPackage, name) ?: return null
            val x = saved.x * metrics.widthPixels
            val y = saved.y * metrics.heightPixels
            if (x < 1f || y < 1f || x >= metrics.widthPixels.toFloat() || y >= metrics.heightPixels.toFloat()) return null
            return android.graphics.PointF(x, y)
        }
        val destination = point(control) ?: return false
        val path = Path()
        if (control.startsWith("move_")) {
            val centre = point("joystick_center") ?: return false
            path.moveTo(centre.x, centre.y)
            path.lineTo(destination.x, destination.y)
        } else {
            path.moveTo(destination.x, destination.y)
            path.lineTo(destination.x + 1f, destination.y)
        }
        val gesture = android.accessibilityservice.GestureDescription.Builder()
            .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    /** Simultaneously steers with the calibrated joystick and presses one calibrated game button. */
    private fun performCalibratedGameChord(
        targetPackage: String,
        movementControl: String,
        buttonControl: String,
        durationMs: Long
    ): Boolean {
        if (rootInActiveWindow?.packageName?.toString() != targetPackage ||
            movementControl !in setOf("move_left", "move_right", "move_up", "move_down") ||
            buttonControl !in setOf("jump", "boost") || durationMs !in 100L..1_800L
        ) return false
        val metrics = resources.displayMetrics
        fun point(name: String): android.graphics.PointF? {
            val saved = GameControlMap.get(this, targetPackage, name) ?: return null
            val x = saved.x * metrics.widthPixels
            val y = saved.y * metrics.heightPixels
            if (x < 1f || y < 1f || x >= metrics.widthPixels.toFloat() || y >= metrics.heightPixels.toFloat()) return null
            return android.graphics.PointF(x, y)
        }
        val centre = point("joystick_center") ?: return false
        val direction = point(movementControl) ?: return false
        val button = point(buttonControl) ?: return false
        val movementPath = Path().apply {
            moveTo(centre.x, centre.y)
            lineTo(direction.x, direction.y)
        }
        val buttonPath = Path().apply {
            moveTo(button.x, button.y)
            lineTo(button.x + 0.5f, button.y)
        }
        val gesture = android.accessibilityservice.GestureDescription.Builder()
            .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(movementPath, 0, durationMs))
            .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(buttonPath, 0, durationMs))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    /** Launches an app, then repeatedly observes its UI and asks the offline brain for one safe next step. */
    private fun startAppTask(appName: String, goal: String): Boolean {
        val profileId = runCatching { AIProfile.current(this).id }.getOrDefault("")
        if (!DeviceCapabilityPolicy.canAccess(profileId, DeviceCapability.SCREEN_READ) ||
            !DeviceCapabilityPolicy.canAccess(profileId, DeviceCapability.APP_INTERACTION)
        ) return false
        if (appName.isBlank() || appName.length > 80 || goal.isBlank() || goal.length > 700) return false
        val query = normalize(appName).removeSuffix(" app").trim()
        val matches = runCatching {
            packageManager.getInstalledApplications(0).mapNotNull { info ->
                val launch = packageManager.getLaunchIntentForPackage(info.packageName) ?: return@mapNotNull null
                val label = packageManager.getApplicationLabel(info).toString()
                Triple(label, info.packageName, launch)
            }.filter { (label, _, _) ->
                val normalized = normalize(label)
                normalized == query || normalized.startsWith(query) || query.startsWith(normalized)
            }
        }.getOrDefault(emptyList())
        if (matches.size != 1) return false
        val (label, targetPackage, launch) = matches.single()
        val token = ++phoneTaskToken
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(launch) }.onFailure { return false }
        main.postDelayed({ continueAppTask(token, targetPackage, label, goal, 0, 0) }, 900)
        return true
    }

    private fun continueAppTask(token: Int, targetPackage: String, appLabel: String, goal: String, step: Int, retries: Int) {
        if (token != phoneTaskToken) return
        val gameSession = Regex("""\b(play|game|match|race|drive|steer|score|shoot|pass|tackle|jump|platform|puzzle|solve|chess|board|card|turn|strategy|defend|tower|rhythm|beat|craft|survive|quest|boss|dungeon|level|complete.*level|finish.*level|win.*match|start.*game)\b""", RegexOption.IGNORE_CASE).containsMatchIn(goal)
        val stepLimit = if (gameSession) 128 else 16
        if (step >= stepLimit || retries >= 24) {
            phoneTaskToken++
            Live.line(ChatLine("jarvis", "caution", "I stopped the app task because I could not safely verify the next screen. Nothing was sent or published."), Store(this).activeChat().id)
            return
        }
        val root = rootInActiveWindow
        if (root?.packageName?.toString() != targetPackage) {
            main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step, retries + 1) }, 500)
            return
        }
        // Some games expose no useful accessibility text. Keep observing the app and let
        // the on-device screenshot OCR provide the first usable screen snapshot.
        val snapshot = visibleScreenText().orEmpty()
        val profileId = runCatching { AIProfile.current(this).id }.getOrDefault("jarvis")
        if (!DeviceCapabilityPolicy.canAccess(profileId, DeviceCapability.SCREEN_READ) ||
            !DeviceCapabilityPolicy.canAccess(profileId, DeviceCapability.APP_INTERACTION)
        ) {
            phoneTaskToken++
            Live.line(ChatLine("jarvis", "caution", "This AI profile is not authorised by VELOCITY's shared device capability policy. No action was taken."), Store(this).activeChat().id)
            return
        }
        thread {
            // Accessibility semantics are primary; bundled on-device OCR fills in text omitted by custom-drawn controls.
            val screenshotText = ScreenVision.captureText(this).orEmpty()
            // VISION is opt-in by profile: only its dedicated multimodal model may inspect pixels.
            // Other profiles keep the lightweight OCR/accessibility path and are never switched here.
            val visualDescription = if (profileId.equals("vision", ignoreCase = true)) {
                val imageBytes = ScreenVision.captureImageBytes(this)
                if (imageBytes == null) "" else LocalBrain.generateImage(
                    this,
                    "<|im_start|>user\nDescribe the current app screen for safe navigation. Identify visible game objects, interface regions, and clearly recognisable controls in words only. Do not invent labels, coordinates, hidden state, or actions. If uncertain, say so.<|im_end|>\n<|im_start|>assistant\n",
                    "vision",
                    imageBytes,
                    maxTokens = 160,
                    temperature = 0.2f,
                    topP = 0.8f
                ).takeUnless { it.startsWith("ERROR", ignoreCase = true) }.orEmpty()
            } else ""
            val combinedSnapshot = buildString {
                append(snapshot)
                if (screenshotText.isNotBlank()) append("\nScreenshot text:\n").append(screenshotText)
                if (visualDescription.isNotBlank()) append("\nVISION visual description (on-device):\n").append(visualDescription)
            }.take(3_500)
            if (combinedSnapshot.isBlank()) {
                main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step, retries + 1) }, 500)
                return@thread
            }
            val plannedStep = PhoneIntentInterpreter.nextAppStep(this, profileId, appLabel, goal, combinedSnapshot, targetPackage)
            main.post {
                if (token != phoneTaskToken) return@post
                when (plannedStep?.action) {
                    "tap" -> {
                        if (!AppTaskSafety.allows(plannedStep.target, combinedSnapshot)) {
                            phoneTaskToken++
                            Live.line(ChatLine("jarvis", "caution", "I stopped because this screen may involve a sensitive account, credential, payment, or consequential action. Please review it manually."), Store(this).activeChat().id)
                        } else if (tapVisibleLabel(plannedStep.target)) {
                            main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step + 1, 0) }, 650)
                        } else {
                            // If accessibility omitted a labelled control, try one uniquely recognised OCR text region.
                            thread {
                                val visualTarget = ScreenVision.findUniqueText(this, plannedStep.target)
                                main.post {
                                    if (token != phoneTaskToken || rootInActiveWindow?.packageName?.toString() != targetPackage) return@post
                                    if (visualTarget != null && tapOcrTextTarget(visualTarget)) {
                                        main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step + 1, 0) }, 650)
                                    } else {
                                        main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step, retries + 1) }, 500)
                                    }
                                }
                            }
                        }
                    }
                    "type" -> {
                        if (!AppTaskSafety.allowsTyping(combinedSnapshot)) {
                            phoneTaskToken++
                            Live.line(ChatLine("jarvis", "caution", "I stopped because this screen may contain sensitive account or credential information. No text was entered."), Store(this).activeChat().id)
                        } else if (typeIntoFocusedField(plannedStep.text)) {
                            if (plannedStep.purpose == "search") {
                                main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step + 1, 0) }, 650)
                            } else {
                                phoneTaskToken++
                                Live.line(ChatLine("jarvis", "positive", "I typed the requested text into the focused field. Please review it; I did not send or submit it."), Store(this).activeChat().id)
                            }
                        } else {
                            phoneTaskToken++
                            Live.line(ChatLine("jarvis", "caution", "I could not identify one safe text field, so I stopped without typing."), Store(this).activeChat().id)
                        }
                    }
                    "swipe" -> {
                        val moved = WatcherService.runPhoneControl(Action.Scroll(plannedStep.direction))
                        if (moved) main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step + 1, 0) }, 650)
                        else main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step, retries + 1) }, 500)
                    }
                    "long_press" -> {
                        if (longPressVisibleLabel(plannedStep.target)) main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step + 1, 0) }, 650)
                        else main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step, retries + 1) }, 500)
                    }
                    "hold" -> {
                        if (holdVisibleLabel(plannedStep.target, combinedSnapshot, plannedStep.durationMs)) {
                            main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step + 1, 0) }, plannedStep.durationMs + 350)
                        } else {
                            main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step, retries + 1) }, 500)
                        }
                    }
                    "game_control" -> {
                        if (!gameSession || !performCalibratedGameControl(targetPackage, plannedStep.target, plannedStep.durationMs)) {
                            phoneTaskToken++
                            Live.line(ChatLine("jarvis", "caution", "I cannot use that game control safely. Check that this game has been calibrated and that the saved control points still match the screen."), Store(this).activeChat().id)
                        } else {
                            main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step + 1, 0) }, plannedStep.durationMs + 350)
                        }
                    }
                    "game_chord" -> {
                        if (!gameSession || !performCalibratedGameChord(targetPackage, plannedStep.target, plannedStep.secondTarget, plannedStep.durationMs)) {
                            phoneTaskToken++
                            Live.line(ChatLine("jarvis", "caution", "I cannot perform that combined game input safely. Check the saved joystick and button calibration for this game."), Store(this).activeChat().id)
                        } else {
                            main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step + 1, 0) }, plannedStep.durationMs + 350)
                        }
                    }
                    "multi_touch" -> {
                        if (multiTouchVisibleLabels(plannedStep.target, plannedStep.secondTarget, combinedSnapshot, plannedStep.durationMs)) {
                            main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step + 1, 0) }, 750)
                        } else {
                            main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step, retries + 1) }, 500)
                        }
                    }
                    "drag" -> {
                        if (dragBetweenLabels(plannedStep.source, plannedStep.destination, combinedSnapshot)) {
                            main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step + 1, 0) }, 750)
                        } else {
                            // Custom-rendered boards often expose no square nodes. OCR may supply
                            // exact visible square labels; derive both coordinates from one fresh screenshot.
                            thread {
                                val from = ScreenVision.findUniqueText(this, plannedStep.source)
                                val to = ScreenVision.findUniqueText(this, plannedStep.destination)
                                main.post {
                                    if (token != phoneTaskToken || rootInActiveWindow?.packageName?.toString() != targetPackage) return@post
                                    val moved = from != null && to != null &&
                                        from.screenText == to.screenText &&
                                        dragBetweenOcrTargets(from, to)
                                    if (moved) main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step + 1, 0) }, 750)
                                    else main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step, retries + 1) }, 500)
                                }
                            }
                        }
                    }
                    "wait" -> main.postDelayed({ continueAppTask(token, targetPackage, appLabel, goal, step, retries + 1) }, 650)
                    "done" -> {
                        phoneTaskToken++
                        Live.line(ChatLine("jarvis", "positive", "The requested app task is complete. I did not send or publish anything."), Store(this).activeChat().id)
                    }
                    "ask" -> {
                        phoneTaskToken++
                        Live.line(ChatLine("jarvis", "caution", plannedStep.message), Store(this).activeChat().id)
                    }
                    else -> {
                        phoneTaskToken++
                        Live.line(ChatLine("jarvis", "caution", "I could not safely plan the next step from this screen. Nothing was sent or published."), Store(this).activeChat().id)
                    }
                }
            }
        }
    }

    private fun cancelPhoneTask(): Boolean {
        phoneTaskToken++
        return true
    }

    /** Tap one uniquely named visible control; sensitive action labels are deliberately refused. */
    private fun tapVisibleLabel(label: String): Boolean {
        val root = rootInActiveWindow ?: return false
        if (!AppTaskSafety.allows(label, visibleScreenText(root))) return false
        val wanted = normalize(label).trim()
        if (wanted.isBlank()) return false
        val matches = mutableListOf<android.view.accessibility.AccessibilityNodeInfo>()
        val queue = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val words = listOfNotNull(node.text?.toString(), node.contentDescription?.toString(), node.hintText?.toString()).map { normalize(it).trim() }
            if (words.any { it == wanted }) matches.add(node)
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::addLast)
        }
        val unique = matches.distinctBy { it.hashCode() }
        if (unique.size != 1) return false
        var target: android.view.accessibility.AccessibilityNodeInfo? = unique.single()
        repeat(7) {
            val node = target ?: return@repeat
            if (node.isClickable && node.isEnabled) return node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
            target = node.parent
        }
        return false
    }

    /** Long-presses one uniquely labelled, safe, visible accessibility target. */
    private fun longPressVisibleLabel(label: String): Boolean {
        val root = rootInActiveWindow ?: return false
        if (!AppTaskSafety.allows(label, visibleScreenText(root))) return false
        val wanted = normalize(label).trim()
        if (wanted.isBlank()) return false
        val matches = mutableListOf<android.view.accessibility.AccessibilityNodeInfo>()
        val queue = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val words = listOfNotNull(node.text?.toString(), node.contentDescription?.toString(), node.hintText?.toString())
                .map { normalize(it).trim() }
            if (words.any { it == wanted }) matches.add(node)
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::addLast)
        }
        val unique = matches.distinctBy { it.hashCode() }
        if (unique.size != 1) return false
        val bounds = android.graphics.Rect()
        unique.single().getBoundsInScreen(bounds)
        if (bounds.isEmpty || !unique.single().isVisibleToUser) return false
        val x = bounds.exactCenterX()
        val y = bounds.exactCenterY()
        val path = Path().apply { moveTo(x, y); lineTo(x + 1f, y) }
        return dispatchGesture(
            android.accessibilityservice.GestureDescription.Builder()
                .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 700))
                .build(), null, null,
        )
    }

    /** Drags between two uniquely labelled, visible accessibility targets on the current screen. */
    private fun dragBetweenLabels(sourceLabel: String, destinationLabel: String, screenText: String): Boolean {
        if (sourceLabel.isBlank() || destinationLabel.isBlank() ||
            !AppTaskSafety.allows(sourceLabel, screenText) || !AppTaskSafety.allows(destinationLabel, screenText)
        ) return false
        val root = rootInActiveWindow ?: return false
        fun find(label: String): android.graphics.Rect? {
            val wanted = normalize(label).trim()
            val matches = mutableListOf<android.view.accessibility.AccessibilityNodeInfo>()
            val queue = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
            queue.add(root)
            while (queue.isNotEmpty()) {
                val node = queue.removeFirst()
                val labels = listOfNotNull(node.text?.toString(), node.contentDescription?.toString(), node.hintText?.toString())
                    .map { normalize(it).trim() }
                if (labels.any { it == wanted } && node.isVisibleToUser && node.isEnabled) matches.add(node)
                for (i in 0 until node.childCount) node.getChild(i)?.let(queue::addLast)
            }
            val unique = matches.distinctBy { node ->
                val bounds = android.graphics.Rect()
                node.getBoundsInScreen(bounds)
                "${bounds.left}:${bounds.top}:${bounds.right}:${bounds.bottom}"
            }
            if (unique.size != 1) return null
            return android.graphics.Rect().also { unique.single().getBoundsInScreen(it) }.takeUnless { it.isEmpty }
        }
        val from = find(sourceLabel) ?: return false
        val to = find(destinationLabel) ?: return false
        val startX = from.exactCenterX()
        val startY = from.exactCenterY()
        val endX = to.exactCenterX()
        val endY = to.exactCenterY()
        val path = Path().apply { moveTo(startX, startY); lineTo(endX, endY) }
        return dispatchGesture(
            android.accessibilityservice.GestureDescription.Builder()
                .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 550))
                .build(), null, null,
        )
    }

    /**
     * Holds one uniquely labelled visible control for a bounded interval.
     * This is a short press-and-hold primitive, not an indefinite joystick latch.
     */
    private fun holdVisibleLabel(label: String, screenText: String, durationMs: Long): Boolean {
        if (label.isBlank() || durationMs !in 100L..3_000L || !AppTaskSafety.allows(label, screenText)) return false
        val root = rootInActiveWindow ?: return false
        val wanted = normalize(label).trim()
        if (wanted.isBlank()) return false
        val matches = mutableListOf<android.view.accessibility.AccessibilityNodeInfo>()
        val queue = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val labels = listOfNotNull(node.text?.toString(), node.contentDescription?.toString(), node.hintText?.toString())
                .map { normalize(it).trim() }
            if (labels.any { it == wanted } && node.isVisibleToUser && node.isEnabled) matches.add(node)
            for (index in 0 until node.childCount) node.getChild(index)?.let(queue::addLast)
        }
        val unique = matches.distinctBy { node ->
            val bounds = android.graphics.Rect()
            node.getBoundsInScreen(bounds)
            "${bounds.left}:${bounds.top}:${bounds.right}:${bounds.bottom}"
        }
        if (unique.size != 1) return false
        val bounds = android.graphics.Rect().also { unique.single().getBoundsInScreen(it) }
        val metrics = resources.displayMetrics
        if (bounds.isEmpty || bounds.left < 0 || bounds.top < 0 ||
            bounds.right > metrics.widthPixels || bounds.bottom > metrics.heightPixels) return false
        val x = bounds.exactCenterX()
        val y = bounds.exactCenterY()
        val path = Path().apply { moveTo(x, y); lineTo(x + 1f, y) }
        return dispatchGesture(
            android.accessibilityservice.GestureDescription.Builder()
                .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, durationMs))
                .build(), null, null,
        )
    }

    /**
     * Presses two uniquely labelled, currently visible controls at the same time.
     * Both touch paths are grounded in the live accessibility tree; no model-generated
     * coordinates are accepted. The press is deliberately bounded to 100–600 ms.
     */
    private fun multiTouchVisibleLabels(firstLabel: String, secondLabel: String, screenText: String, durationMs: Long): Boolean {
        if (firstLabel.isBlank() || secondLabel.isBlank() || normalize(firstLabel) == normalize(secondLabel)) return false
        if (durationMs !in 100L..600L || !AppTaskSafety.allows(firstLabel, screenText) ||
            !AppTaskSafety.allows(secondLabel, screenText)) return false
        val root = rootInActiveWindow ?: return false
        fun find(label: String): android.graphics.Rect? {
            val wanted = normalize(label).trim()
            val matches = mutableListOf<android.view.accessibility.AccessibilityNodeInfo>()
            val queue = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
            queue.add(root)
            while (queue.isNotEmpty()) {
                val node = queue.removeFirst()
                val labels = listOfNotNull(node.text?.toString(), node.contentDescription?.toString(), node.hintText?.toString())
                    .map { normalize(it).trim() }
                if (labels.any { it == wanted } && node.isVisibleToUser && node.isEnabled) matches.add(node)
                for (index in 0 until node.childCount) node.getChild(index)?.let(queue::addLast)
            }
            val unique = matches.distinctBy { node ->
                val bounds = android.graphics.Rect()
                node.getBoundsInScreen(bounds)
                "${bounds.left}:${bounds.top}:${bounds.right}:${bounds.bottom}"
            }
            if (unique.size != 1) return null
            return android.graphics.Rect().also { unique.single().getBoundsInScreen(it) }.takeUnless { it.isEmpty }
        }
        val first = find(firstLabel) ?: return false
        val second = find(secondLabel) ?: return false
        val metrics = resources.displayMetrics
        fun onScreen(rect: android.graphics.Rect) = rect.left >= 0 && rect.top >= 0 &&
            rect.right <= metrics.widthPixels && rect.bottom <= metrics.heightPixels
        if (!onScreen(first) || !onScreen(second)) return false
        fun press(rect: android.graphics.Rect) = Path().apply {
            val x = rect.exactCenterX()
            val y = rect.exactCenterY()
            moveTo(x, y)
            lineTo(x + 1f, y)
        }
        val gesture = android.accessibilityservice.GestureDescription.Builder()
            .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(press(first), 0, durationMs))
            .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(press(second), 0, durationMs))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    /** Performs a drag only between two unique OCR targets from the same fresh screenshot. */
    private fun dragBetweenOcrTargets(from: ScreenVision.TextTarget, to: ScreenVision.TextTarget): Boolean {
        if (from.text == to.text || from.screenText != to.screenText) return false
        if (!OcrTapSafety.allows(from) || !OcrTapSafety.allows(to)) return false
        val metrics = resources.displayMetrics
        val a = from.bounds
        val b = to.bounds
        fun onScreen(rect: android.graphics.Rect) =
            !rect.isEmpty && rect.left >= 0 && rect.top >= 0 &&
                rect.right <= metrics.widthPixels && rect.bottom <= metrics.heightPixels
        if (!onScreen(a) || !onScreen(b)) return false
        val path = Path().apply {
            moveTo(a.exactCenterX(), a.exactCenterY())
            lineTo(b.exactCenterX(), b.exactCenterY())
        }
        return dispatchGesture(
            android.accessibilityservice.GestureDescription.Builder()
                .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 550))
                .build(), null, null,
        )
    }

    /** Bounded local text snapshot shared by direct and model-planned action safety checks. */
    private fun visibleScreenText(root: android.view.accessibility.AccessibilityNodeInfo): String {
        val output = StringBuilder()
        val queue = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && output.length < 3_500) {
            val node = queue.removeFirst()
            listOfNotNull(node.text?.toString(), node.contentDescription?.toString(), node.hintText?.toString())
                .filter { it.isNotBlank() }
                .forEach { value ->
                    if (output.length < 3_500) output.append(value).append('\n')
                }
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::addLast)
        }
        return output.toString().take(3_500)
    }

    /**
     * Fallback for a single OCR-recognised text label when accessibility exposes no clickable node.
     * Coordinates are derived from the current screenshot, never generated by the planner.
     */
    private fun tapOcrTextTarget(target: ScreenVision.TextTarget): Boolean {
        if (!OcrTapSafety.allows(target)) return false
        val metrics = resources.displayMetrics
        val bounds = target.bounds
        if (bounds.left < 0 || bounds.top < 0 || bounds.right > metrics.widthPixels || bounds.bottom > metrics.heightPixels) return false
        val x = bounds.exactCenterX()
        val y = bounds.exactCenterY()
        if (x <= 0f || y <= 0f) return false
        val path = Path().apply { moveTo(x, y); lineTo(x + 1f, y) }
        return dispatchGesture(
            android.accessibilityservice.GestureDescription.Builder()
                .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 80))
                .build(), null, null,
        )
    }

    /** Opens an indexed visible YouTube result only when video-card metadata can be identified. */
    private fun playVisibleVideoResult(position: Int): Boolean {
        if (position !in 1..5) return false
        val root = rootInActiveWindow?.takeIf { it.packageName?.toString() == YOUTUBE } ?: return false
        val candidates = mutableMapOf<String, android.view.accessibility.AccessibilityNodeInfo>()
        val queue = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val label = buildString {
                node.text?.toString()?.let { append(it).append(" ") }
                node.contentDescription?.toString()?.let { append(it) }
            }.lowercase()
            if ("views" in label && ("ago" in label || "streamed" in label || "premiered" in label)) {
                var card: android.view.accessibility.AccessibilityNodeInfo? = node
                var depth = 0
                while (card != null && depth < 8) {
                    val current = card
                    if (current.isClickable && current.isEnabled) {
                        val rect = android.graphics.Rect()
                        current.getBoundsInScreen(rect)
                        if (rect.width() > 0 && rect.height() > 0) candidates["${rect.top}:${rect.left}:${rect.bottom}:${rect.right}"] = current
                        break
                    }
                    card = current.parent
                    depth++
                }
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::addLast)
        }
        val ordered = candidates.values.sortedBy { node ->
            val rect = android.graphics.Rect()
            node.getBoundsInScreen(rect)
            rect.top
        }
        return ordered.getOrNull(position - 1)?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) ?: false
    }
    /**
     * Resolve an editable field that is already focused in the active app.
     * Some apps expose focus through the node tree but not through findFocus().
     * This resolver never clicks, focuses, or otherwise changes the selected field.
     */
    private fun focusedEditableField(root: android.view.accessibility.AccessibilityNodeInfo): android.view.accessibility.AccessibilityNodeInfo? {
        fun usable(node: android.view.accessibility.AccessibilityNodeInfo?) =
            node != null && node.isEditable && !node.isPassword && node.isEnabled && node.isFocused

        root.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT)
            ?.takeIf { usable(it) }?.let { return it }

        val matches = mutableListOf<android.view.accessibility.AccessibilityNodeInfo>()
        val queue = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && matches.size < 3) {
            val node = queue.removeFirst()
            if (usable(node)) matches.add(node)
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::addLast)
        }
        return matches.singleOrNull()
    }

    /**
     * A combined command explicitly authorizes tapping the named control. After the tap,
     * typing still requires one uniquely focused editable, enabled, non-password field.
     */
    private fun tapAndType(label: String, value: String): Boolean {
        val target = normalize(label).trim()
        val sensitiveTarget = Regex("""\b(send|submit|post|publish|buy|purchase|delete|remove|call|share|pay|transfer|confirm)\b""").containsMatchIn(target)
        if (target.isBlank() || sensitiveTarget || value.isBlank() || value.length > 500 || !tapVisibleLabel(label)) return false
        val root = rootInActiveWindow ?: return false
        if (!AppTaskSafety.allowsTyping(visibleScreenText(root))) return false
        val node = focusedEditableField(root) ?: return false
        val args = android.os.Bundle().apply {
            putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        return node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    /** Types only into the field the user has already focused, in any supported app. */
    private fun typeIntoFocusedField(value: String): Boolean {
        if (value.isBlank() || value.length > 500) return false
        val root = rootInActiveWindow ?: return false
        if (!AppTaskSafety.allowsTyping(visibleScreenText(root))) return false
        val node = focusedEditableField(root) ?: return false
        val args = android.os.Bundle().apply {
            putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        return node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    /** Submit only an already-focused field clearly identified as a search field. */
    private fun submitFocusedSearch(): Boolean {
        val root = rootInActiveWindow ?: return false
        val node = focusedEditableField(root) ?: return false
        val label = listOfNotNull(node.text?.toString(), node.contentDescription?.toString(), node.hintText?.toString())
            .joinToString(" ").lowercase()
        if ("search" !in label) return false
        return node.performAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
    }

    /**
     * YouTube's search overlay does not consistently expose its EditText through findFocus().
     * Resolve only an editable, enabled, non-password field inside YouTube. Prefer a field
     * explicitly labelled as search; otherwise accept a sole editable field on the search UI.
     */
    private fun youtubeSearchField(): android.view.accessibility.AccessibilityNodeInfo? {
        val root = rootInActiveWindow?.takeIf { it.packageName?.toString() == YOUTUBE } ?: return null
        val focused = root.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null && focused.isEditable && !focused.isPassword && focused.isEnabled) return focused

        val editable = mutableListOf<android.view.accessibility.AccessibilityNodeInfo>()
        val queue = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && editable.size < 8) {
            val node = queue.removeFirst()
            if (node.isEditable && !node.isPassword && node.isEnabled) editable.add(node)
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::addLast)
        }
        val searchFields = editable.filter { node ->
            val label = listOfNotNull(node.text?.toString(), node.contentDescription?.toString(), node.hintText?.toString())
                .joinToString(" ").lowercase()
            "search" in label
        }
        return when {
            searchFields.size == 1 -> searchFields.single()
            searchFields.size > 1 -> null
            editable.size == 1 -> editable.single()
            else -> null
        }
    }

    /** Focus and type only into an unambiguous editable field on YouTube's search UI. */
    private fun typeIntoYoutubeSearch(value: String): Boolean {
        if (value.isBlank() || value.length > 120) return false
        val node = youtubeSearchField() ?: return false
        if (!node.isFocused) {
            node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_FOCUS)
            node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
        }
        val args = android.os.Bundle().apply {
            putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        return node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    /** Submit only the resolved YouTube search field, never an arbitrary message or form. */
    private fun submitYoutubeSearch(): Boolean {
        val node = youtubeSearchField() ?: return false
        val label = listOfNotNull(node.text?.toString(), node.contentDescription?.toString(), node.hintText?.toString())
            .joinToString(" ").lowercase()
        if ("search" !in label && !node.isFocused) return false
        return node.performAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
    }

    private fun clearOverlay() {
        overlay?.let { getSystemService(WindowManager::class.java).removeView(it) }
        overlay = null
    }

    override fun onDestroy() {
        if (active === this) active = null
        main.removeCallbacksAndMessages(null)
        clearOverlay()
        super.onDestroy()
    }

    companion object {
        // Shared by service instances: a rebind must never stack a second cover on the first.
        private var overlay: View? = null
        @Volatile private var active: WatcherService? = null

        /** Screen text stays on-device and is returned only after an explicit user command. */
        fun readVisibleScreen(): String? {
            val service = active ?: return null
            fun readIfAllowed(): String? {
                val profileId = runCatching { AIProfile.current(service).id }.getOrDefault("")
                if (!DeviceCapabilityPolicy.canAccess(profileId, DeviceCapability.SCREEN_READ)) return null
                return service.visibleScreenText()
            }
            if (Looper.myLooper() == Looper.getMainLooper()) return readIfAllowed()
            val latch = CountDownLatch(1)
            var result: String? = null
            service.main.post { result = readIfAllowed(); latch.countDown() }
            return runCatching { if (latch.await(2, TimeUnit.SECONDS)) result else null }.getOrNull()
        }

        /** Explicit label taps and focused-field typing stay on the device. */
        fun runUiAction(action: Action): Boolean {
            val service = active ?: return false
            fun execute(): Boolean {
                if (action != Action.StopPhoneControl) {
                    val profileId = runCatching { AIProfile.current(service).id }.getOrDefault("")
                    if (!DeviceCapabilityPolicy.canAccess(profileId, DeviceCapability.SCREEN_READ) ||
                        !DeviceCapabilityPolicy.canAccess(profileId, DeviceCapability.APP_INTERACTION)
                    ) return false
                }
                return when (action) {
                is Action.TapText -> service.tapVisibleLabel(action.label)
                is Action.TapAndType -> service.tapAndType(action.label, action.text)
                is Action.TypeText -> service.typeIntoFocusedField(action.text)
                Action.SubmitSearch -> service.submitFocusedSearch()
                is Action.PlayVideoResult -> service.playVisibleVideoResult(action.position)
                is Action.YouTubeSearchAndPlay -> service.startYoutubeWorkflow(action.query, action.position)
                is Action.AppTask -> service.startAppTask(action.appName, action.goal)
                Action.CalibrateGameControls -> service.startGameControlCalibration()
                Action.StopPhoneControl -> service.cancelPhoneTask()
                else -> false
                }
            }
            if (Looper.myLooper() == Looper.getMainLooper()) return execute()
            val latch = CountDownLatch(1)
            var accepted = false
            service.main.post { accepted = execute(); latch.countDown() }
            return runCatching { latch.await(2, TimeUnit.SECONDS) && accepted }.getOrDefault(false)
        }

        /** User-invoked navigation only; Android still owns protected/system UI boundaries. */
        fun runPhoneControl(action: Action): Boolean {
            val service = active ?: return false
            fun execute(): Boolean {
                val profileId = runCatching { AIProfile.current(service).id }.getOrDefault("")
                if (!DeviceCapabilityPolicy.canAccess(profileId, DeviceCapability.APP_NAVIGATION)) return false
                return when (action) {
                Action.GoBack -> service.performGlobalAction(GLOBAL_ACTION_BACK)
                Action.GoHome -> service.performGlobalAction(GLOBAL_ACTION_HOME)
                is Action.Scroll -> {
                    val metrics = service.resources.displayMetrics
                    val startX = when (action.direction) {
                        "left" -> metrics.widthPixels * 0.78f
                        "right" -> metrics.widthPixels * 0.22f
                        else -> metrics.widthPixels * 0.5f
                    }
                    val endX = when (action.direction) {
                        "left" -> metrics.widthPixels * 0.22f
                        "right" -> metrics.widthPixels * 0.78f
                        else -> startX
                    }
                    val startY = when (action.direction) {
                        "down" -> metrics.heightPixels * 0.35f
                        "up" -> metrics.heightPixels * 0.75f
                        else -> metrics.heightPixels * 0.5f
                    }
                    val endY = when (action.direction) {
                        "down" -> metrics.heightPixels * 0.75f
                        "up" -> metrics.heightPixels * 0.35f
                        else -> startY
                    }
                    val path = Path().apply { moveTo(startX, startY); lineTo(endX, endY) }
                    service.dispatchGesture(
                        android.accessibilityservice.GestureDescription.Builder()
                            .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 350))
                            .build(), null, null,
                    )
                }
                else -> false
                }
            }
            if (Looper.myLooper() == Looper.getMainLooper()) return execute()
            val latch = CountDownLatch(1)
            var accepted = false
            service.main.post { accepted = execute(); latch.countDown() }
            return runCatching { latch.await(2, TimeUnit.SECONDS) && accepted }.getOrDefault(false)
        }

        const val TICK_MS = 5_000L
        const val BLOCK_MS = 4_000L
        const val REACTION_MS = 2_500L
        const val SWIPE_DEBOUNCE_MS = 1_200L
        const val MONEY_READ_MS = 1_500L
        const val MONEY_SETTLE_MS = 400L
        const val BROWSER_GRACE_MS = 4_000L
        const val EVENING_SNOOZE_MS = 60 * 60_000L
        const val SYSTEM_UI = "com.android.systemui"
        const val YOUTUBE = "com.google.android.youtube"

        // Unverified against the phone's current versions: check with `adb shell uiautomator dump`.
        val URL_BARS = mapOf(
            "com.android.chrome" to "com.android.chrome:id/url_bar",
            "com.sec.android.app.sbrowser" to "com.sec.android.app.sbrowser:id/location_bar_edit_text",
        )
        val YOUTUBE_REEL_IDS = listOf(
            "com.google.android.youtube:id/reel_recycler",
            "com.google.android.youtube:id/reel_player_page_container",
        )

        // What must interrupt anything, including Jarvis himself.
        val URGENT = setOf(
            "com.samsung.android.dialer", "com.samsung.android.incallui", "com.android.server.telecom",
            "com.android.phone", "com.google.android.dialer", "com.sec.android.app.clockpackage",
            "com.google.android.deskclock", "com.samsung.android.emergency", "com.sec.android.emergencylauncher",
        )

        // Calls, messages, alarms and the way out (Settings) are never blocked.
        val ALWAYS_ALLOWED = URGENT + setOf(
            "com.samsung.android.messaging", "com.google.android.apps.messaging",
            "com.android.settings", "com.google.android.permissioncontroller",
            "com.sec.android.app.launcher",
        )
    }
}
