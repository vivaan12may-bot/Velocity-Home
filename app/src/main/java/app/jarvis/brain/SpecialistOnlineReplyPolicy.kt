package app.jarvis.brain

import app.jarvis.OnlineBrainReply

/**
 * Accepts an online response only when it came from the exact model registered
 * for the requested VELOCITY identity. A null result tells the caller to use
 * that same identity's offline model.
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
}
