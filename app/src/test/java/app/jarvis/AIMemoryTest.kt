package app.jarvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AIMemoryTest {

    @Test
    fun parsesSharedMemoryRequests() {
        val request = AIMemory.parseRememberCommand("Remember that I prefer lilac for AVA")
        assertEquals(AIMemory.SHARED_OWNER, request?.owner)
        assertEquals("I prefer lilac for AVA", request?.content)
    }

    @Test
    fun parsesAiSpecificMemoryRequests() {
        val request = AIMemory.parseRememberCommand("Remember for Friday: use Kotlin for this Android project")
        assertEquals("friday", request?.owner)
        assertEquals("use Kotlin for this Android project", request?.content)
    }

    @Test
    fun ignoresAmbiguousRememberSentences() {
        assertNull(AIMemory.parseRememberCommand("Remember to test the app"))
        assertNull(AIMemory.parseRememberCommand("Do you remember Friday?"))
    }

    @Test
    fun searchTermsRemoveCommonWordsAndDuplicates() {
        val terms = AIMemorySearch.terms("What do you remember about the Android project and Android memory?")
        assertTrue("android" in terms)
        assertTrue("project" in terms)
        assertEquals(terms.size, terms.distinct().size)
        assertTrue("what" !in terms)
    }
}
