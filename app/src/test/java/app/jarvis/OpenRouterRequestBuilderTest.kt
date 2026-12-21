package app.jarvis

import app.jarvis.brain.SpecialistModelRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenRouterRequestBuilderTest {
    @Test
    fun assignsTheRequestedSpecialistsRegisteredModel() {
        val spec = SpecialistModelRegistry.forProfile("friday")
        val request = OpenRouterRequestBuilder.build(
            profileId = "friday",
            spec = spec,
            messages = JSONArray().put(
                JSONObject().put("role", "user").put("content", "Fix this Kotlin error.")
            )
        )

        assertEquals(SpecialistModelRegistry.FRIDAY_ONLINE, request.getString("model"))
        assertEquals("Fix this Kotlin error.", request.getJSONArray("messages")
            .getJSONObject(0).getString("content"))
        assertFalse(request.has("tools"))
    }

    @Test
    fun addsWebSearchOnlyForUltron() {
        val spec = SpecialistModelRegistry.forProfile("ultron")
        val request = OpenRouterRequestBuilder.build(
            profileId = "ultron",
            spec = spec,
            messages = JSONArray().put(
                JSONObject().put("role", "user").put("content", "Research this.")
            )
        )

        val tool = request.getJSONArray("tools").getJSONObject(0)
        assertEquals("openrouter:web_search", tool.getString("type"))
        assertEquals(
            5,
            tool.getJSONObject("parameters").getInt("max_total_results")
        )
        assertEquals(1, tool.getJSONObject("parameters").getInt("max_uses"))
    }

    @Test
    fun embedsImageDataOnlyInVisionUserMessage() {
        val spec = SpecialistModelRegistry.forProfile("vision")
        val messages = JSONArray().put(
            JSONObject().put("role", "user").put("content", "What is in this picture?")
        )
        val request = OpenRouterRequestBuilder.build(
            profileId = "vision",
            spec = spec,
            messages = messages,
            imageBase64 = "aGVsbG8=",
            imageMimeType = "image/png",
            imagePrompt = "Describe the image."
        )

        val parts = request.getJSONArray("messages")
            .getJSONObject(0).getJSONArray("content")
        assertEquals("Describe the image.", parts.getJSONObject(0).getString("text"))
        assertEquals(
            "data:image/png;base64,aGVsbG8=",
            parts.getJSONObject(1).getJSONObject("image_url").getString("url")
        )
    }

    @Test
    fun rejectsImageRequestsForNonVisionSpecialists() {
        val spec = SpecialistModelRegistry.forProfile("ava")
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            OpenRouterRequestBuilder.build(
                profileId = "ava",
                spec = spec,
                messages = JSONArray(),
                imageBase64 = "aGVsbG8="
            )
        }
    }

    @Test
    fun leavesImagePayloadOutOfTextOnlyRequests() {
        val spec = SpecialistModelRegistry.forProfile("jarvis")
        val request = OpenRouterRequestBuilder.build(
            profileId = "jarvis",
            spec = spec,
            messages = JSONArray().put(
                JSONObject().put("role", "user").put("content", "Hello.")
            )
        )

        assertTrue(request.getJSONArray("messages").getJSONObject(0)
            .get("content") is String)
    }
}
