package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.AppLanguage
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "bg_remover_prefs")

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val onboardingCompleted: Boolean = false,
    val cloudAiConsentGranted: Boolean = false,
    val isPremium: Boolean = false,
    val rewardedHdCredits: Int = 1,
    val activePlanName: String = "Free"
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val CLOUD_AI_CONSENT = booleanPreferencesKey("cloud_ai_consent")
        val IS_PREMIUM = booleanPreferencesKey("is_premium")
        val REWARDED_HD_CREDITS = intPreferencesKey("rewarded_hd_credits")
        val ACTIVE_PLAN = stringPreferencesKey("active_plan")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE_CODE] ?: AppLanguage.ENGLISH.code),
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            cloudAiConsentGranted = prefs[Keys.CLOUD_AI_CONSENT] ?: false,
            isPremium = prefs[Keys.IS_PREMIUM] ?: false,
            rewardedHdCredits = prefs[Keys.REWARDED_HD_CREDITS] ?: 1,
            activePlanName = prefs[Keys.ACTIVE_PLAN] ?: "Free"
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE_CODE] = language.code }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setCloudAiConsent(granted: Boolean) {
        context.dataStore.edit { it[Keys.CLOUD_AI_CONSENT] = granted }
    }

    suspend fun setPremium(isPremium: Boolean, planName: String = if (isPremium) "Pro Annual" else "Free") {
        context.dataStore.edit {
            it[Keys.IS_PREMIUM] = isPremium
            it[Keys.ACTIVE_PLAN] = planName
        }
    }

    suspend fun addRewardedHdCredit(amount: Int = 1) {
        context.dataStore.edit {
            val current = it[Keys.REWARDED_HD_CREDITS] ?: 0
            it[Keys.REWARDED_HD_CREDITS] = current + amount
        }
    }

    suspend fun consumeRewardedHdCredit(): Boolean {
        var consumed = false
        context.dataStore.edit {
            val current = it[Keys.REWARDED_HD_CREDITS] ?: 0
            if (current > 0) {
                it[Keys.REWARDED_HD_CREDITS] = current - 1
                consumed = true
            }
        }
        return consumed
    }
}
