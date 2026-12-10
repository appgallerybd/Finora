package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.local.AppLanguage
import com.example.data.local.SupportedCurrency
import com.example.data.local.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.finoraDataStore: DataStore<Preferences> by preferencesDataStore(name = "finora_prefs")

data class UserSettings(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val primaryCurrency: SupportedCurrency = SupportedCurrency.USD,
    val appLockEnabled: Boolean = false,
    val pinHash: String = "",
    val biometricEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val budgetAlertsEnabled: Boolean = true,
    val recurringAlertsEnabled: Boolean = true,
    val debtAlertsEnabled: Boolean = true,
    val lastSyncedAtEpoch: Long = 0L,
    val firedAlertKeys: Set<String> = emptySet()
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PRIMARY_CURRENCY = stringPreferencesKey("primary_currency")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val BUDGET_ALERTS_ENABLED = booleanPreferencesKey("budget_alerts_enabled")
        val RECURRING_ALERTS_ENABLED = booleanPreferencesKey("recurring_alerts_enabled")
        val DEBT_ALERTS_ENABLED = booleanPreferencesKey("debt_alerts_enabled")
        val LAST_SYNCED_AT = longPreferencesKey("last_synced_at")
        val FIRED_ALERT_KEYS = stringSetPreferencesKey("fired_alert_keys")
    }

    val settings: Flow<UserSettings> = context.finoraDataStore.data.map { prefs ->
        UserSettings(
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            themeMode = ThemeMode.safeValueOf(prefs[Keys.THEME_MODE]),
            primaryCurrency = SupportedCurrency.fromCode(prefs[Keys.PRIMARY_CURRENCY]),
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            pinHash = prefs[Keys.PIN_HASH] ?: "",
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            budgetAlertsEnabled = prefs[Keys.BUDGET_ALERTS_ENABLED] ?: true,
            recurringAlertsEnabled = prefs[Keys.RECURRING_ALERTS_ENABLED] ?: true,
            debtAlertsEnabled = prefs[Keys.DEBT_ALERTS_ENABLED] ?: true,
            lastSyncedAtEpoch = prefs[Keys.LAST_SYNCED_AT] ?: 0L,
            firedAlertKeys = prefs[Keys.FIRED_ALERT_KEYS] ?: emptySet()
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.finoraDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        context.finoraDataStore.edit { it[Keys.THEME_MODE] = themeMode.name }
    }

    suspend fun setPrimaryCurrency(currency: SupportedCurrency) {
        context.finoraDataStore.edit { it[Keys.PRIMARY_CURRENCY] = currency.code }
    }

    suspend fun setAppLock(enabled: Boolean, pinHash: String? = null, biometric: Boolean? = null) {
        context.finoraDataStore.edit { prefs ->
            prefs[Keys.APP_LOCK_ENABLED] = enabled
            if (pinHash != null) prefs[Keys.PIN_HASH] = pinHash
            if (biometric != null) prefs[Keys.BIOMETRIC_ENABLED] = biometric
            if (!enabled) {
                prefs[Keys.BIOMETRIC_ENABLED] = false
            }
        }
    }

    suspend fun setNotificationSettings(
        masterEnabled: Boolean? = null,
        budgetAlerts: Boolean? = null,
        recurringAlerts: Boolean? = null,
        debtAlerts: Boolean? = null
    ) {
        context.finoraDataStore.edit { prefs ->
            masterEnabled?.let { prefs[Keys.NOTIFICATIONS_ENABLED] = it }
            budgetAlerts?.let { prefs[Keys.BUDGET_ALERTS_ENABLED] = it }
            recurringAlerts?.let { prefs[Keys.RECURRING_ALERTS_ENABLED] = it }
            debtAlerts?.let { prefs[Keys.DEBT_ALERTS_ENABLED] = it }
        }
    }

    suspend fun setLastSyncedAt(epochMillis: Long) {
        context.finoraDataStore.edit { it[Keys.LAST_SYNCED_AT] = epochMillis }
    }

    suspend fun markAlertFired(key: String) {
        context.finoraDataStore.edit { prefs ->
            val current = prefs[Keys.FIRED_ALERT_KEYS] ?: emptySet()
            prefs[Keys.FIRED_ALERT_KEYS] = (current + key).toList().takeLast(200).toSet()
        }
    }

    suspend fun clearUserSpecificState() {
        context.finoraDataStore.edit { prefs ->
            prefs[Keys.LAST_SYNCED_AT] = 0L
            prefs[Keys.FIRED_ALERT_KEYS] = emptySet()
            prefs[Keys.APP_LOCK_ENABLED] = false
            prefs[Keys.PIN_HASH] = ""
            prefs[Keys.BIOMETRIC_ENABLED] = false
        }
    }
}
