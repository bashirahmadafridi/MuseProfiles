package app.muse.profiles.ui.browser

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.muse.profiles.data.AppSettings
import app.muse.profiles.data.ProfileEntity
import app.muse.profiles.data.ProfileRepository
import app.muse.profiles.data.SettingsStore
import app.muse.profiles.web.TabManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class BrowserViewModel @Inject constructor(
    private val handle: SavedStateHandle,
    private val repo: ProfileRepository,
    settingsStore: SettingsStore,
    val tabs: TabManager,
) : ViewModel() {

    private val _currentId = MutableStateFlow(handle.get<String>("profileId").orEmpty())
    val currentId: StateFlow<String> = _currentId.asStateFlow()

    val profiles: StateFlow<List<ProfileEntity>?> = repo.profiles
        .map<List<ProfileEntity>, List<ProfileEntity>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings: StateFlow<AppSettings?> = settingsStore.settings
        .map<AppSettings, AppSettings?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun select(id: String) {
        _currentId.value = id
        handle["profileId"] = id
    }

    fun touch(id: String) {
        viewModelScope.launch { repo.touch(id) }
    }

    fun create(name: String, color: Int) {
        viewModelScope.launch {
            val p = repo.create(name, color)
            select(p.id)
        }
    }
}
