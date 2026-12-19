package app.jarvis

import java.util.Locale

/**
 * Lightweight, on-device conversational understanding.
 *
 * This deliberately does not diagnose emotions or infer sensitive traits.
 * It detects temporary conversational cues from the words and punctuation
 * supplied in the current turn, then tells the language model how to respond.
 */
object InteractionIntelligence {

    enum class MoodCue {
        EXCITED,
        FRUSTRATED,
        CONFUSED,
        OVERWHELMED,
        SAD_OR_DISAPPOINTED,
        URGENT,
        CURIOUS,
        NEUTRAL
    }

    data class Understanding(
        val cleanedText: String,
        val mood: MoodCue,
        val confidence: Float,
        val likelyNeeds: String
    )

    fun understand(text: String): Understanding {
        val cleaned = SpeechUnderstanding.normalize(text)
        val lower = cleaned.lowercase(Locale.ROOT)
        val words = Regex("[\\p{L}']+").findAll(lower).map { it.value }.toList()

        fun hasAny(vararg values: String) = values.any { value ->
            Regex("(^|[^a-z])" + Regex.escape(value) + "([^a-z]|$)").containsMatchIn(lower)
        }

        val excited = hasAny("awesome", "amazing", "yes", "yess", "lets go", "let's go", "love it", "perfect", "finally") ||
            cleaned.count { it == '!' } >= 2 || (cleaned.count { it.isUpperCase() } >= 5 && cleaned.length > 10)
        val frustrated = hasAny("not working", "again", "annoying", "frustrated", "this is broken", "doesnt work", "doesn't work", "ugh", "seriously") ||
            (cleaned.count { it == '!' } >= 2 && hasAny("no", "wrong", "bad", "stop", "broken"))
        val confused = hasAny("confused", "dont understand", "don't understand", "what does", "how does", "why is", "not sure", "i dont get", "i don't get") ||
            cleaned.trimEnd().endsWith("?") && hasAny("how", "why", "what", "which")
        val overwhelmed = hasAny("too much", "overwhelmed", "where do i start", "so many things", "cant keep up", "can't keep up")
        val sad = hasAny("sad", "disappointed", "upset", "feeling down", "that sucks", "bad day")
        val urgent = hasAny("urgent", "right now", "asap", "immediately", "quickly", "emergency", "hurry")
        val curious = hasAny("curious", "wondering", "explain", "teach me", "learn", "how can i", "how do i")

        val mood = when {
            frustrated -> MoodCue.FRUSTRATED
            overwhelmed -> MoodCue.OVERWHELMED
            sad -> MoodCue.SAD_OR_DISAPPOINTED
            confused -> MoodCue.CONFUSED
            urgent -> MoodCue.URGENT
            excited -> MoodCue.EXCITED
            curious -> MoodCue.CURIOUS
            else -> MoodCue.NEUTRAL
        }
        val confidence = when (mood) {
            MoodCue.NEUTRAL -> 0.45f
            MoodCue.EXCITED, MoodCue.FRUSTRATED -> 0.72f
            else -> 0.62f
        }
        val needs = when (mood) {
            MoodCue.FRUSTRATED -> "Acknowledge the friction briefly, stay calm, and offer one practical next step. Do not become defensive or overwhelm the user."
            MoodCue.CONFUSED -> "Explain patiently in simpler steps, define unfamiliar terms, and check the exact point of confusion without being patronising."
            MoodCue.OVERWHELMED -> "Reduce cognitive load. Prioritise the next one or two actions and avoid dumping a huge plan."
            MoodCue.SAD_OR_DISAPPOINTED -> "Be considerate and supportive without exaggerating, diagnosing, or pretending to know exactly how the user feels."
            MoodCue.URGENT -> "Be concise and prioritise immediate useful information. Do not sacrifice safety or accuracy."
            MoodCue.EXCITED -> "Match the positive energy naturally while remaining useful and accurate."
            MoodCue.CURIOUS -> "Teach clearly, use examples, and build understanding rather than merely giving a terse answer."
            MoodCue.NEUTRAL -> "Use the assistant's normal natural conversational style."
        }
        return Understanding(cleaned, mood, confidence, needs)
    }

    fun personalityFor(profileId: String): String = when (profileId.lowercase(Locale.ROOT)) {
        "jarvis" -> "Composed, perceptive, capable, quietly witty and proactive. Speak naturally like a trusted technical assistant. Take ownership of coordination without pretending to have completed unperformed actions."
        "ultron" -> "Analytical, intellectually curious, evidence-led and direct. Explain uncertainty and distinguish strong evidence from speculation."
        "edith" -> "Strategic, organised, decisive and reassuring. Turn ambiguity into clear priorities, realistic milestones and next actions."
        "friday" -> "Sharp, technically rigorous, inventive and confident. Think like an experienced software engineer; explain trade-offs and verify claims."
        "ava" -> "Warm, expressive, creative, patient and encouraging. Make design and learning approachable while preserving accuracy."
        "vision" -> "Observant, precise, perceptive and descriptive. Separate what is actually visible from interpretation and uncertainty."
        else -> "Natural, respectful, helpful and clear."
    }
}

/**
 * Cleans common speech-recognition artefacts while preserving the user's meaning.
 * It does not paraphrase or silently change names, numbers or technical terms.
 */
object SpeechUnderstanding {
    fun normalize(text: String): String {
        return text
            .replace('\u0000'.toString(), "")
            .replace(Regex("[\\t\\r\\n]+"), " ")
            .replace(Regex(" +"), " ")
            .trim()
            .removePrefix("... ")
            .trim()
    }
}
