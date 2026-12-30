package io.github.edwardlucas.gwamanager.data

import android.content.Context
import android.content.SharedPreferences

class AppPreferences(context: Context) {
    private val preferences: SharedPreferences = context.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    fun getDefaultUserAgentMode(): UserAgentMode {
        val stored = preferences.getString(KEY_DEFAULT_USER_AGENT_MODE, null)
        return UserAgentMode.fromStoredValue(stored)
    }

    fun setDefaultUserAgentMode(mode: UserAgentMode) {
        preferences.edit()
            .putString(KEY_DEFAULT_USER_AGENT_MODE, mode.name)
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "gwa_manager_settings"
        const val KEY_DEFAULT_USER_AGENT_MODE = "default_user_agent_mode"
    }
}
