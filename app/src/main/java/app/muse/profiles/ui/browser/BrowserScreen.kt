package app.muse.profiles.ui.browser

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.muse.profiles.data.AppSettings
import app.muse.profiles.data.ProfileColors
import app.muse.profiles.data.ProfileEntity
import app.muse.profiles.ui.components.ProfileAvatar
import app.muse.profiles.ui.components.ProfileDialog
import app.muse.profiles.util.START_URL
import app.muse.profiles.util.findActivity
import app.muse.profiles.util.hostOf
import app.muse.profiles.web.BrowserDelegate
import app.muse.profiles.web.BrowserTab
import kotlinx.coroutines.delay

@Composable
fun BrowserScreen(
    onClose: () -> Unit,
    onSettings: () -> Unit,
    vm: BrowserViewModel = hiltViewModel(),
) {
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val currentId by vm.currentId.collectAsStateWithLifecycle()

    val list = profiles
    val s = settings
    val profile = list?.firstOrNull { it.id == currentId }

    when {
        list != null && profile == null -> LaunchedEffect(Unit) { onClose() }
        list == null || profile == null || s == null ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        else -> BrowserContent(profile, list, s, vm, onClose, onSettings)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowserContent(
    profile: ProfileEntity,
    profiles: List<ProfileEntity>,
    settings: AppSettings,
    vm: BrowserViewModel,
    onClose: () -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val tab = remember(profile.id) { vm.tabs.tab(profile, settings) }

    var showSheet by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf<Pair<View, WebChromeClient.CustomViewCallback>?>(null) }
    var permissionPrompt by remember { mutableStateOf<PermissionRequest?>(null) }
    var pendingGrant by remember { mutableStateOf<PermissionRequest?>(null) }
    var fileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    // --- tab lifecycle -------------------------------------------------------------------
    LaunchedEffect(tab) {
        vm.tabs.activate(tab)
        vm.touch(profile.id)
    }
    LaunchedEffect(tab, settings) { tab.applySettings(settings) }
    DisposableEffect(tab) {
        tab.webView.onResume()
        onDispose {
            tab.webView.onPause()
            tab.persist()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tab.webView.onResume() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        tab.webView.onPause()
        tab.persist()
    }

    // --- pull to refresh -----------------------------------------------------------------
    LaunchedEffect(tab.loading) { if (!tab.loading) refreshing = false }
    LaunchedEffect(refreshing) {
        if (refreshing) {
            delay(8_000)
            refreshing = false
        }
    }

    // --- activity result launchers -------------------------------------------------------
    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        fileCallback?.onReceiveValue(
            WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        )
        fileCallback = null
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val req = pendingGrant
        pendingGrant = null
        if (req != null) grantAllowed(req, context)
    }

    // --- delegate: lets pooled WebViews reach Compose UI ---------------------------------
    DisposableEffect(vm.tabs) {
        vm.tabs.delegate = object : BrowserDelegate {
            override fun onFileChooser(
                callback: ValueCallback<Array<Uri>>,
                params: WebChromeClient.FileChooserParams,
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                try {
                    fileLauncher.launch(params.createIntent())
                } catch (e: Exception) {
                    fileCallback = null
                    callback.onReceiveValue(null)
                }
                return true
            }

            override fun onPermission(request: PermissionRequest) {
                permissionPrompt = request
            }

            override fun onPermissionCanceled(request: PermissionRequest) {
                if (permissionPrompt == request) permissionPrompt = null
            }

            override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                custom = view to callback
            }

            override fun onHideCustomView() {
                custom = null
            }

            override fun onMessage(text: String) {
                Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            }
        }
        onDispose { vm.tabs.delegate = null }
    }

    // --- fullscreen video: hide system bars ----------------------------------------------
    val rootView = LocalView.current
    val inFullscreen = custom != null
    DisposableEffect(inFullscreen) {
        val window = context.findActivity()?.window
        if (window != null) {
            val c = WindowCompat.getInsetsController(window, rootView)
            if (inFullscreen) {
                c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                c.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                c.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            context.findActivity()?.window?.let {
                WindowCompat.getInsetsController(it, rootView).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BackHandler(enabled = custom != null) {
        custom?.second?.onCustomViewHidden()
        custom = null
    }
    BackHandler(enabled = custom == null && tab.canGoBack) { tab.webView.goBack() }

    // --- layout --------------------------------------------------------------------------
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                Surface(tonalElevation = 2.dp) {
                    Column(Modifier.statusBarsPadding()) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = onClose) {
                                Icon(Icons.Default.Home, contentDescription = "All profiles")
                            }
                            AddressBar(tab = tab, modifier = Modifier.weight(1f))
                            IconButton(onClick = { showSheet = true }) {
                                ProfileAvatar(profile, 32.dp)
                            }
                        }
                        if (tab.loading) {
                            LinearProgressIndicator(
                                progress = { tab.progress / 100f },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                }
            },
            bottomBar = {
                Surface(tonalElevation = 3.dp) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                        horizontalArrangement = Arrangement.SpaceAround,
                    ) {
                        IconButton(onClick = { tab.webView.goBack() }, enabled = tab.canGoBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        IconButton(onClick = { tab.webView.goForward() }, enabled = tab.canGoForward) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward")
                        }
                        IconButton(onClick = {
                            if (tab.loading) tab.webView.stopLoading() else tab.webView.reload()
                        }) {
                            Icon(
                                if (tab.loading) Icons.Default.Close else Icons.Default.Refresh,
                                contentDescription = if (tab.loading) "Stop" else "Reload",
                            )
                        }
                        IconButton(onClick = { tab.load(START_URL) }) {
                            Icon(Icons.Default.Language, contentDescription = "muse.ai home")
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Menu")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Switch profile") },
                                    leadingIcon = { Icon(Icons.Default.SwitchAccount, null) },
                                    onClick = { menuOpen = false; showSheet = true },
                                )
                                DropdownMenuItem(
                                    text = { Text("Settings") },
                                    leadingIcon = { Icon(Icons.Default.Settings, null) },
                                    onClick = { menuOpen = false; onSettings() },
                                )
                            }
                        }
                    }
                }
            },
        ) { padding ->
            Column(Modifier.padding(padding)) {
                if (!vm.tabs.isolated) {
                    Surface(color = MaterialTheme.colorScheme.errorContainer) {
                        Text(
                            "This device's WebView cannot isolate profiles. Switching profiles " +
                                "signs you out. Update \"Android System WebView\" to enable " +
                                "separate logins.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = {
                        refreshing = true
                        tab.webView.reload()
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    androidx.compose.runtime.key(tab) {
                        AndroidView(
                            factory = { ctx -> tab.attachTo(ctx) },
                            modifier = Modifier.fillMaxSize(),
                            onRelease = { tab.detach() },
                        )
                    }
                }
            }
        }

        // Fullscreen video overlay
        custom?.let { (view, _) ->
            androidx.compose.runtime.key(view) {
                AndroidView(
                    factory = {
                        (view.parent as? ViewGroup)?.removeView(view)
                        view
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                )
            }
        }
    }

    // --- profile switcher ----------------------------------------------------------------
    if (showSheet) {
        ModalBottomSheet(onDismissRequest = { showSheet = false }) {
            Column(
                Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text("Switch profile", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                profiles.forEach { p ->
                    ListItem(
                        headlineContent = { Text(p.name) },
                        supportingContent = { Text(hostOf(p.lastUrl)) },
                        leadingContent = { ProfileAvatar(p, 40.dp) },
                        trailingContent = {
                            if (p.id == profile.id) Icon(Icons.Default.Check, contentDescription = "Current")
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            vm.select(p.id)
                            showSheet = false
                        },
                    )
                }
                ListItem(
                    headlineContent = { Text("New profile") },
                    leadingContent = { Icon(Icons.Default.Add, contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable {
                        showSheet = false
                        showCreate = true
                    },
                )
                ListItem(
                    headlineContent = { Text("Manage profiles") },
                    leadingContent = { Icon(Icons.Default.Home, contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable {
                        showSheet = false
                        onClose()
                    },
                )
            }
        }
    }

    if (showCreate) {
        ProfileDialog(
            title = "New profile",
            confirmLabel = "Create",
            initialColor = ProfileColors.random(),
            onDismiss = { showCreate = false },
            onConfirm = { name, color ->
                vm.create(name, color)
                showCreate = false
            },
        )
    }

    // --- camera / mic permission prompt --------------------------------------------------
    permissionPrompt?.let { req ->
        val wanted = req.resources.mapNotNull {
            when (it) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> "camera"
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> "microphone"
                else -> null
            }
        }
        if (wanted.isEmpty()) {
            LaunchedEffect(req) {
                req.deny()
                permissionPrompt = null
            }
        } else {
            AlertDialog(
                onDismissRequest = {
                    req.deny()
                    permissionPrompt = null
                },
                title = { Text("Permission request") },
                text = { Text("${req.origin.host} wants to use your ${wanted.joinToString(" and ")}.") },
                confirmButton = {
                    TextButton(onClick = {
                        permissionPrompt = null
                        val missing = req.resources.mapNotNull(::androidPermissionFor)
                            .filter {
                                ContextCompat.checkSelfPermission(context, it) !=
                                    PackageManager.PERMISSION_GRANTED
                            }
                        if (missing.isEmpty()) {
                            grantAllowed(req, context)
                        } else {
                            pendingGrant = req
                            permLauncher.launch(missing.toTypedArray())
                        }
                    }) { Text("Allow") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        req.deny()
                        permissionPrompt = null
                    }) { Text("Deny") }
                },
            )
        }
    }
}

@Composable
private fun AddressBar(tab: BrowserTab, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    var editing by remember { mutableStateOf(false) }
    var text by remember(tab) { mutableStateOf(tab.url) }
    LaunchedEffect(tab.url, editing) { if (!editing) text = tab.url }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.height(44.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (tab.url.startsWith("https")) Icons.Default.Lock else Icons.Default.Public,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(8.dp))
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = {
                    tab.load(text)
                    focus.clearFocus()
                }),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { editing = it.isFocused },
            )
        }
    }
}

private fun androidPermissionFor(resource: String): String? = when (resource) {
    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> Manifest.permission.CAMERA
    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> Manifest.permission.RECORD_AUDIO
    else -> null
}

/** Grants only the resources whose Android runtime permission is actually held. */
private fun grantAllowed(req: PermissionRequest, context: Context) {
    val ok = req.resources.filter { r ->
        androidPermissionFor(r)?.let {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        } == true
    }
    if (ok.isEmpty()) req.deny() else req.grant(ok.toTypedArray())
}
