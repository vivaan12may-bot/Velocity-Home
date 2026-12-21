package app.jarvis

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppTaskSafetyTest {
    @Test fun allowsOrdinaryNavigationOnNonSensitiveScreens() {
        assertTrue(AppTaskSafety.allows("Settings", "Settings\nDisplay\nSound"))
        assertTrue(AppTaskSafety.allowsTyping("Search apps\nResults"))
    }

    @Test fun blocksConsequentialControlLabels() {
        assertFalse(AppTaskSafety.allows("Confirm purchase", "Product details"))
        assertFalse(AppTaskSafety.allows("Send", "Conversation with Alex"))
    }

    @Test fun blocksBenignLabelsOnSensitiveScreens() {
        assertFalse(AppTaskSafety.allows("Continue", "Sign in\nEnter your password"))
        assertFalse(AppTaskSafety.allows("Next", "UPI payment\nEnter OTP"))
        assertFalse(AppTaskSafety.allows("Search", "Bank account\nTransfer money"))
    }

    @Test fun blocksTypingOnCredentialAndPaymentScreens() {
        assertFalse(AppTaskSafety.allowsTyping("Verification code"))
        assertFalse(AppTaskSafety.allowsTyping("Checkout\nBilling details"))
        assertTrue(AppTaskSafety.allowsTyping("Search settings"))
    }

    @Test fun rejectsBlankTargets() {
        assertFalse(AppTaskSafety.allows(" ", "Settings"))
    }
}
