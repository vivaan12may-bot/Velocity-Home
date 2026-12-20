package app.jarvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpecialistDelegationRouterTest {

    @Test
    fun routesClearCodingRequestsToFriday() {
        assertEquals("friday", SpecialistDelegationRouter.route("Please debug this Kotlin code")?.profileId)
        assertEquals("friday", SpecialistDelegationRouter.route("Help me write a Python program")?.profileId)
    }

    @Test
    fun routesResearchRequestsToUltron() {
        assertEquals("ultron", SpecialistDelegationRouter.route("Research this and find sources")?.profileId)
        assertEquals("ultron", SpecialistDelegationRouter.route("Fact check this claim")?.profileId)
    }

    @Test
    fun routesPlanningRequestsToEdith() {
        assertEquals("edith", SpecialistDelegationRouter.route("Help me plan my project timeline")?.profileId)
        assertEquals("edith", SpecialistDelegationRouter.route("Create a roadmap for this project")?.profileId)
    }

    @Test
    fun routesLearningAndCreativeRequestsToAva() {
        assertEquals("ava", SpecialistDelegationRouter.route("Teach me this concept")?.profileId)
        assertEquals("ava", SpecialistDelegationRouter.route("Brainstorm creative ideas")?.profileId)
    }

    @Test
    fun imageInputAlwaysGoesToVision() {
        assertEquals("vision", SpecialistDelegationRouter.route("What is in this picture?", hasImage = true)?.profileId)
    }

    @Test
    fun ordinaryOrAmbiguousConversationStaysWithJarvis() {
        assertNull(SpecialistDelegationRouter.route("Hey, how are you?"))
        assertNull(SpecialistDelegationRouter.route("Tell me something interesting"))
        assertNull(SpecialistDelegationRouter.route("I like learning about programming"))
    }

    @Test
    fun equalSpecialistSignalsDoNotForceDelegation() {
        assertNull(SpecialistDelegationRouter.route("Teach me Kotlin code and create a roadmap"))
    }
    @Test
    fun manualSpecialistSelectionTakesPriorityOverAutomaticRouting() {
        assertNull(SpecialistDelegationRouter.routeForActiveProfile("friday", "Please research this and find sources"))
        assertNull(SpecialistDelegationRouter.routeForActiveProfile("ultron", "Write code and debug this"))
        assertNull(SpecialistDelegationRouter.routeForActiveProfile("vision", "What is in this picture?", hasImage = true))
    }

    @Test
    fun automaticRoutingRunsOnlyWhileJarvisIsSelected() {
        assertEquals(
            "friday",
            SpecialistDelegationRouter.routeForActiveProfile("jarvis", "Please debug this Kotlin code")?.profileId
        )
        assertNull(SpecialistDelegationRouter.routeForActiveProfile("ava", "Teach me this concept"))
    }

}
