package au.com.receiptbudget.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("receipt_budget_settings")

/** 主题模式：跟随系统 / 白色 / 暗黑色。 */
enum class ThemeMode(val value: String) {
    AUTO("auto"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun from(value: String?): ThemeMode = entries.find { it.value == value } ?: AUTO
    }
}

class PreferencesRepository(private val context: Context) {
    private val onboardingKey = booleanPreferencesKey("onboarding_done")
    private val themeKey = stringPreferencesKey("theme_mode")

    val onboardingDone: Flow<Boolean> = context.dataStore.data.map {
        it[onboardingKey] == true
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map {
        ThemeMode.from(it[themeKey])
    }

    suspend fun markOnboardingDone() {
        context.dataStore.edit { it[onboardingKey] = true }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[themeKey] = mode.value }
    }
}
