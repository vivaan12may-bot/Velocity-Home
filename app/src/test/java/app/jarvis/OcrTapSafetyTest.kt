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

    @Test fun blocksSignOutLabelsFromSharedPolicy() {
        assertFalse(OcrTapSafety.allows("Sign out", "Account settings"))
    }

    @Test fun blocksBillingAndSecurityScreensFromSharedPolicy() {
        assertFalse(OcrTapSafety.allows("Continue", "Billing details\nContinue"))
        assertFalse(OcrTapSafety.allows("Open", "Security settings\nOpen"))
    }

    @Test fun blocksBlankLabels() {
        assertFalse(OcrTapSafety.allows(" ", "Home"))
    }
}
