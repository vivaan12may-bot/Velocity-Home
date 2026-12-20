package app.jarvis

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenRouterResponseParserTest {
    @Test
    fun parsesTextAndAppendsHttpsCitations() {
        val message = JSONObject()
            .put("content", "Here is the research summary.")
            .put(
                "annotations",
                JSONArray()
                    .put(
                        JSONObject().put(
                            "url_citation",
                            JSONObject()
                                .put("title", "Official source")
                                .put("url", "https://example.com/article")
                        )
                    )
            )

        val parsed = OpenRouterResponseParser.parse(message)
        val output = OpenRouterResponseParser.appendSources(parsed)

        assertEquals("Here is the research summary.", parsed.text)
        assertTrue(output.contains("[Official source](https://example.com/article)"))
    }

    @Test
    fun parsesTextContentPartsAndDeduplicatesSources() {
        val citation = JSONObject()
            .put("title", "Reference")
            .put("url", "https://example.com/reference")
        val message = JSONObject()
            .put(
                "content",
                JSONArray()
                    .put(JSONObject().put("type", "text").put("text", "First part. "))
                    .put(JSONObject().put("type", "image").put("text", "ignored"))
                    .put(JSONObject().put("type", "text").put("text", "Second part."))
            )
            .put(
                "annotations",
                JSONArray()
                    .put(JSONObject().put("url_citation", citation))
                    .put(JSONObject().put("url_citation", JSONObject(citation.toString())))
            )

        val parsed = OpenRouterResponseParser.parse(message)
        assertEquals("First part. Second part.", parsed.text)
        assertEquals(1, parsed.citations.size)
    }

    @Test
    fun rejectsNonHttpsAndMalformedCitationUrls() {
        val message = JSONObject()
            .put("content", "No valid citations.")
            .put(
                "annotations",
                JSONArray()
                    .put(JSONObject().put("url", "http://example.com"))
                    .put(JSONObject().put("url", "javascript:alert(1)"))
                    .put(JSONObject().put("url", "not a URL"))
            )

        val parsed = OpenRouterResponseParser.parse(message)
        assertTrue(parsed.citations.isEmpty())
        assertEquals("No valid citations.", OpenRouterResponseParser.appendSources(parsed))
    }

    @Test
    fun limitsCitationCountAndSanitizesTitles() {
        val annotations = JSONArray()
        for (index in 0 until 12) {
            annotations.put(
                JSONObject().put(
                    "url_citation",
                    JSONObject()
                        .put("title", "Source [$index]\nTitle")
                        .put("url", "https://example.com/$index")
                )
            )
        }
        val parsed = OpenRouterResponseParser.parse(
            JSONObject().put("content", "Summary.").put("annotations", annotations)
        )

        assertEquals(8, parsed.citations.size)
        assertEquals("Source (0) Title", parsed.citations.first().title)
    }
}
