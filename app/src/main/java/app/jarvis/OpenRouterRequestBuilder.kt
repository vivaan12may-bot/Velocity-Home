package app.jarvis

import app.jarvis.brain.SpecialistModelRegistry
import org.json.JSONArray
import org.json.JSONObject

/** Pure OpenRouter request construction so routing and payload rules can be unit-tested. */
internal object OpenRouterRequestBuilder {
    fun build(
        profileId: String,
        spec: SpecialistModelRegistry.ModelSpec,
        messages: JSONArray,
        imageBase64: String? = null,
        imageMimeType: String = "image/jpeg",
        imagePrompt: String = "Please analyse the supplied image."
    ): JSONObject {
        OpenRouterPromptCodec.validateImageInput(profileId, imageBase64, imageMimeType)

        if (imageBase64 != null) {
            val imageContent = JSONArray()
                .put(JSONObject().put("type", "text").put("text", imagePrompt))
                .put(
                    JSONObject()
                        .put("type", "image_url")
                        .put(
                            "image_url",
                            JSONObject().put("url", "data:$imageMimeType;base64,$imageBase64")
                        )
                )
            val lastUser = (messages.length() - 1 downTo 0)
                .firstOrNull { messages.getJSONObject(it).optString("role") == "user" }
            if (lastUser == null) {
                messages.put(JSONObject().put("role", "user").put("content", imageContent))
            } else {
                messages.getJSONObject(lastUser).put("content", imageContent)
            }
        }

        val request = JSONObject()
            .put("model", spec.onlineModelId)
            .put("messages", messages)
            .put("max_tokens", 1200)
            .put("temperature", 0.7)

        if (profileId.equals("ultron", ignoreCase = true)) {
            request.put(
                "tools",
                JSONArray().put(
                    JSONObject()
                        .put("type", "openrouter:web_search")
                        .put("parameters", JSONObject().put("max_total_results", 5).put("max_uses", 1))
                )
            )
        }
        return request
    }
}
