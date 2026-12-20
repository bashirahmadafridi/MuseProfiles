package app.muse.profiles.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val desktopMode: Boolean = false,
    val customUserAgent: String = "",
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val biometricLock: Boolean = false,
    val restrictToMuse: Boolean = false,
)

@Singleton
class SettingsStore @Inject constructor(@ApplicationContext private val context: Context) {

    private object Keys {
        val DESKTOP = booleanPreferencesKey("desktop_mode")
        val USER_AGENT = stringPreferencesKey("custom_user_agent")
        val THEME = stringPreferencesKey("theme")
        val BIOMETRIC = booleanPreferencesKey("biometric_lock")
        val RESTRICT = booleanPreferencesKey("restrict_to_muse")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            desktopMode = p[Keys.DESKTOP] ?: false,
            customUserAgent = p[Keys.USER_AGENT] ?: "",
            theme = runCatching { ThemeMode.valueOf(p[Keys.THEME] ?: "SYSTEM") }
                .getOrDefault(ThemeMode.SYSTEM),
            biometricLock = p[Keys.BIOMETRIC] ?: false,
            restrictToMuse = p[Keys.RESTRICT] ?: false,
        )
    }

    suspend fun setDesktopMode(v: Boolean) { context.dataStore.edit { it[Keys.DESKTOP] = v } }
    suspend fun setCustomUserAgent(v: String) { context.dataStore.edit { it[Keys.USER_AGENT] = v } }
    suspend fun setTheme(v: ThemeMode) { context.dataStore.edit { it[Keys.THEME] = v.name } }
    suspend fun setBiometricLock(v: Boolean) { context.dataStore.edit { it[Keys.BIOMETRIC] = v } }
    suspend fun setRestrictToMuse(v: Boolean) { context.dataStore.edit { it[Keys.RESTRICT] = v } }
}
