package app.jarvis

/** Pure prompt parsing and image-input rules shared by the direct API client and JVM tests. */
internal object OpenRouterPromptCodec {
    data class Message(val role: String, val content: String)

    private val messagePattern = Regex(
        "<\\|im_start\\|>(system|user|assistant)\\n(.*?)<\\|im_end\\|>",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    fun parsePrompt(prompt: String): List<Message> {
        val parsed = messagePattern.findAll(prompt).map { match ->
            Message(
                role = match.groupValues[1],
                content = match.groupValues[2].trim()
            )
        }.toList()
        return parsed.ifEmpty { listOf(Message("user", prompt)) }
    }

    fun lastUserText(messages: List<Message>): String =
        messages.lastOrNull { it.role == "user" }?.content
            ?: "Please analyse the supplied image."

    fun validateImageInput(
        profileId: String,
        imageBase64: String?,
        imageMimeType: String
    ) {
        require(imageBase64 == null || profileId.equals("vision", ignoreCase = true)) {
            "Only VISION can send image input."
        }
        require(imageBase64 == null || imageBase64.isNotBlank()) {
            "The image data is empty."
        }
        require(imageMimeType in setOf("image/jpeg", "image/png", "image/webp")) {
            "Unsupported image type."
        }
    }
}
