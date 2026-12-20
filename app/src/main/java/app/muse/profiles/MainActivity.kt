package app.muse.profiles

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.muse.profiles.data.AppSettings
import app.muse.profiles.data.SettingsStore
import app.muse.profiles.ui.AppNav
import app.muse.profiles.ui.LockScreen
import app.muse.profiles.ui.theme.MuseTheme
import app.muse.profiles.util.AUTHENTICATORS
import app.muse.profiles.util.canAuthenticate
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject lateinit var settingsStore: SettingsStore

    private var locked by mutableStateOf(true)
    private var startTick by mutableIntStateOf(0)
    private var stoppedAt = 0L
    private var authenticating = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by settingsStore.settings
                .collectAsStateWithLifecycle<AppSettings?>(initialValue = null)
            val s = settings
            if (s == null) {
                Box(Modifier.fillMaxSize())
            } else {
                MuseTheme(s.theme) {
                    val lockActive = s.biometricLock && locked

                    LaunchedEffect(s.biometricLock) {
                        if (!s.biometricLock) locked = false
                    }
                    LaunchedEffect(lockActive, startTick) {
                        if (lockActive) {
                            if (canAuthenticate(this@MainActivity)) authenticate() else locked = false
                        }
                    }

                    Box(Modifier.fillMaxSize()) {
                        AppNav()
                        if (lockActive) LockScreen(onUnlock = { authenticate() })
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (stoppedAt != 0L && SystemClock.elapsedRealtime() - stoppedAt > LOCK_AFTER_MS) {
            locked = true
        }
        startTick++
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = SystemClock.elapsedRealtime()
    }

    private fun authenticate() {
        if (authenticating) return
        authenticating = true
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    authenticating = false
                    locked = false
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    authenticating = false
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Muse Profiles")
            .setAllowedAuthenticators(AUTHENTICATORS)
            .build()
        prompt.authenticate(info)
    }

    private companion object {
        const val LOCK_AFTER_MS = 30_000L
    }
}
