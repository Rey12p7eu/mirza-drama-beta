package com.lagradost.cloudstream3.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.lagradost.cloudstream4.AppSettings
import com.mihon.common.preference.AndroidPreferenceStore

/**
 * Per-account settings.
 *
 * Just like repositories and extensions, settings are now stored per account:
 * every account gets its own SharedPreferences file, so changing a setting on
 * one account does not affect any other account. The file for the currently
 * selected account is returned by [Context.accountSettingsPreferences].
 *
 * The account that is active when this version first runs keeps the settings
 * it already had: on first use, everything is copied once from the old shared
 * default preferences into that account's file (see [migrateLegacySettingsIfNeeded]).
 * Other accounts start with the default values.
 */

private const val MIGRATION_MARKER_KEY = "_account_settings_migrated"

/** SharedPreferences file holding the current account's settings. */
fun accountSettingsFileName(): String {
    return "account_${DataStoreHelper.currentAccount}_settings"
}

/**
 * The SharedPreferences that holds the current account's settings.
 * Reads the current account dynamically, so it is always correct even right
 * after switching accounts.
 */
fun Context.accountSettingsPreferences(): SharedPreferences {
    migrateLegacySettingsIfNeeded()
    return getSharedPreferences(accountSettingsFileName(), Context.MODE_PRIVATE)
}

/** AppSettings backed by the current account's settings. Use outside Compose. */
fun accountAppSettings(context: Context): AppSettings {
    return AppSettings(AndroidPreferenceStore(context.accountSettingsPreferences()))
}

/**
 * AppSettings backed by the current account's settings. Use inside Compose.
 * Recreated whenever the account changes, so the settings screens always show
 * the newly selected account's settings.
 */
@Composable
fun rememberAccountAppSettings(): AppSettings {
    val context = LocalContext.current
    val accountVersion by DataStoreHelper.selectedAccountNumberFlow.collectAsState()
    return remember(context, accountVersion) {
        accountAppSettings(context)
    }
}

/**
 * One-time migration: copy every setting from the old shared default
 * preferences into the file of the account that is active right now, so that
 * account keeps the settings it already had. Runs at most once.
 */
private fun Context.migrateLegacySettingsIfNeeded() {
    val defaultPrefs = PreferenceManager.getDefaultSharedPreferences(this)
    if (defaultPrefs.getBoolean(MIGRATION_MARKER_KEY, false)) return
    val accountPrefs = getSharedPreferences(accountSettingsFileName(), Context.MODE_PRIVATE)
    val editor = accountPrefs.edit()
    for ((key, value) in defaultPrefs.all) {
        if (key == MIGRATION_MARKER_KEY) continue
        when (value) {
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
            is Long -> editor.putLong(key, value)
            is Float -> editor.putFloat(key, value)
            is String -> editor.putString(key, value)
            is Set<*> -> {
                @Suppress("UNCHECKED_CAST")
                editor.putStringSet(key, value as Set<String>)
            }
        }
    }
    editor.apply()
    defaultPrefs.edit { putBoolean(MIGRATION_MARKER_KEY, true) }
}
