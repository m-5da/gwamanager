package io.github.edwardlucas.gwamanager.browser

import android.util.Log
import io.github.edwardlucas.gwamanager.data.UserAgentMode
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings

class SessionManager {
    private val lock = Any()
    private val sessions = mutableMapOf<String, SessionEntry>()

    fun getOrCreate(
        webAppId: String,
        effectiveUserAgentMode: UserAgentMode,
        runtime: GeckoRuntime
    ): GeckoSession {
        val resolvedMode = if (effectiveUserAgentMode == UserAgentMode.AUTO) {
            UserAgentMode.MOBILE
        } else {
            effectiveUserAgentMode
        }
        var sessionToClose: GeckoSession? = null
        val result = synchronized(lock) {
            val existing = sessions[webAppId]
            if (existing != null && existing.userAgentMode == resolvedMode && existing.session.isOpen) {
                Log.d(TAG, "Reusing GeckoSession for WebApp $webAppId ($resolvedMode).")
                return@synchronized existing.session
            }
            if (existing != null) {
                Log.d(
                    TAG,
                    "Replacing GeckoSession for WebApp $webAppId " +
                        "(old=${existing.userAgentMode}, new=$resolvedMode, open=${existing.session.isOpen})."
                )
                sessionToClose = existing.session
                sessions.remove(webAppId)
            }
            val newSession = createOpenSession(resolvedMode, runtime)
            sessions[webAppId] = SessionEntry(
                session = newSession,
                userAgentMode = resolvedMode
            )
            Log.d(TAG, "Created GeckoSession for WebApp $webAppId ($resolvedMode).")
            newSession
        }
        closeSafely(sessionToClose)
        return result
    }

    fun recreate(
        webAppId: String,
        effectiveUserAgentMode: UserAgentMode,
        runtime: GeckoRuntime
    ): GeckoSession {
        val resolvedMode = if (effectiveUserAgentMode == UserAgentMode.AUTO) {
            UserAgentMode.MOBILE
        } else {
            effectiveUserAgentMode
        }
        val previous = synchronized(lock) {
            val removed = sessions.remove(webAppId)?.session
            val newSession = createOpenSession(resolvedMode, runtime)
            sessions[webAppId] = SessionEntry(
                session = newSession,
                userAgentMode = resolvedMode
            )
            removed to newSession
        }
        closeSafely(previous.first)
        return previous.second
    }

    fun loadUrl(
        webAppId: String,
        url: String,
        session: GeckoSession
    ) {
        val shouldLoad = synchronized(lock) {
            val entry = sessions[webAppId]
            if (entry == null || entry.session !== session || entry.lastLoadedUrl == url) {
                false
            } else {
                entry.lastLoadedUrl = url
                true
            }
        }
        if (shouldLoad) {
            session.loadUri(url)
        }
    }

    fun markLoadFailed(session: GeckoSession) {
        synchronized(lock) {
            sessions.values.firstOrNull { it.session === session }?.lastLoadedUrl = null
        }
    }

    fun isOpen(webAppId: String): Boolean {
        return synchronized(lock) {
            sessions[webAppId]?.session?.isOpen == true
        }
    }

    fun close(webAppId: String) {
        val sessionToClose = synchronized(lock) {
            sessions.remove(webAppId)?.session
        }
        closeSafely(sessionToClose)
    }

    private fun createOpenSession(
        resolvedMode: UserAgentMode,
        runtime: GeckoRuntime
    ): GeckoSession {
        val isDesktop = resolvedMode == UserAgentMode.DESKTOP
        val settings = GeckoSessionSettings.Builder()
            .userAgentMode(
                if (isDesktop) {
                    GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                } else {
                    GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                }
            )
            .viewportMode(
                if (isDesktop) {
                    GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                } else {
                    GeckoSessionSettings.VIEWPORT_MODE_MOBILE
                }
            )
            .userAgentOverride(UserAgentProvider.forMode(resolvedMode))
            .suspendMediaWhenInactive(false)
            .build()
        return GeckoSession(settings).also { session ->
            session.open(runtime)
        }
    }

    private fun closeSafely(session: GeckoSession?) {
        if (session == null) {
            return
        }
        try {
            if (session.isOpen) {
                session.close()
            }
        } catch (exception: IllegalStateException) {
            Log.w(TAG, "Ignoring close error on already-closed GeckoSession.", exception)
        }
    }

    private data class SessionEntry(
        val session: GeckoSession,
        val userAgentMode: UserAgentMode,
        var lastLoadedUrl: String? = null
    )

    private companion object {
        const val TAG = "SessionManager"
    }
}
