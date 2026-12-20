package app.muse.profiles.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.muse.profiles.data.AppSettings
import app.muse.profiles.data.ProfileEntity
import app.muse.profiles.data.ProfileRepository
import app.muse.profiles.data.SettingsStore
import app.muse.profiles.data.ThemeMode
import app.muse.profiles.web.TabManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val store: SettingsStore,
    repo: ProfileRepository,
    private val tabs: TabManager,
) : ViewModel() {

    val settings: StateFlow<AppSettings?> = store.settings
        .map<AppSettings, AppSettings?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val profiles: StateFlow<List<ProfileEntity>> = repo.profiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setDesktopMode(v: Boolean) = viewModelScope.launch { store.setDesktopMode(v) }
    fun setCustomUserAgent(v: String) = viewModelScope.launch { store.setCustomUserAgent(v) }
    fun setTheme(v: ThemeMode) = viewModelScope.launch { store.setTheme(v) }
    fun setBiometricLock(v: Boolean) = viewModelScope.launch { store.setBiometricLock(v) }
    fun setRestrictToMuse(v: Boolean) = viewModelScope.launch { store.setRestrictToMuse(v) }

    fun clearData(profile: ProfileEntity) {
        viewModelScope.launch {
            tabs.clearData(profile, store.settings.first())
        }
    }
}
