package app.jarvis.brain

import app.jarvis.OnlineBrainReply

/**
 * Accepts an online response only when it came from the exact model registered
 * for the requested VELOCITY identity. Invalid or unavailable online replies
 * fall back lazily to that same identity's offline response.
 */
object SpecialistOnlineReplyPolicy {
    fun accept(profileId: String, reply: OnlineBrainReply?): OnlineBrainReply? {
        if (reply == null) return null
        val expectedModel = SpecialistModelRegistry.forProfile(profileId).onlineModelId
        return reply.takeIf {
            it.text.isNotBlank() &&
                it.modelId == expectedModel &&
                !it.text.startsWith("ERROR:", ignoreCase = true)
        }
    }

    fun selectReplyText(
        profileId: String,
        onlineReply: OnlineBrainReply?,
        offlineReply: () -> String
    ): String = accept(profileId, onlineReply)?.text ?: offlineReply()
}
