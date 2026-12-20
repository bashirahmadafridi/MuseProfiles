package app.muse.profiles.web

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewFeature
import app.muse.profiles.data.AppSettings
import app.muse.profiles.data.ProfileEntity
import app.muse.profiles.data.ProfileRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * App-scoped pool of tabs (one WebView per profile). Because it outlives the Activity,
 * each profile keeps its page, scroll position and media state across rotation and switching.
 */
@Singleton
class TabManager @Inject constructor(
    @ApplicationContext private val app: Context,
    private val repo: ProfileRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val tabs = HashMap<String, BrowserTab>()
    private var activeId: String? = null

    /** True when the installed WebView supports separate profiles (cookies/storage per profile). */
    val isolated: Boolean = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    @Volatile
    var delegate: BrowserDelegate? = null

    fun tab(profile: ProfileEntity, settings: AppSettings): BrowserTab =
        tabs.getOrPut(profile.id) { BrowserTab(app, profile, isolated, this, settings) }

    fun persist(id: String, url: String, scrollY: Int) {
        scope.launch { repo.saveState(id, url, scrollY) }
    }

    /**
     * Fallback for old WebViews: there is only one cookie jar, so switching profiles
     * clears it to avoid mixing accounts.
     */
    fun activate(tab: BrowserTab) {
        if (!isolated && activeId != null && activeId != tab.profile.id) {
            WebStorage.getInstance().deleteAllData()
            CookieManager.getInstance().removeAllCookies { tab.webView.post { tab.webView.reload() } }
        }
        activeId = tab.profile.id
    }

    fun clearData(profile: ProfileEntity, settings: AppSettings) {
        tab(profile, settings).clearData()
    }

    suspend fun deleteProfile(profile: ProfileEntity) {
        tabs.remove(profile.id)?.destroy()
        if (activeId == profile.id) activeId = null
        if (!isolated) return

        val name = profile.webProfileName
        repeat(3) {
            val done = runCatching {
                val store = ProfileStore.getInstance()
                store.getProfile(name)?.let {
                    it.cookieManager.removeAllCookies(null)
                    it.webStorage.deleteAllData()
                }
                store.deleteProfile(name)
                true
            }.getOrDefault(false)
            if (done) return
            delay(400)
        }
    }
}
