package app.jarvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OpenRouterCredentialPolicyTest {
    @Test
    fun trimsWhitespaceAroundAValidKey() {
        assertEquals(
            "12345678901234567890",
            OpenRouterCredentialPolicy.normalize("  12345678901234567890  ")
        )
    }

    @Test
    fun rejectsKeysThatAreTooShort() {
        assertThrows(IllegalArgumentException::class.java) {
            OpenRouterCredentialPolicy.normalize("too-short")
        }
    }

    @Test
    fun rejectsKeysThatAreTooLong() {
        assertThrows(IllegalArgumentException::class.java) {
            OpenRouterCredentialPolicy.normalize("x".repeat(513))
        }
    }
}
