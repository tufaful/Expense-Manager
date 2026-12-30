package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.expensePrefsDataStore by preferencesDataStore(name = "expense_user_prefs")

class UserPrefsStore(private val context: Context) {

  private object Keys {
    val LAST_BACKGROUND_AT = longPreferencesKey("last_background_at")
    val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
    val WIDGET_HIDE_BALANCES = booleanPreferencesKey("widget_hide_balances")
    val LAST_SYNC_NOTE = stringPreferencesKey("last_sync_note")
    val PIN_FAILED_ATTEMPTS = intPreferencesKey("pin_failed_attempts")
    val PIN_LOCKOUT_UNTIL = longPreferencesKey("pin_lockout_until")
  }

  val notificationsEnabled: Flow<Boolean> = context.expensePrefsDataStore.data.map { it[Keys.NOTIFICATIONS_ENABLED] ?: true }
  val widgetHideBalances: Flow<Boolean> = context.expensePrefsDataStore.data.map { it[Keys.WIDGET_HIDE_BALANCES] ?: false }

  suspend fun saveLastBackgroundAt(epochMillis: Long) {
    context.expensePrefsDataStore.edit { it[Keys.LAST_BACKGROUND_AT] = epochMillis }
  }

  suspend fun getLastBackgroundAt(): Long {
    return context.expensePrefsDataStore.data.first()[Keys.LAST_BACKGROUND_AT] ?: 0L
  }

  suspend fun setNotificationsEnabled(enabled: Boolean) {
    context.expensePrefsDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
  }

  suspend fun setWidgetHideBalances(hide: Boolean) {
    context.expensePrefsDataStore.edit { it[Keys.WIDGET_HIDE_BALANCES] = hide }
  }

  suspend fun getPinLockoutState(): Pair<Int, Long> {
    val prefs = context.expensePrefsDataStore.data.first()
    val attempts = prefs[Keys.PIN_FAILED_ATTEMPTS] ?: 0
    val until = prefs[Keys.PIN_LOCKOUT_UNTIL] ?: 0L
    return attempts to until
  }

  suspend fun savePinLockoutState(attempts: Int, lockoutUntilMillis: Long) {
    context.expensePrefsDataStore.edit {
      it[Keys.PIN_FAILED_ATTEMPTS] = attempts
      it[Keys.PIN_LOCKOUT_UNTIL] = lockoutUntilMillis
    }
  }

  suspend fun clearPinLockoutState() {
    context.expensePrefsDataStore.edit {
      it[Keys.PIN_FAILED_ATTEMPTS] = 0
      it[Keys.PIN_LOCKOUT_UNTIL] = 0L
    }
  }
}
