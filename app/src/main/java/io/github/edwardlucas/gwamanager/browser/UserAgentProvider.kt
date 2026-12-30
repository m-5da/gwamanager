package io.github.edwardlucas.gwamanager.browser

import io.github.edwardlucas.gwamanager.data.UserAgentMode

object UserAgentProvider {
    const val GECKO_MAJOR_VERSION = "151.0"

    const val MOBILE_USER_AGENT =
        "Mozilla/5.0 (Android 15; Mobile; rv:$GECKO_MAJOR_VERSION) Gecko/$GECKO_MAJOR_VERSION Firefox/$GECKO_MAJOR_VERSION"
    const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (X11; Linux x86_64; rv:$GECKO_MAJOR_VERSION) Gecko/20100101 Firefox/$GECKO_MAJOR_VERSION"

    fun forMode(mode: UserAgentMode, smallestScreenWidthDp: Int = 0): String {
        return when (mode.resolve(smallestScreenWidthDp)) {
            UserAgentMode.DESKTOP -> DESKTOP_USER_AGENT
            UserAgentMode.MOBILE, UserAgentMode.AUTO -> MOBILE_USER_AGENT
        }
    }
}
