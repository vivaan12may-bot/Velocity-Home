package app.jarvis.brain

import app.jarvis.OnlineBrainReply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun usesTheSameSpecialistsOfflineReplyWhenOnlineReplyIsMissingOrInvalid() {
        val offline = "Offline specialist result"
        val wrongModel = SpecialistModelRegistry.forProfile("ultron").onlineModelId
        assertEquals(
            offline,
            SpecialistOnlineReplyPolicy.selectReplyText(
                "friday",
                OnlineBrainReply("Wrong online result", wrongModel)
            ) { offline }
        )
        assertEquals(
            offline,
            SpecialistOnlineReplyPolicy.selectReplyText("friday", null) { offline }
        )
    }

    @Test
    fun prefersVerifiedOnlineReplyWithoutRunningOfflineInference() {
        val model = SpecialistModelRegistry.forProfile("edith").onlineModelId
        var offlineCalled = false
        val result = SpecialistOnlineReplyPolicy.selectReplyText(
            "edith",
            OnlineBrainReply("Verified online result", model)
        ) {
            offlineCalled = true
            "Offline result"
        }
        assertEquals("Verified online result", result)
        assertFalse(offlineCalled)
    }

    @Test
    fun invokesOfflineInferenceWhenOnlineResponseIsInvalid() {
        val wrongModel = SpecialistModelRegistry.forProfile("ultron").onlineModelId
        var offlineCalled = false
        val result = SpecialistOnlineReplyPolicy.selectReplyText(
            "friday",
            OnlineBrainReply("Wrong online result", wrongModel)
        ) {
            offlineCalled = true
            "Offline result"
        }
        assertEquals("Offline result", result)
        assertTrue(offlineCalled)
    }
}
