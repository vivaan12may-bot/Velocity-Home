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

        val prompt = buildString {
            append("<|im_start|>system\n")
            append("You are VELOCITY's intent interpreter. Understand the user's meaning and conversation context; do not rely on exact keywords. ")
            append("Return exactly one JSON object and no markdown. Choose exactly one intent. ")
            append("For a clearly directed phone operation, use one of these actions: ")
            append("open_app with name; back; home; scroll with direction up/down; read_screen; ")
            append("tap with visible_label; tap_type with visible_label and text when the user explicitly asks to tap then type; type with text; submit_search; ")
            append("youtube_search_play with query and position 1..5; stop; call_contact with contact_name; message_contact with contact_name and message. ")
            append("For clear requests to call or text a named person, use call_contact or message_contact. Lookup stays local and opens the native dialler or SMS composer; never call or send directly. ")
            append("For a clear request to hand work to another VELOCITY AI, use delegate with profile_id and reason. ")
            append("Valid profile_id values: jarvis, ultron, friday, edith, ava, vision. ")
            append("Only delegate when the user is asking to route/hand off the current task, not merely asking about or mentioning an AI. ")
            append("Use action none for normal questions, discussion, hypotheticals, future intentions, unclear requests, or unsupported operations. ")
            append("Never convert 'how do I...', 'can you explain...', 'what can X do?', or 'I might...' into an action unless the user clearly asks VELOCITY to do it. ")
            append("Do not infer missing app names, text, labels, search terms, or specialist identities. ")
            append("Do not create actions for purchases/payments, deleting data, publishing, sharing, changing security settings, accessing credentials, or bypassing Android protections. ")
            append("Examples: 'Open YouTube' => open_app; 'How does YouTube work?' => none; 'Call FRIDAY' => delegate friday; 'Switch to ULTRON' => delegate ultron; ")
            append("'I might open YouTube later' => none; 'Call FRIDAY' => delegate friday; 'Call Mum' => call_contact; 'Text Dad saying I will be home soon' => message_contact; ")
            append("'What can FRIDAY do?' => none; 'Ask ULTRON to research this claim' => delegate ultron; ")
            append("'I should ask EDITH to plan this sometime' => none. ")
            append("JSON formats: {\"action\":\"open_app\",\"name\":\"YouTube\"}; ")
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

        val raw = runCatching {
            val client = OpenRouterDirectClient(context)
            if (client.hasCredential()) {
                client.specialistChat(activeProfileId, prompt).text
            } else {
                app.jarvis.brain.LocalBrain.generate(
                    context = context,
                    prompt = prompt,
                    profileId = activeProfileId,
                    maxTokens = 112,
                    temperature = 0.1f,
                    topP = 0.8f
                )
            }
        }.getOrNull() ?: return Result()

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
}
