package app.jarvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AIProfileCommandTest {

    @Test
    fun recognisesEveryManualAiCall() {
        assertEquals("jarvis", AIProfile.callCommand("Call Jarvis")?.id)
        assertEquals("ultron", AIProfile.callCommand("JARVIS, call ULTRON")?.id)
        assertEquals("edith", AIProfile.callCommand("Switch to Edith")?.id)
        assertEquals("friday", AIProfile.callCommand("Call Friday")?.id)
        assertEquals("ava", AIProfile.callCommand("Activate AVA")?.id)
        assertEquals("vision", AIProfile.callCommand("Bring Vision online")?.id)
    }

    @Test
    fun recognisesReturnToJarvisCommands() {
        assertEquals("jarvis", AIProfile.callCommand("JARVIS, return")?.id)
        assertEquals("jarvis", AIProfile.callCommand("Go back to Jarvis")?.id)
        assertEquals("jarvis", AIProfile.callCommand("Switch back")?.id)
    }

    @Test
    fun doesNotTreatOrdinaryMentionsAsSwitchCommands() {
        assertNull(AIProfile.callCommand("Friday helped me yesterday"))
        assertNull(AIProfile.callCommand("I want to learn vision"))
        assertNull(AIProfile.callCommand("Can you call my friend Friday?"))
    }
}
