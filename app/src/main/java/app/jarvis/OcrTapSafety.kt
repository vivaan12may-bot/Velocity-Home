package app.jarvis

/** Conservative gate for screenshot-derived taps when no semantic node is available. */
internal object OcrTapSafety {
    private val blockedContext = Regex(
        """\b(send|submit|delete|remove|buy|purchase|pay|payment|checkout|transfer|confirm|share|post|publish|call|place order|subscribe|password|passcode|pin|otp|one time code|verification|authentication|sign in|log in|bank|upi|card number|cvv)\b""",
        RegexOption.IGNORE_CASE
    )

    fun allows(target: ScreenVision.TextTarget): Boolean = allows(target.text, target.screenText)

    internal fun allows(label: String, screenText: String): Boolean {
        if (label.isBlank()) return false
        // Keep OCR fallback at least as restrictive as semantic accessibility actions.
        // The OCR-specific guard also blocks short credential labels such as PIN.
        if (blockedContext.containsMatchIn(label)) return false
        if (blockedContext.containsMatchIn(screenText)) return false
        return AppTaskSafety.allows(label, screenText)
    }
}
