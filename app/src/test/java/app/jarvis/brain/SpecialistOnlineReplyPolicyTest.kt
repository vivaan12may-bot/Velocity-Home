package app.jarvis.brain

import app.jarvis.OnlineBrainReply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpecialistOnlineReplyPolicyTest {
    @Test
    fun acceptsOnlyTheRegisteredOnlineModelForTheRequestedSpecialist() {
        val expected = SpecialistModelRegistry.forProfile("friday").onlineModelId
        val accepted = SpecialistOnlineReplyPolicy.accept(
            "friday",
            OnlineBrainReply("A valid coding response.", expected)
        )
        assertEquals(expected, accepted?.modelId)
    }

    @Test
    fun rejectsAResponseFromAnotherSpecialistsModel() {
        val wrongModel = SpecialistModelRegistry.forProfile("ultron").onlineModelId
        assertNull(
            SpecialistOnlineReplyPolicy.accept(
                "friday",
                OnlineBrainReply("Wrong specialist response.", wrongModel)
            )
        )
    }

    @Test
    fun rejectsBlankAndErrorResponsesSoOfflineFallbackCanRun() {
        val expected = SpecialistModelRegistry.forProfile("ava").onlineModelId
        assertNull(SpecialistOnlineReplyPolicy.accept("ava", OnlineBrainReply(" ", expected)))
        assertNull(SpecialistOnlineReplyPolicy.accept("ava", OnlineBrainReply("ERROR: provider failed", expected)))
        assertNull(SpecialistOnlineReplyPolicy.accept("ava", null))
    }
}
