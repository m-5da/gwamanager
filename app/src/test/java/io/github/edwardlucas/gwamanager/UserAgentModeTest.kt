package io.github.edwardlucas.gwamanager

import io.github.edwardlucas.gwamanager.browser.UserAgentProvider
import io.github.edwardlucas.gwamanager.data.UserAgentMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UserAgentModeTest {
    @Test
    fun fromStoredValue_defaultsToAuto() {
        assertEquals(UserAgentMode.AUTO, UserAgentMode.fromStoredValue(null))
        assertEquals(UserAgentMode.AUTO, UserAgentMode.fromStoredValue(""))
        assertEquals(UserAgentMode.AUTO, UserAgentMode.fromStoredValue("UNKNOWN"))
    }

    @Test
    fun fromStoredValue_parsesKnownModes() {
        assertEquals(UserAgentMode.AUTO, UserAgentMode.fromStoredValue("AUTO"))
        assertEquals(UserAgentMode.MOBILE, UserAgentMode.fromStoredValue("MOBILE"))
        assertEquals(UserAgentMode.DESKTOP, UserAgentMode.fromStoredValue("DESKTOP"))
    }

    @Test
    fun auto_resolvesBySmallestScreenWidth() {
        assertEquals(UserAgentMode.MOBILE, UserAgentMode.AUTO.resolve(360))
        assertEquals(UserAgentMode.MOBILE, UserAgentMode.AUTO.resolve(599))
        assertEquals(UserAgentMode.DESKTOP, UserAgentMode.AUTO.resolve(600))
        assertEquals(UserAgentMode.DESKTOP, UserAgentMode.AUTO.resolve(800))
    }

    @Test
    fun explicitModes_ignoreScreenWidth() {
        assertEquals(UserAgentMode.MOBILE, UserAgentMode.MOBILE.resolve(800))
        assertEquals(UserAgentMode.DESKTOP, UserAgentMode.DESKTOP.resolve(360))
    }

    @Test
    fun userAgentProvider_usesCurrentGeckoVersionAndResolvesAuto() {
        val phoneAuto = UserAgentProvider.forMode(UserAgentMode.AUTO, 412)
        val tabletAuto = UserAgentProvider.forMode(UserAgentMode.AUTO, 600)

        assertEquals(UserAgentProvider.MOBILE_USER_AGENT, phoneAuto)
        assertEquals(UserAgentProvider.DESKTOP_USER_AGENT, tabletAuto)
        assertTrue(phoneAuto.contains("Firefox/${UserAgentProvider.GECKO_MAJOR_VERSION}"))
        assertTrue(tabletAuto.contains("Firefox/${UserAgentProvider.GECKO_MAJOR_VERSION}"))
    }
}
