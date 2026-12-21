package app.jarvis

/**
 * Conservative guard for model-planned app tasks.
 *
 * A safe-looking control label is not sufficient when the surrounding screen
 * indicates authentication, credentials, payment, or another consequential flow.
 */
internal object AppTaskSafety {
    private val blockedLabels = Regex(
        """\b(send|submit|delete|remove|buy|purchase|pay|payment|checkout|transfer|confirm|share|post|publish|call|place order|subscribe|sign out|log out)\b""",
        RegexOption.IGNORE_CASE
    )

    private val sensitiveScreen = Regex(
        """\b(password|passcode|passcode|one[- ]time password|\botp\b|verification code|authentication|sign in|log in|login|bank account|upi|credit card|debit card|card number|cvv|payment|checkout|billing|transfer money|security settings)\b""",
        RegexOption.IGNORE_CASE
    )

    fun allows(label: String, screenText: String): Boolean =
        label.isNotBlank() &&
            !blockedLabels.containsMatchIn(label) &&
            !sensitiveScreen.containsMatchIn(screenText)

    fun allowsTyping(screenText: String): Boolean =
        !sensitiveScreen.containsMatchIn(screenText)
}
