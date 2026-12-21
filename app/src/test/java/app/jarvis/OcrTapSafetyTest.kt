package app.jarvis

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrTapSafetyTest {
    @Test fun allowsOrdinaryUniqueVisibleLabels() {
        assertTrue(OcrTapSafety.allows("Settings", "Home\nSettings\nDisplay"))
    }

    @Test fun blocksSensitiveActionLabels() {
        assertFalse(OcrTapSafety.allows("Confirm payment", "Checkout"))
    }

    @Test fun blocksHarmlessButtonOnSensitiveScreen() {
        assertFalse(OcrTapSafety.allows("Continue", "UPI payment\nEnter OTP\nContinue"))
    }

    @Test fun blocksCredentialScreens() {
        assertFalse(OcrTapSafety.allows("Next", "Sign in\nPassword\nNext"))
    }

    @Test fun blocksBlankLabels() {
        assertFalse(OcrTapSafety.allows(" ", "Home"))
    }
}
