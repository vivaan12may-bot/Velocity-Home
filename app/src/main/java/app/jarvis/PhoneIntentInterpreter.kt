package app.jarvis

import android.content.Context
import org.json.JSONObject

/**
 * Converts ordinary conversational language into a small, allow-listed phone action.
 * The language model interprets intent; WatcherService remains the only UI executor.
 * Unknown, ambiguous, or unsupported requests return null and continue through normal chat.
 */
internal object PhoneIntentInterpreter {
    private const val MAX_INPUT = 1_000

    fun interpret(context: Context, profileId: String, spoken: String): Action? {
        val request = spoken.trim().take(MAX_INPUT)
        if (request.isBlank()) return null
        val prompt = buildString {
            append("<|im_start|>system\n")
            append("You are VELOCITY's phone-command intent parser. Interpret the user's meaning, not exact wording. ")
            append("Return exactly one JSON object and no markdown. Allowed actions: ")
            append("open_app with name; back; home; scroll with direction up/down; ")
            append("read_screen; tap with visible_label; type with text; submit_search; ")
            append("youtube_search_play with query and position 1..5; stop. ")
            append("Use {\"action\":\"none\"} for ordinary conversation, unsupported tasks, unclear intent, ")
            append("or requests that would send messages, call people, buy/pay, delete, publish, share, ")
            append("change security settings, access credentials, or bypass Android protections. ")
            append("Never invent missing app names, text, labels, or search terms. ")
            append("Do not turn a question about doing something into an instruction to do it. ")
            append("Only return an action when the user clearly directs VELOCITY to perform it. ")
            append("For compound requests, choose youtube_search_play only when the user clearly asks to search YouTube and play a numbered result. ")
            append("Examples: 'could you bring up YouTube' => open_app; ")
            append("'find Avengers on YouTube and play result three' => youtube_search_play; ")
            append("'I wonder how YouTube works' => none.\n")
            append("<|im_end|>\n")
            append("<|im_start|>user\n")
            append(request)
            append("\n<|im_end|>\n<|im_start|>assistant\n")
        }
        val raw = runCatching {
            val client = OpenRouterDirectClient(context)
            if (client.hasCredential()) {
                client.specialistChat(profileId, prompt).text
            } else {
                app.jarvis.brain.LocalBrain.generate(
                    context = context,
                    prompt = prompt,
                    profileId = profileId,
                    maxTokens = 96,
                    temperature = 0.1f,
                    topP = 0.8f
                )
            }
        }.getOrNull() ?: return null
        if (raw.startsWith("ERROR:", ignoreCase = true)) return null
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val json = runCatching { JSONObject(raw.substring(start, end + 1)) }.getOrNull() ?: return null
        return when (json.optString("action").trim().lowercase()) {
            "open_app" -> json.optString("name").trim().takeIf { it.isNotBlank() && it.length <= 80 }?.let(Action::OpenApp)
            "back" -> Action.GoBack
            "home" -> Action.GoHome
            "scroll" -> json.optString("direction").trim().lowercase().takeIf { it == "up" || it == "down" }?.let(Action::Scroll)
            "read_screen" -> Action.ReadScreen
            "tap" -> json.optString("visible_label").trim().takeIf { it.isNotBlank() && it.length <= 100 }?.let(Action::TapText)
            "type" -> json.optString("text").takeIf { it.isNotBlank() && it.length <= 500 }?.let(Action::TypeText)
            "submit_search" -> Action.SubmitSearch
            "youtube_search_play" -> {
                val query = json.optString("query").trim()
                val position = json.optInt("position", 0)
                if (query.isNotBlank() && query.length <= 120 && position in 1..5) {
                    Action.YouTubeSearchAndPlay(query, position)
                } else null
            }
            "stop" -> Action.StopPhoneControl
            else -> null
        }
    }
}
