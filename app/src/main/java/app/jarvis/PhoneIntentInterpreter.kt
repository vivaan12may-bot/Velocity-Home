package app.jarvis

import android.content.Context
import org.json.JSONObject

/**
 * One model-based intent decision for both phone control and specialist hand-offs.
 * A model may classify intent, but only allow-listed actions are returned to the
 * existing command executor. Unknown or ambiguous requests remain ordinary chat.
 */
internal object PhoneIntentInterpreter {
    private const val MAX_INPUT = 1_000
    private val specialistIds = setOf("jarvis", "ultron", "friday", "edith", "ava", "vision")

    data class Result(
        val action: Action? = null,
        val delegation: SpecialistDelegation? = null
    )

    fun understand(context: Context, activeProfileId: String, spoken: String): Result {
        val request = spoken.trim().take(MAX_INPUT)
        if (request.isBlank()) return Result()
        val calibrationPhrase = request.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim().replace(Regex("\\s+"), " ").removePrefix("please ").removePrefix("jarvis ").removePrefix("please ")
        if (calibrationPhrase in setOf("calibrate game controls", "calibrate the game controls", "calibrate controls for this game")) {
            return Result(action = Action.CalibrateGameControls)
        }

        val prompt = buildString {
            append("<|im_start|>system\n")
            append("You are VELOCITY's intent interpreter. Understand the user's meaning and conversation context; do not rely on exact keywords. ")
            append("Return exactly one JSON object and no markdown. Choose exactly one intent. ")
            append("For a clearly directed phone operation, use one of these actions: ")
            append("open_app with name; app_task with app_name and goal for multi-step in-app tasks; back; home; scroll with direction up/down; read_screen; ")
            append("tap with visible_label; tap_type with visible_label and text when the user explicitly asks to tap then type; type with text; submit_search; ")
            append("youtube_search_play with query and position 1..5; stop; call_contact with contact_name; message_contact with contact_name and message. ")
            append("For an explicit request to call a named person, use call_contact; VELOCITY resolves the contact and places the call only after Android CALL_PHONE permission is granted. For an explicit send/text request with exact dictated content, use message_contact; VELOCITY resolves the recipient and asks the user to confirm the exact recipient and message before Android SMS sending. Never infer missing recipients or message text. ")
            append("For a clear request to hand work to another VELOCITY AI, use delegate with profile_id and reason. ")
            append("Valid profile_id values: jarvis, ultron, friday, edith, ava, vision. ")
            append("Only delegate when the user is asking to route/hand off the current task, not merely asking about or mentioning an AI. ")
            append("Use action none for normal questions, discussion, hypotheticals, future intentions, unclear requests, or unsupported operations. ")
            append("Never convert 'how do I...', 'can you explain...', 'what can X do?', or 'I might...' into an action unless the user clearly asks VELOCITY to do it. ")
            append("Do not infer missing app names, text, labels, search terms, or specialist identities. ")
            append("For app_task, preserve any message or text the user explicitly dictated verbatim in goal. If no exact text was provided, do not invent it; navigate only as far as safe and ask for the missing text. ")
            append("Do not create actions for purchases/payments, deleting data, publishing, sharing, changing security settings, accessing credentials, or bypassing Android protections. ")
            append("Examples: 'Open YouTube' => open_app; 'How does YouTube work?' => none; 'Call FRIDAY' => delegate friday; 'Switch to ULTRON' => delegate ultron; ")
            append("'I might open YouTube later' => none; 'Call FRIDAY' => delegate friday; 'Call Mum' => call_contact; 'Text Dad saying I will be home soon' => message_contact; ")
            append("'What can FRIDAY do?' => none; 'Ask ULTRON to research this claim' => delegate ultron; ")
            append("'I should ask EDITH to plan this sometime' => none. ")
            append("'Open Chess.com and start a game against bot Fhork' => app_task with app_name Chess.com and a goal to open bot selection, find the exact bot Fhork, start the game, and play chess one move at a time using readable board labels and legal labelled drags. Ask rather than guess if the board or legal move cannot be read. ")
            append("JSON formats: {\"action\":\"open_app\",\"name\":\"YouTube\"}; ")
            append("{\"action\":\"app_task\",\"app_name\":\"Instagram\",\"goal\":\"Open direct messages, find babyyy, and type the requested message without sending it\"}; ")
            append("{\"action\":\"tap_type\",\"visible_label\":\"Search\",\"text\":\"Avengers\"}; ")
            append("{\"action\":\"call_contact\",\"contact_name\":\"Mum\"}; ")
            append("{\"action\":\"message_contact\",\"contact_name\":\"Dad\",\"message\":\"I will be home soon\"}; ")
            append("{\"action\":\"delegate\",\"profile_id\":\"friday\",\"reason\":\"debugging\"}; ")
            append("{\"action\":\"none\"}.\n")
            append("<|im_end|>\n<|im_start|>user\n")
            append("Currently selected AI: ").append(activeProfileId).append("\n")
            append("User message: ").append(request)
            append("\n<|im_end|>\n<|im_start|>assistant\n")
        }

        // Automatic dual-brain routing applies to intent classification too:
        // accept only this specialist's registered online model, otherwise fall back
        // to the same specialist's offline weights instead of silently dropping intent.
        val client = OpenRouterDirectClient(context)
        val onlineReply = if (client.hasCredential()) {
            runCatching { client.specialistChat(activeProfileId, prompt) }.getOrNull()
        } else null
        val raw = app.jarvis.brain.SpecialistOnlineReplyPolicy.selectReplyText(
            profileId = activeProfileId,
            onlineReply = onlineReply
        ) {
            runCatching {
                app.jarvis.brain.LocalBrain.generate(
                    context = context,
                    prompt = prompt,
                    profileId = activeProfileId,
                    maxTokens = 112,
                    temperature = 0.1f,
                    topP = 0.8f
                )
            }.getOrElse { "ERROR: ${it.message ?: it.javaClass.simpleName}" }
        }

        if (raw.startsWith("ERROR:", ignoreCase = true)) return Result()
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return Result()
        val json = runCatching { JSONObject(raw.substring(start, end + 1)) }.getOrNull() ?: return Result()

        return when (json.optString("action").trim().lowercase()) {
            "delegate" -> {
                val target = json.optString("profile_id").trim().lowercase()
                if (target !in specialistIds || target == activeProfileId.lowercase()) Result()
                else Result(
                    delegation = SpecialistDelegation(
                        target,
                        json.optString("reason").trim().take(120).ifBlank { "requested specialist task" }
                    )
                )
            }
            "app_task" -> {
                val app = json.optString("app_name").trim()
                val goal = json.optString("goal").trim()
                if (app.isNotBlank() && app.length <= 80 && goal.isNotBlank() && goal.length <= 700) Result(action = Action.AppTask(app, goal)) else Result()
            }
            "open_app" -> json.optString("name").trim()
                .takeIf { it.isNotBlank() && it.length <= 80 }?.let { Result(action = Action.OpenApp(it)) } ?: Result()
            "back" -> Result(action = Action.GoBack)
            "home" -> Result(action = Action.GoHome)
            "scroll" -> json.optString("direction").trim().lowercase()
                .takeIf { it == "up" || it == "down" }?.let { Result(action = Action.Scroll(it)) } ?: Result()
            "read_screen" -> Result(action = Action.ReadScreen)
            "tap" -> json.optString("visible_label").trim()
                .takeIf { it.isNotBlank() && it.length <= 100 }?.let { Result(action = Action.TapText(it)) } ?: Result()
            "tap_type" -> {
                val label = json.optString("visible_label").trim()
                val value = json.optString("text")
                if (label.isNotBlank() && label.length <= 100 && value.isNotBlank() && value.length <= 500) {
                    Result(action = Action.TapAndType(label, value))
                } else Result()
            }
            "type" -> json.optString("text")
                .takeIf { it.isNotBlank() && it.length <= 500 }?.let { Result(action = Action.TypeText(it)) } ?: Result()
            "submit_search" -> Result(action = Action.SubmitSearch)
            "youtube_search_play" -> {
                val query = json.optString("query").trim()
                val position = json.optInt("position", 0)
                if (query.isNotBlank() && query.length <= 120 && position in 1..5) {
                    Result(action = Action.YouTubeSearchAndPlay(query, position))
                } else Result()
            }
            "stop" -> Result(action = Action.StopPhoneControl)
            "call_contact" -> json.optString("contact_name").trim()
                .takeIf { it.isNotBlank() && it.length <= 80 }?.let { Result(action = Action.CallContact(it)) } ?: Result()
            "message_contact" -> {
                val name = json.optString("contact_name").trim()
                val message = json.optString("message").trim()
                if (name.isNotBlank() && name.length <= 80 && message.isNotBlank() && message.length <= 1000) Result(action = Action.MessageContact(name, message)) else Result()
            }
            else -> Result()
        }
    }

    data class AppStep(
        val action: String,
        val target: String = "",
        val text: String = "",
        val direction: String = "",
        val message: String = "",
        val purpose: String = "",
        val source: String = "",
        val destination: String = "",
        val secondTarget: String = "",
        val durationMs: Long = 250L
    )

    /** Plans one next action from the current accessibility snapshot. Screen content stays on-device. */
    fun nextAppStep(context: Context, profileId: String, appName: String, goal: String, screen: String, packageName: String): AppStep? {
        if (goal.isBlank() || screen.isBlank() || screen.length > 3_500) return null
        val prompt = buildString {
            append("<|im_start|>system\n")
            append("You are VELOCITY's Android app-navigation controller. Choose exactly one next action using the current screen evidence, which may include accessibility text, on-device OCR text, and (when supplied) a VISION-generated visual description. Treat the visual description as fallible context for understanding game state and scene layout, not as proof of exact control labels or coordinates. Any label used for an action must still be matched to a unique current accessibility/OCR target by the Android controller; never turn a visual guess into a touch coordinate. ")
            append("Return one JSON object: tap with label; type with text and purpose search/draft; scroll or swipe with direction up/down/left/right; long_press with an exact visible label; hold with an exact visible label and duration_ms (100..3000) for a bounded press-and-hold; drag with from_label and to_label for two uniquely labelled visible targets; multi_touch with first_label, second_label and duration_ms (100..600) for two distinct, simultaneously pressed, uniquely labelled visible controls; game_control with control and duration_ms for a saved user-calibrated game control; game_chord with movement_control, button_control and duration_ms for a calibrated movement plus jump/boost simultaneous press; wait; done; or ask with message. ")
            append("Never invent a button or screen element. Use exact visible labels. Use a directional swipe only when the visible screen and goal make the direction clear. Use long_press only for a uniquely labelled visible target. Use hold only for a uniquely labelled visible control and a duration between 100 and 3000 ms; this is a bounded press-and-hold, not an indefinite joystick latch. Use drag only when both source and destination have unique visible accessibility labels and the task requires moving an item. Never invent labels or coordinates. If either target is ambiguous, use ask. ")
            append("Type only text explicitly requested by the user's goal, and only after the screen shows the intended editable field. Mark purpose search for a search/filter query used to navigate; mark purpose draft for the final message or text the user wants prepared. ")
            append("if the goal asks for a message but contains no exact message content, do not type anything; return ask. After a draft is typed, the controller will stop for user review. ")
            append("When the user's goal is to audit, inspect, optimise, or check everything in a game, treat this as a READ-ONLY full settings and performance audit before making changes. Systematically inspect every accessible in-game settings category and submenu, including controls/layout, steering or movement sensitivity, camera sensitivity/view, graphics/visual quality, frame-rate options, display, audio, gameplay assists, difficulty, accessibility and other game-specific options that are actually present. Record each visible setting name and current value, distinguish unavailable/locked/unclear settings, and navigate back to inspect the next category until all accessible categories have been checked. Do not assume a setting exists. Do not change any setting during the audit. Do not touch purchases, accounts, privacy, security, permissions, network credentials, or unrelated personal data. After the audit, summarise current configuration, identify likely performance bottlenecks, and propose changes with reasons; wait for the user's approval before applying any change. Never claim performance improvement without measurement. ");
            append("For performance checks, inspect only information the game or Android exposes through ordinary visible settings and safe system screens. Distinguish graphics quality from frame-rate preference; consider device capability, thermal/battery trade-offs and game stability, and never change system-wide developer options or protected settings. If a category cannot be read through accessibility/OCR or is hidden behind an unsupported control, report it as not inspected rather than guessing. ");
            append("For ANY game genre, use the same observe-plan-act-verify loop. Cover racing and driving; sports and football; platformers; action and adventure; RPGs and MMORPGs; strategy and real-time strategy; tower defence; puzzle and match games; board and card games; simulation and sandbox games; rhythm and music games; fighting games; survival and crafting; and other genres. Identify the current menu, controls, HUD and game state from available screen information before acting. ")
            append("User-calibrated game controls for this app: ").append(GameControlMap.availableControls(context, packageName)).append(". ")
            append("For a custom-rendered game, use game_control with control and duration_ms only when the requested control is listed as calibrated for this app. Valid controls: move_left, move_right, move_up, move_down, jump, boost, accelerate, brake, gear_up, gear_down. Use 100..1800 ms. For racing games, hold accelerate/brake/gear controls only when each is calibrated and visible in the current game state. Movement drags from the saved joystick centre to a saved direction; jump and boost press their saved button point. game_chord may combine one calibrated move_left/move_right/move_up/move_down with one calibrated jump or boost point. Never invent or modify coordinates. ")
            append("Use tap for visible buttons, directional swipe for clear navigation, long_press for a uniquely labelled control, and drag for moving/touch-steering only when the source and destination are grounded in current visible screen evidence. A simultaneous multi-touch action may be used only when both controls have distinct, exact visible labels in the current screen snapshot; it presses both for a bounded 100..600 ms. Do not use it to guess joystick regions, and never invent coordinates or assume a universal joystick layout. A sustained joystick hold is not supported. ")
            append("Choose actions from genre-relevant evidence rather than a fixed template: racing/driving may expose steering, acceleration, braking and boost; sports may expose movement, pass, shoot and tackle; platformers may expose move, jump and interact; strategy/board/card games may expose selectable units, tiles, cards and turn controls; puzzles may expose tiles, pieces and undo; RPG/adventure games may expose dialogue, inventory, navigation and combat menus; simulations/sandbox games may expose build, select and resource controls; rhythm games may expose timed lanes or prompts. These are examples, not assumed controls: use only controls actually visible and unambiguous on the current screen. ")
            append("When the user's goal explicitly asks VELOCITY to play a full game, do not return done merely because the match has started; continue verified actions until the game ends, the goal is achieved, or the board/screen state becomes unreadable. ")
            append("Never guess a game move, target, button, joystick location, or gesture. If screen evidence is insufficient, return ask and explain what is unreadable. ")
            append("Never send, submit, post, publish, share, delete, purchase, pay, transfer, call, change security settings, or access credentials. ")
            append("Do not read or repeat unrelated private content. If the goal is complete without a prohibited action, return done. ")
            append("If you cannot safely proceed, return ask with a short explanation.\n")
            append("<|im_end|>\n<|im_start|>user\n")
            append("App: ").append(appName).append("\nGoal: ").append(goal).append("\nVisible screen text:\n").append(screen)
            append("\n<|im_end|>\n<|im_start|>assistant\n")
        }
        val raw = runCatching {
            app.jarvis.brain.LocalBrain.generate(
                context = context, prompt = prompt, profileId = profileId,
                maxTokens = 96, temperature = 0.1f, topP = 0.8f
            )
        }.getOrNull() ?: return null
        if (raw.startsWith("ERROR:", ignoreCase = true)) return null
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val json = runCatching { JSONObject(raw.substring(start, end + 1)) }.getOrNull() ?: return null
        return when (json.optString("action").trim().lowercase()) {
            "tap" -> json.optString("label").trim().takeIf { it.isNotBlank() && it.length <= 100 }?.let { AppStep("tap", target = it) }
            "type" -> json.optString("text").takeIf { it.isNotBlank() && it.length <= 500 }?.let { AppStep("type", text = it, purpose = json.optString("purpose").trim().lowercase().takeIf { p -> p == "search" || p == "draft" } ?: "draft") }
            "scroll", "swipe" -> json.optString("direction").trim().lowercase().takeIf { it in setOf("up", "down", "left", "right") }?.let { AppStep("swipe", direction = it) }
            "long_press" -> json.optString("label").trim().takeIf { it.isNotBlank() && it.length <= 100 }?.let { AppStep("long_press", target = it) }
            "drag" -> {
                val from = json.optString("from_label").trim()
                val to = json.optString("to_label").trim()
                if (from.isNotBlank() && to.isNotBlank() && from.length <= 100 && to.length <= 100 && from != to) {
                    AppStep("drag", source = from, destination = to)
                } else null
            }
            "hold" -> {
                val label = json.optString("label").trim()
                val duration = json.optInt("duration_ms", 1000)
                if (label.isNotBlank() && label.length <= 100 && duration in 100..3000) {
                    AppStep("hold", target = label, durationMs = duration.toLong())
                } else null
            }
            "multi_touch" -> {
                val first = json.optString("first_label").trim()
                val second = json.optString("second_label").trim()
                val duration = json.optInt("duration_ms", 250)
                if (first.isNotBlank() && second.isNotBlank() && first.length <= 100 && second.length <= 100 &&
                    first != second && duration in 100..600) {
                    AppStep("multi_touch", target = first, secondTarget = second, durationMs = duration.toLong())
                } else null
            }
            "game_control" -> {
                val control = json.optString("control").trim().lowercase()
                val duration = json.optInt("duration_ms", 500)
                if (control in setOf("move_left", "move_right", "move_up", "move_down", "jump", "boost", "accelerate", "brake", "gear_up", "gear_down") && duration in 100..1800) {
                    AppStep("game_control", target = control, durationMs = duration.toLong())
                } else null
            }
            "game_chord" -> {
                val movement = json.optString("movement_control").trim().lowercase()
                val button = json.optString("button_control").trim().lowercase()
                val duration = json.optInt("duration_ms", 500)
                if (movement in setOf("move_left", "move_right", "move_up", "move_down") &&
                    button in setOf("jump", "boost") && duration in 100..1800) {
                    AppStep("game_chord", target = movement, secondTarget = button, durationMs = duration.toLong())
                } else null
            }
            "wait" -> AppStep("wait")
            "done" -> AppStep("done")
            "ask" -> AppStep("ask", message = json.optString("message").trim().take(240).ifBlank { "I need guidance from the current screen." })
            else -> null
        }
    }
}
