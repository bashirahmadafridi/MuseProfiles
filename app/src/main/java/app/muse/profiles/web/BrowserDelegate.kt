package app.muse.profiles.web

import android.net.Uri
import android.view.View
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient

/** Implemented by the browser screen so pooled WebViews can reach Activity-level UI. */
interface BrowserDelegate {
    fun onFileChooser(
        callback: ValueCallback<Array<Uri>>,
        params: WebChromeClient.FileChooserParams,
    ): Boolean

    fun onPermission(request: PermissionRequest)
    fun onPermissionCanceled(request: PermissionRequest)
    fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback)
    fun onHideCustomView()
    fun onMessage(text: String)
}
