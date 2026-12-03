package com.anki.stepbystep.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * Every user-facing setting, plus the small amount of cross-process runtime state the
 * accessibility service and the overlay share (a session is started by one and finished by
 * the other, so it cannot live in memory).
 */
data class Settings(
    val selectedDeckId: Long = NO_DECK,
    val dailyGoal: Int = 30,
    /** Minutes past local midnight. 15:00 -> 900. */
    val activeStartMinute: Int = 15 * 60,
    val activeEndMinute: Int = 22 * 60,
    /** Spread the daily goal evenly over the hours of the active window instead of all at once. */
    val evenPacing: Boolean = true,
    val overlayEnabled: Boolean = true,
    /** Strict mode removes the "later" button and closes the watched app if you walk away. */
    val strictMode: Boolean = true,
    val lockAppUntilAnswered: Boolean = true,
    /** Seconds the question must be visible before the answer can be revealed. */
    val minReadSeconds: Int = 2,
    /** How many cards a day may be postponed at all. Zero means none. */
    val dailySkipBudget: Int = 3,
    val snoozeMinutes: Int = 5,
    val requireTyping: Boolean = false,
    val ttsEnabled: Boolean = false,
    val vibrate: Boolean = true,
    val weeklyReportEnabled: Boolean = true,
    /** ISO day of week, 1 = Monday … 7 = Sunday. */
    val weeklyReportDay: Int = 6,
    val weeklyReportHour: Int = 20,
    val themeMode: Int = THEME_SYSTEM,
    val onboardingDone: Boolean = false,
    /** Enables the optional online ChatGPT study coach. The API key is stored separately in Keystore. */
    val aiCoachEnabled: Boolean = false,
    // ---- runtime state, shared between the service and the overlay ----
    val pendingCards: Int = 0,
    val pendingTriggerApp: String = "",
    val lockedPackage: String = "",
    val lockedUntil: Long = 0,
    val lastSessionEndedAt: Long = 0
) {
    companion object {
        const val NO_DECK = -1L
        const val THEME_SYSTEM = 0
        const val THEME_DARK = 1
        const val THEME_LIGHT = 2
    }
}

class SettingsRepository(private val context: Context) {

    val flow: Flow<Settings> = context.dataStore.data.map { it.toSettings() }

    suspend fun current(): Settings = flow.first()

    private fun Preferences.toSettings() = Settings(
        selectedDeckId = this[Keys.selectedDeckId] ?: Settings.NO_DECK,
        dailyGoal = this[Keys.dailyGoal] ?: 30,
        activeStartMinute = this[Keys.activeStart] ?: (15 * 60),
        activeEndMinute = this[Keys.activeEnd] ?: (22 * 60),
        evenPacing = this[Keys.evenPacing] ?: true,
        overlayEnabled = this[Keys.overlayEnabled] ?: true,
        strictMode = this[Keys.strictMode] ?: true,
        lockAppUntilAnswered = this[Keys.lockApp] ?: true,
        minReadSeconds = this[Keys.minReadSeconds] ?: 2,
        dailySkipBudget = this[Keys.skipBudget] ?: 3,
        snoozeMinutes = this[Keys.snoozeMinutes] ?: 5,
        requireTyping = this[Keys.requireTyping] ?: false,
        ttsEnabled = this[Keys.tts] ?: false,
        vibrate = this[Keys.vibrate] ?: true,
        weeklyReportEnabled = this[Keys.weeklyReport] ?: true,
        weeklyReportDay = this[Keys.weeklyReportDay] ?: 6,
        weeklyReportHour = this[Keys.weeklyReportHour] ?: 20,
        themeMode = this[Keys.theme] ?: Settings.THEME_SYSTEM,
        onboardingDone = this[Keys.onboardingDone] ?: false,
        aiCoachEnabled = this[Keys.aiCoachEnabled] ?: false,
        pendingCards = this[Keys.pendingCards] ?: 0,
        pendingTriggerApp = this[Keys.pendingTriggerApp] ?: "",
        lockedPackage = this[Keys.lockedPackage] ?: "",
        lockedUntil = this[Keys.lockedUntil] ?: 0L,
        lastSessionEndedAt = this[Keys.lastSessionEndedAt] ?: 0L
    )

    suspend fun setSelectedDeck(id: Long) = put(Keys.selectedDeckId, id)
    suspend fun setDailyGoal(value: Int) = put(Keys.dailyGoal, value.coerceIn(1, 500))
    suspend fun setActiveWindow(startMinute: Int, endMinute: Int) {
        context.dataStore.edit {
            it[Keys.activeStart] = startMinute.coerceIn(0, 24 * 60 - 1)
            it[Keys.activeEnd] = endMinute.coerceIn(0, 24 * 60 - 1)
        }
    }

    suspend fun setEvenPacing(value: Boolean) = put(Keys.evenPacing, value)
    suspend fun setOverlayEnabled(value: Boolean) = put(Keys.overlayEnabled, value)
    suspend fun setStrictMode(value: Boolean) = put(Keys.strictMode, value)
    suspend fun setLockAppUntilAnswered(value: Boolean) = put(Keys.lockApp, value)
    suspend fun setMinReadSeconds(value: Int) = put(Keys.minReadSeconds, value.coerceIn(0, 30))
    suspend fun setSkipBudget(value: Int) = put(Keys.skipBudget, value.coerceIn(0, 50))
    suspend fun setSnoozeMinutes(value: Int) = put(Keys.snoozeMinutes, value.coerceIn(1, 120))
    suspend fun setRequireTyping(value: Boolean) = put(Keys.requireTyping, value)
    suspend fun setTts(value: Boolean) = put(Keys.tts, value)
    suspend fun setVibrate(value: Boolean) = put(Keys.vibrate, value)
    suspend fun setWeeklyReport(value: Boolean) = put(Keys.weeklyReport, value)
    suspend fun setWeeklyReportSchedule(isoDay: Int, hour: Int) {
        context.dataStore.edit {
            it[Keys.weeklyReportDay] = isoDay.coerceIn(1, 7)
            it[Keys.weeklyReportHour] = hour.coerceIn(0, 23)
        }
    }

    suspend fun setTheme(mode: Int) = put(Keys.theme, mode)
    suspend fun setOnboardingDone(value: Boolean) = put(Keys.onboardingDone, value)
    suspend fun setAiCoachEnabled(value: Boolean) = put(Keys.aiCoachEnabled, value)

    suspend fun startPendingSession(cards: Int, triggerApp: String) {
        context.dataStore.edit {
            it[Keys.pendingCards] = cards
            it[Keys.pendingTriggerApp] = triggerApp
        }
    }

    suspend fun consumePendingCard(): Int {
        var left = 0
        context.dataStore.edit {
            left = ((it[Keys.pendingCards] ?: 0) - 1).coerceAtLeast(0)
            it[Keys.pendingCards] = left
        }
        return left
    }

    suspend fun clearPendingSession() {
        context.dataStore.edit {
            it[Keys.pendingCards] = 0
            it[Keys.pendingTriggerApp] = ""
            it[Keys.lockedPackage] = ""
            it[Keys.lockedUntil] = 0L
            it[Keys.lastSessionEndedAt] = System.currentTimeMillis()
        }
    }

    /** Marks an app as locked: opening it re-shows the card until the session is finished. */
    suspend fun lockApp(packageName: String, untilMillis: Long) {
        context.dataStore.edit {
            it[Keys.lockedPackage] = packageName
            it[Keys.lockedUntil] = untilMillis
        }
    }

    private suspend fun <T> put(key: Preferences.Key<T>, value: T) {
        context.dataStore.edit { it[key] = value }
    }

    private object Keys {
        val selectedDeckId = longPreferencesKey("selected_deck_id")
        val dailyGoal = intPreferencesKey("daily_goal")
        val activeStart = intPreferencesKey("active_start_minute")
        val activeEnd = intPreferencesKey("active_end_minute")
        val evenPacing = booleanPreferencesKey("even_pacing")
        val overlayEnabled = booleanPreferencesKey("overlay_enabled")
        val strictMode = booleanPreferencesKey("strict_mode")
        val lockApp = booleanPreferencesKey("lock_app_until_answered")
        val minReadSeconds = intPreferencesKey("min_read_seconds")
        val skipBudget = intPreferencesKey("daily_skip_budget")
        val snoozeMinutes = intPreferencesKey("snooze_minutes")
        val requireTyping = booleanPreferencesKey("require_typing")
        val tts = booleanPreferencesKey("tts_enabled")
        val vibrate = booleanPreferencesKey("vibrate")
        val weeklyReport = booleanPreferencesKey("weekly_report")
        val weeklyReportDay = intPreferencesKey("weekly_report_day")
        val weeklyReportHour = intPreferencesKey("weekly_report_hour")
        val theme = intPreferencesKey("theme_mode")
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val aiCoachEnabled = booleanPreferencesKey("ai_coach_enabled")
        val pendingCards = intPreferencesKey("pending_cards")
        val pendingTriggerApp = stringPreferencesKey("pending_trigger_app")
        val lockedPackage = stringPreferencesKey("locked_package")
        val lockedUntil = longPreferencesKey("locked_until")
        val lastSessionEndedAt = longPreferencesKey("last_session_ended_at")
    }
}
