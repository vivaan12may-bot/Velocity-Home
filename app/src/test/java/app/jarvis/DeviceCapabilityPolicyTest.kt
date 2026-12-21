package app.jarvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceCapabilityPolicyTest {
    @Test fun allSixProfilesShareEveryDeviceCapability() {
        val profiles = listOf("jarvis", "ultron", "friday", "edith", "ava", "vision")
        assertEquals(6, DeviceCapabilityPolicy.knownProfiles().size)
        profiles.forEach { profile ->
            DeviceCapability.values().forEach { capability ->
                assertTrue("$profile should access $capability", DeviceCapabilityPolicy.canAccess(profile, capability))
            }
        }
    }

    @Test fun unknownProfilesAreRejected() {
        assertFalse(DeviceCapabilityPolicy.canAccess("unknown", DeviceCapability.APP_NAVIGATION))
        assertFalse(DeviceCapabilityPolicy.canAccess("", DeviceCapability.MAIL_READ))
    }

    @Test fun consequentialOperationsAlwaysRequireConfirmation() {
        DeviceOperation.values().forEach {
            assertTrue("$it must require user confirmation", DeviceCapabilityPolicy.requiresUserConfirmation(it))
        }
    }
}
