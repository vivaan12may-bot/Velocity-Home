package app.jarvis

/**
 * Shared device capability contract for every VELOCITY AI profile.
 *
 * Profile specialities affect reasoning and model selection, never the set of
 * device capabilities available to the profile. Android permissions and the
 * target app's own security boundaries still apply at execution time.
 */
enum class DeviceCapability {
    SCREEN_READ,
    APP_NAVIGATION,
    APP_INTERACTION,
    BROWSER_ACCESS,
    MAIL_READ,
    MAIL_DRAFT,
    CALENDAR_READ,
    CALENDAR_CREATE,
    CONTACTS_READ,
    NOTIFICATIONS_READ,
    MEDIA_CONTROL,
    PHONE_CALL,
    SMS_SEND,
    CALL_STATE_READ
}

enum class DeviceOperation {
    SEND_MESSAGE,
    SEND_EMAIL,
    CREATE_CALENDAR_EVENT,
    DELETE_CONTENT,
    PUBLISH_CONTENT,
    MAKE_PURCHASE,
    TRANSFER_MONEY,
    PLACE_CALL,
    CHANGE_SECURITY_SETTING
}

object DeviceCapabilityPolicy {
    private val profileIds = setOf("jarvis", "ultron", "friday", "edith", "ava", "vision")

    /** Every profile receives the same capability set; only its specialist prompt differs. */
    val sharedCapabilities: Set<DeviceCapability> = DeviceCapability.values().toSet()

    /** True only for a known VELOCITY profile and a capability in the shared contract. */
    fun canAccess(profileId: String, capability: DeviceCapability): Boolean =
        profileId.lowercase() in profileIds && capability in sharedCapabilities

    /** These operations must never be silently executed by an agent. */
    fun requiresUserConfirmation(operation: DeviceOperation): Boolean = true

    /** Profile specialities are descriptive, not permission boundaries. */
    fun knownProfiles(): Set<String> = profileIds
}
