package app.muse.profiles.web

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import app.muse.profiles.data.AppSettings
import app.muse.profiles.data.ProfileEntity
import app.muse.profiles.util.START_URL
import app.muse.profiles.util.isMuseHost

private const val DESKTOP_UA =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/124.0.0.0 Safari/537.36"

/**
 * One WebView per profile. When the WebView supports MULTI_PROFILE, each tab is bound to its
 * own androidx.webkit Profile, which gives it separate cookies, storage and cache.
 */
@SuppressLint("SetJavaScriptEnabled")
class BrowserTab(
    private val app: Context,
    val profile: ProfileEntity,
    private val isolated: Boolean,
    private val manager: TabManager,
    initial: AppSettings,
) {
    val webView: WebView = WebView(MutableContextWrapper(app))

    var url by mutableStateOf(profile.lastUrl)
        private set
    var title by mutableStateOf("")
        private set
    var progress by mutableIntStateOf(0)
        private set
    var loading by mutableStateOf(false)
        private set
    var canGoBack by mutableStateOf(false)
        private set
    var canGoForward by mutableStateOf(false)
        private set

    private var restrict = initial.restrictToMuse
    private var appliedUa: String? = null
    private var pendingScrollY = profile.scrollY
    private val defaultUa: String = WebSettings.getDefaultUserAgent(app).replace("; wv", "")

    init {
        // Must happen before any content is loaded.
        if (isolated) WebViewCompat.setProfile(webView, profile.webProfileName)
        configure()
        applySettings(initial)
        webView.loadUrl(profile.lastUrl.ifBlank { START_URL })
    }

    private fun webProfile(): Profile? =
        if (isolated) ProfileStore.getInstance().getOrCreateProfile(profile.webProfileName) else null

    fun cookies(): CookieManager = webProfile()?.cookieManager ?: CookieManager.getInstance()

    private fun storage(): WebStorage = webProfile()?.webStorage ?: WebStorage.getInstance()

    private fun configure() {
        cookies().setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            setSupportMultipleWindows(true)
            databaseEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = true
            mediaPlaybackRequiresUserGesture = false
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            setGeolocationEnabled(false)
        }

        webView.setDownloadListener { dl, ua, cd, mime, _ -> startDownload(dl, ua, cd, mime) }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                return when (uri.scheme) {
                    "http", "https" -> {
                        if (request.isForMainFrame && !allowed(uri.host)) {
                            manager.delegate?.onMessage("Blocked: ${uri.host}")
                            true
                        } else false
                    }
                    "about", "data", "blob" -> false
                    "mailto", "tel", "sms" -> {
                        runCatching {
                            app.startActivity(
                                Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                        true
                    }
                    else -> true
                }
            }

            override fun onPageStarted(view: WebView, pageUrl: String?, favicon: Bitmap?) {
                loading = true
                pageUrl?.let { this@BrowserTab.url = it }
            }

            override fun onPageFinished(view: WebView, pageUrl: String?) {
                loading = false
                pageUrl?.let { this@BrowserTab.url = it }
                updateNav()
                restoreScrollOnce(view)
                persist()
            }

            override fun doUpdateVisitedHistory(view: WebView, pageUrl: String?, isReload: Boolean) {
                pageUrl?.let { this@BrowserTab.url = it }
                updateNav()
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress = newProgress
            }

            override fun onReceivedTitle(view: WebView, t: String?) {
                title = t.orEmpty()
            }

            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: WebChromeClient.FileChooserParams,
            ): Boolean = manager.delegate?.onFileChooser(filePathCallback, fileChooserParams)
                ?: run { filePathCallback.onReceiveValue(null); true }

            override fun onPermissionRequest(request: PermissionRequest) {
                val d = manager.delegate
                if (d == null) request.deny() else d.onPermission(request)
            }

            override fun onPermissionRequestCanceled(request: PermissionRequest) {
                manager.delegate?.onPermissionCanceled(request)
            }

            override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                val d = manager.delegate
                if (d == null) callback.onCustomViewHidden() else d.onShowCustomView(view, callback)
            }

            override fun onHideCustomView() {
                manager.delegate?.onHideCustomView()
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String,
                callback: GeolocationPermissions.Callback,
            ) {
                callback.invoke(origin, false, false)
            }
        }
    }

    private fun allowed(host: String?): Boolean = !restrict || isMuseHost(host)

    fun applySettings(s: AppSettings) {
        restrict = s.restrictToMuse
        val ua = when {
            s.customUserAgent.isNotBlank() -> s.customUserAgent.trim()
            s.desktopMode -> DESKTOP_UA
            else -> defaultUa
        }
        val firstTime = appliedUa == null
        val changed = appliedUa != ua
        appliedUa = ua
        webView.settings.apply {
            userAgentString = ua
            useWideViewPort = s.desktopMode
            loadWithOverviewMode = s.desktopMode
        }
        if (changed && !firstTime) webView.reload()
    }

    /** Address-bar input: a URL, a bare domain, or a search query. */
    fun load(input: String) {
        val t = input.trim()
        if (t.isEmpty()) return
        val target = when {
            t.startsWith("http://") || t.startsWith("https://") -> t
            !t.contains(' ') && t.contains('.') -> "https://$t"
            else -> "https://duckduckgo.com/?q=" + Uri.encode(t)
        }
        val host = runCatching { Uri.parse(target).host }.getOrNull()
        if (!allowed(host)) {
            manager.delegate?.onMessage("Blocked: $host (muse.ai only mode is on)")
            return
        }
        webView.loadUrl(target)
    }

    private fun updateNav() {
        canGoBack = webView.canGoBack()
        canGoForward = webView.canGoForward()
    }

    private fun restoreScrollOnce(view: WebView) {
        val y = pendingScrollY
        if (y > 0) {
            pendingScrollY = 0
            view.postDelayed({ view.scrollTo(0, y) }, 400)
        }
    }

    fun persist() {
        val u = webView.url ?: return
        manager.persist(profile.id, u, webView.scrollY)
    }

    fun attachTo(context: Context): WebView {
        (webView.context as? MutableContextWrapper)?.baseContext = context
        (webView.parent as? ViewGroup)?.removeView(webView)
        return webView
    }

    fun detach() {
        (webView.parent as? ViewGroup)?.removeView(webView)
        (webView.context as? MutableContextWrapper)?.baseContext = app
    }

    fun clearData() {
        webView.stopLoading()
        val cm = cookies()
        cm.removeAllCookies(null)
        cm.flush()
        storage().deleteAllData()
        webView.clearCache(true)
        webView.clearFormData()
        webView.clearHistory()
        webView.loadUrl(START_URL)
    }

    fun destroy() {
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.stopLoading()
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = null
        webView.destroy()
    }

    private fun startDownload(url: String, ua: String?, cd: String?, mime: String?) {
        runCatching {
            val name = URLUtil.guessFileName(url, cd, mime)
            val req = DownloadManager.Request(Uri.parse(url)).apply {
                mime?.let { setMimeType(it) }
                ua?.let { addRequestHeader("User-Agent", it) }
                cookies().getCookie(url)?.let { addRequestHeader("Cookie", it) }
                setTitle(name)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalFilesDir(app, Environment.DIRECTORY_DOWNLOADS, name)
            }
            (app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
            manager.delegate?.onMessage("Downloading $name")
        }.onFailure {
            manager.delegate?.onMessage("This download is not supported")
        }
    }
}
