package app.jarvis

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/** Parses OpenRouter chat content and safe HTTPS source annotations. */
internal object OpenRouterResponseParser {
    data class Citation(val title: String, val url: String)
    data class Parsed(val text: String, val citations: List<Citation>)

    fun parse(message: JSONObject): Parsed {
        val rawContent = message.opt("content")
        val text = when (rawContent) {
            is String -> rawContent
            is JSONArray -> buildString {
                for (index in 0 until rawContent.length()) {
                    val part = rawContent.optJSONObject(index) ?: continue
                    if (part.optString("type") == "text") append(part.optString("text"))
                }
            }
            else -> ""
        }.trim()

        val citations = LinkedHashMap<String, Citation>()
        val annotations = message.optJSONArray("annotations") ?: JSONArray()
        for (index in 0 until annotations.length()) {
            val annotation = annotations.optJSONObject(index) ?: continue
            val citation = annotation.optJSONObject("url_citation") ?: annotation
            val rawUrl = citation.optString("url").trim()
            val uri = runCatching { URI(rawUrl) }.getOrNull() ?: continue
            if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) continue

            val rawTitle = citation.optString("title").ifBlank { rawUrl }
            val safeTitle = rawTitle
                .replace("[", "(")
                .replace("]", ")")
                .replace("\n", " ")
                .replace("\r", " ")
                .take(180)
            citations.putIfAbsent(rawUrl, Citation(safeTitle, rawUrl))
            if (citations.size == MAX_CITATIONS) break
        }
        return Parsed(text, citations.values.toList())
    }

    fun appendSources(parsed: Parsed): String {
        if (parsed.citations.isEmpty()) return parsed.text
        val sources = parsed.citations.joinToString("\n") { "- [${it.title}](${it.url})" }
        return if (parsed.text.isBlank()) {
            "Sources:\n$sources"
        } else {
            parsed.text + "\n\nSources:\n" + sources
        }
    }

    private const val MAX_CITATIONS = 8
}
