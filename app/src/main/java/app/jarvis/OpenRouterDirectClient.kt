package app.jarvis

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Direct phone-to-OpenRouter specialist inference. No intermediate gateway is required. */
class OpenRouterDirectClient(context: Context) {
    private val credentials = OpenRouterCredentialStore(context)

    fun hasCredential(): Boolean = credentials.hasCredential()

    fun specialistChat(
        profileId: String,
        prompt: String,
        imageBase64: String? = null,
        imageMimeType: String = "image/jpeg"
    ): OnlineBrainReply {
        val apiKey = credentials.read()
            ?: throw IllegalStateException("No OpenRouter API key is configured.")
        val spec = app.jarvis.brain.SpecialistModelRegistry.forProfile(profileId)
        require(prompt.isNotBlank()) { "The online prompt is empty." }
        require(imageBase64 == null || spec.modality == app.jarvis.brain.SpecialistModelRegistry.Modality.VISION) {
            "Only VISION can send image input."
        }
        require(imageMimeType in setOf("image/jpeg", "image/png", "image/webp")) {
            "Unsupported image type."
        }

        val messages = promptMessages(prompt)
        if (imageBase64 != null) {
            val imageContent = JSONArray()
                .put(JSONObject().put("type", "text").put("text", lastUserText(messages)))
                .put(JSONObject().put("type", "image_url").put(
                    "image_url",
                    JSONObject().put("url", "data:$imageMimeType;base64,$imageBase64")
                ))
            val lastUser = (messages.length() - 1 downTo 0)
                .firstOrNull { messages.getJSONObject(it).optString("role") == "user" }
            if (lastUser == null) {
                messages.put(JSONObject().put("role", "user").put("content", imageContent))
            } else {
                messages.getJSONObject(lastUser).put("content", imageContent)
            }
        }

        val requestBody = JSONObject()
            .put("model", spec.onlineModelId)
            .put("messages", messages)
            .put("max_tokens", 1200)
            .put("temperature", 0.7)
        if (profileId == "ultron") {
            requestBody.put("tools", JSONArray().put(
                JSONObject()
                    .put("type", "openrouter:web_search")
                    .put("parameters", JSONObject().put("max_total_results", 5))
            ))
        }

        val connection = (URL(OPENROUTER_URL).openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = 5_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("Authorization", "Bearer $apiKey")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("HTTP-Referer", "https://github.com/vivaan12may-bot/Velocity-Home")
            connection.setRequestProperty("X-Title", "VELOCITY")
            connection.outputStream.use { it.write(requestBody.toString().toByteArray(Charsets.UTF_8)) }

            val status = connection.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("OpenRouter request failed (HTTP $status). Check the key, model access and provider usage limits.")
            }
            val result = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val choices = result.optJSONArray("choices")
                ?: throw IllegalStateException("OpenRouter returned no choices.")
            if (choices.length() == 0) throw IllegalStateException("OpenRouter returned an empty response.")
            val responseMessage = choices.getJSONObject(0).optJSONObject("message")
                ?: throw IllegalStateException("OpenRouter returned no message.")
            val contentValue = responseMessage.opt("content")
            val text = when (contentValue) {
                is String -> contentValue
                is JSONArray -> buildString {
                    for (i in 0 until contentValue.length()) {
                        val part = contentValue.optJSONObject(i) ?: continue
                        if (part.optString("type") == "text") append(part.optString("text"))
                    }
                }
                else -> ""
            }.trim()
            val returnedModel = result.optString("model").trim()
            if (text.isBlank()) throw IllegalStateException("OpenRouter returned no text.")
            if (returnedModel.isBlank()) throw IllegalStateException("OpenRouter did not identify the returned model.")
            return OnlineBrainReply(text, returnedModel)
        } finally {
            connection.disconnect()
        }
    }

    /** Convert the app's existing role-tagged prompt into real API chat messages. */
    private fun promptMessages(prompt: String): JSONArray {
        val pattern = Regex("<\\|im_start\\|>(system|user|assistant)\\n(.*?)<\\|im_end\\|>", setOf(RegexOption.DOT_MATCHES_ALL))
        val messages = JSONArray()
        pattern.findAll(prompt).forEach { match ->
            messages.put(
                JSONObject()
                    .put("role", match.groupValues[1])
                    .put("content", match.groupValues[2].trim())
            )
        }
        if (messages.length() == 0) {
            messages.put(JSONObject().put("role", "user").put("content", prompt))
        }
        return messages
    }

    private fun lastUserText(messages: JSONArray): String {
        for (index in messages.length() - 1 downTo 0) {
            val item = messages.getJSONObject(index)
            if (item.optString("role") == "user") return item.optString("content")
        }
        return "Please analyse the supplied image."
    }

    private companion object {
        const val OPENROUTER_URL = "https://openrouter.ai/api/v1/chat/completions"
    }
}
