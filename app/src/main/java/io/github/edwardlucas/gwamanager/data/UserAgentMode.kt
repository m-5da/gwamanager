package io.github.edwardlucas.gwamanager.data

enum class UserAgentMode {
    AUTO,
    MOBILE,
    DESKTOP;

    fun resolve(smallestScreenWidthDp: Int): UserAgentMode {
        return when (this) {
            AUTO -> if (smallestScreenWidthDp >= TABLET_SMALLEST_WIDTH_DP) DESKTOP else MOBILE
            MOBILE -> MOBILE
            DESKTOP -> DESKTOP
        }
    }

    companion object {
        const val TABLET_SMALLEST_WIDTH_DP = 600

        fun fromStoredValue(value: String?): UserAgentMode {
            return entries.firstOrNull { it.name == value } ?: AUTO
        }
    }
}
