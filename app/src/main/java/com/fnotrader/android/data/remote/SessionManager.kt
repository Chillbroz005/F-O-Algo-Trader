package com.fnotrader.android.data.remote

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.time.LocalDate

/**
 * Stores only Angel One API key, client code, and current-day session tokens.
 * PIN, when supplied, is saved in encrypted preferences. TOTP is never saved.
 */
class SessionManager(context: Context) {
    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "angel_session_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun saveCredentialsMeta(apiKey: String, clientCode: String, pin: String = "") {
        prefs.edit()
            .putString(KEY_API_KEY, apiKey.trim())
            .putString(KEY_CLIENT_CODE, clientCode.trim())
            .apply { if (pin.isNotBlank()) putString(KEY_PIN, pin.trim()) }
            .apply()
    }

    fun saveSessionTokens(jwt: String, refresh: String, feed: String) {
        prefs.edit()
            .putString(KEY_JWT, jwt)
            .putString(KEY_REFRESH, refresh)
            .putString(KEY_FEED, feed)
            .putString(KEY_SESSION_DATE, LocalDate.now().toString())
            .apply()
    }

    fun clearSessionTokens() {
        prefs.edit()
            .remove(KEY_JWT)
            .remove(KEY_REFRESH)
            .remove(KEY_FEED)
            .remove(KEY_SESSION_DATE)
            .apply()
    }

    fun getApiKey(): String = prefs.getString(KEY_API_KEY, null)?.ifBlank { null }
        ?: com.fnotrader.android.BuildConfig.DEFAULT_API_KEY
    fun getClientCode(): String = prefs.getString(KEY_CLIENT_CODE, null)?.ifBlank { null }
        ?: com.fnotrader.android.BuildConfig.DEFAULT_CLIENT_CODE
    fun getPin(): String = prefs.getString(KEY_PIN, "") ?: ""
    fun getJwtToken(): String = prefs.getString(KEY_JWT, "") ?: ""
    fun getFeedToken(): String = prefs.getString(KEY_FEED, "") ?: ""

    fun isNotificationsEnabled(): Boolean = prefs.getBoolean(KEY_NOTIFICATIONS, true)
    fun setNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFICATIONS, enabled).apply()
    }

    fun isVibrationEnabled(): Boolean = prefs.getBoolean(KEY_VIBRATION, true)
    fun setVibrationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VIBRATION, enabled).apply()
    }

    fun isLiveAlertsEnabled(): Boolean = prefs.getBoolean(KEY_ALERT_LIVE, true)
    fun setLiveAlertsEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_ALERT_LIVE, enabled).apply()

    fun isPaperAlertsEnabled(): Boolean = prefs.getBoolean(KEY_ALERT_PAPER, true)
    fun setPaperAlertsEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_ALERT_PAPER, enabled).apply()

    fun isEntryAlertsEnabled(): Boolean = prefs.getBoolean(KEY_ALERT_ENTRY, true)
    fun setEntryAlertsEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_ALERT_ENTRY, enabled).apply()

    fun isExitAlertsEnabled(): Boolean = prefs.getBoolean(KEY_ALERT_EXIT, true)
    fun setExitAlertsEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_ALERT_EXIT, enabled).apply()

    fun isManualInterventionAlertsEnabled(): Boolean = prefs.getBoolean(KEY_ALERT_MANUAL, true)
    fun setManualInterventionAlertsEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_ALERT_MANUAL, enabled).apply()

    fun isConfirmLiveOrderEnabled(): Boolean = prefs.getBoolean(KEY_CONFIRM_LIVE_ORDER, false)
    fun setConfirmLiveOrderEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_CONFIRM_LIVE_ORDER, enabled).apply()

    fun hasValidTodaySession(): Boolean {
        return getJwtToken().isNotBlank() && prefs.getString(KEY_SESSION_DATE, "") == LocalDate.now().toString()
    }

    companion object {
        private const val KEY_API_KEY = "api_key"
        private const val KEY_CLIENT_CODE = "client_code"
        private const val KEY_PIN = "pin"
        private const val KEY_JWT = "jwt_token"
        private const val KEY_REFRESH = "refresh_token"
        private const val KEY_FEED = "feed_token"
        private const val KEY_SESSION_DATE = "session_date"
        private const val KEY_NOTIFICATIONS = "notifications_enabled"
        private const val KEY_VIBRATION = "vibration_enabled"
        private const val KEY_ALERT_LIVE = "alert_live"
        private const val KEY_ALERT_PAPER = "alert_paper"
        private const val KEY_ALERT_ENTRY = "alert_entry"
        private const val KEY_ALERT_EXIT = "alert_exit"
        private const val KEY_ALERT_MANUAL = "alert_manual"
        private const val KEY_CONFIRM_LIVE_ORDER = "confirm_live_order"
    }
}
