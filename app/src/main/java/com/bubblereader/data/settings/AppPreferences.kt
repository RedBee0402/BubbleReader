package com.bubblereader.data.settings

import android.content.Context

/** Small app-wide settings store (background organization, update checks). */
class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var autoOrganizeInBackground: Boolean
        get() = prefs.getBoolean(KEY_AUTO_ORGANIZE, true)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_ORGANIZE, value).apply()
        }

    var autoCheckUpdates: Boolean
        get() = prefs.getBoolean(KEY_AUTO_UPDATE_CHECK, true)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_UPDATE_CHECK, value).apply()
        }

    var lastNotifiedUpdateTag: String
        get() = prefs.getString(KEY_LAST_NOTIFIED_UPDATE, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_LAST_NOTIFIED_UPDATE, value).apply()
        }

    var lastUpdateCheckAt: Long
        get() = prefs.getLong(KEY_LAST_UPDATE_CHECK_AT, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_UPDATE_CHECK_AT, value).apply()
        }

    companion object {
        private const val PREFS_NAME = "app_settings"
        private const val KEY_AUTO_ORGANIZE = "auto_organize_background"
        private const val KEY_AUTO_UPDATE_CHECK = "auto_update_check"
        private const val KEY_LAST_NOTIFIED_UPDATE = "last_notified_update_tag"
        private const val KEY_LAST_UPDATE_CHECK_AT = "last_update_check_at"
    }
}
