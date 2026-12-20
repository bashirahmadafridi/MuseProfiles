package app.muse.profiles.ui.settings

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.muse.profiles.data.ProfileEntity
import app.muse.profiles.data.ThemeMode
import app.muse.profiles.ui.components.ProfileAvatar
import app.muse.profiles.util.canAuthenticate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var clearing by remember { mutableStateOf<ProfileEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        val s = settings ?: return@Scaffold
        var ua by remember(s.customUserAgent) { mutableStateOf(s.customUserAgent) }

        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            SectionTitle("Browser")
            SwitchRow(
                title = "Desktop mode",
                subtitle = "Request the desktop version of muse.ai",
                checked = s.desktopMode,
                onChange = { vm.setDesktopMode(it) },
            )
            SwitchRow(
                title = "Only allow muse.ai",
                subtitle = "Block navigation to other domains (may break third-party logins)",
                checked = s.restrictToMuse,
                onChange = { vm.setRestrictToMuse(it) },
            )
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                OutlinedTextField(
                    value = ua,
                    onValueChange = { ua = it },
                    label = { Text("Custom user agent (blank = default)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        vm.setCustomUserAgent(ua.trim())
                        Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
                    },
                    enabled = ua.trim() != s.customUserAgent,
                ) { Text("Save user agent") }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle("Appearance")
            Row(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = s.theme == mode,
                        onClick = { vm.setTheme(mode) },
                        label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            SectionTitle("Security")
            SwitchRow(
                title = "Lock app",
                subtitle = "Ask for fingerprint, face or screen lock when opening the app",
                checked = s.biometricLock,
                onChange = { enable ->
                    if (enable && !canAuthenticate(context)) {
                        Toast.makeText(
                            context,
                            "Set up a screen lock or biometrics in system settings first",
                            Toast.LENGTH_LONG,
                        ).show()
                    } else {
                        vm.setBiometricLock(enable)
                    }
                },
            )

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle("Profile data")
            if (profiles.isEmpty()) {
                Text(
                    "No profiles yet.",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            profiles.forEach { p ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProfileAvatar(p, 36.dp)
                    Text(p.name, Modifier.weight(1f).padding(start = 12.dp))
                    TextButton(onClick = { clearing = p }) { Text("Clear data") }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    clearing?.let { p ->
        AlertDialog(
            onDismissRequest = { clearing = null },
            title = { Text("Clear data for \"${p.name}\"?") },
            text = { Text("This signs the profile out and removes cookies, cache and site storage.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearData(p)
                    clearing = null
                    Toast.makeText(context, "Data cleared", Toast.LENGTH_SHORT).show()
                }) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { clearing = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
