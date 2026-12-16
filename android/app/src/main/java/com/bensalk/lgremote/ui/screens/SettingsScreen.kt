package com.bensalk.lgremote.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bensalk.lgremote.BuildConfig
import com.bensalk.lgremote.data.AppTheme
import com.bensalk.lgremote.extras.RemoteNotification
import com.bensalk.lgremote.tv.TvManager
import com.bensalk.lgremote.ui.theme.Lg

@Composable
fun SettingsScreen(onBack: () -> Unit, onAddTv: () -> Unit) {
    val context = LocalContext.current
    val settings by TvManager.settings.collectAsState()
    val state by TvManager.state.collectAsState()
    var tvListVersion by remember { mutableIntStateOf(0) }
    val tvs = remember(tvListVersion, state.host, state.conn) { TvManager.savedTvs() }

    val phonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        TvManager.updateSettings { it.copy(quietOnCalls = granted) }
    }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        TvManager.updateSettings { it.copy(notificationRemote = granted) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Lg.Bg)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Lg.Text) }
            Text("Settings", color = Lg.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }

        Section("Your TVs")
        tvs.forEach { tv ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .background(Lg.Surface, RoundedCornerShape(14.dp))
                    .clickable { TvManager.connect(tv.host, tv.name) }
                    .padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(tv.name, color = Lg.Text, fontSize = 15.sp)
                    Text(
                        if (tv.host == state.host) "${tv.host}  ·  in use" else tv.host,
                        color = if (tv.host == state.host) Lg.Accent else Lg.Dim,
                        fontSize = 12.sp,
                    )
                }
                IconButton(onClick = {
                    TvManager.forget(tv.host)
                    tvListVersion++
                }) { Icon(Icons.Filled.Delete, "Forget ${tv.name}", tint = Lg.Dim) }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp)
                .background(Lg.Surface, RoundedCornerShape(14.dp))
                .clickable(onClick = onAddTv)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Add, null, tint = Lg.Accent)
            Spacer(Modifier.width(10.dp))
            Text("Add another TV", color = Lg.Accent, fontSize = 15.sp)
        }

        Section("Controls")

        // Theme
        Text("Theme", color = Lg.Text, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AppTheme.entries) { theme ->
                val label = when (theme) {
                    AppTheme.System -> "System default"
                    AppTheme.Dark -> "Dark"
                    AppTheme.Light -> "Light"
                }
                FilterChip(
                    selected = settings.theme == theme,
                    onClick = { TvManager.updateSettings { it.copy(theme = theme) } },
                    label = { Text(label, fontSize = 13.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Lg.Surface,
                        labelColor = Lg.Text,
                        selectedContainerColor = Lg.Accent,
                        selectedLabelColor = Lg.Bg,
                    ),
                )
            }
        }

        Toggle("Vibrate on button press", null, settings.haptics) { on ->
            TvManager.updateSettings { it.copy(haptics = on) }
        }
        Toggle(
            "Phone volume buttons control the TV",
            "Works while this app is open and connected.",
            settings.volumeKeys,
        ) { on -> TvManager.updateSettings { it.copy(volumeKeys = on) } }
        Toggle(
            "Keep screen on",
            "Prevents the phone screen from dimming while the remote is open.",
            settings.keepScreenOn,
        ) { on -> TvManager.updateSettings { it.copy(keepScreenOn = on) } }
        Toggle(
            "Landscape mode on touchpad",
            "Rotate the touchpad tab to landscape for a wider surface.",
            settings.landscapeTouchpad,
        ) { on -> TvManager.updateSettings { it.copy(landscapeTouchpad = on) } }

        Toggle(
            "Quiet the TV during calls",
            "Mutes the TV and pauses videos when your phone rings. The sound comes back after the call.",
            settings.quietOnCalls,
        ) { on ->
            val allowed = androidx.core.content.ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_PHONE_STATE,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (on && !allowed) {
                phonePermission.launch(Manifest.permission.READ_PHONE_STATE)
            } else {
                TvManager.updateSettings { it.copy(quietOnCalls = on) }
            }
        }

        Text("Pointer speed", color = Lg.Text, fontSize = 15.sp, modifier = Modifier.padding(top = 14.dp))
        Slider(
            value = settings.pointerSpeed,
            onValueChange = { v -> TvManager.updateSettings { it.copy(pointerSpeed = v) } },
            valueRange = 0.5f..3f,
            colors = SliderDefaults.colors(thumbColor = Lg.Accent, activeTrackColor = Lg.Accent),
        )

        Section("Remote outside the app")
        Toggle(
            "Remote in notification bar",
            "Power, volume, mute, play and pause from the notification shade.",
            settings.notificationRemote,
        ) { on ->
            if (on && !RemoteNotification.canPost(context) && Build.VERSION.SDK_INT >= 33) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                TvManager.updateSettings { it.copy(notificationRemote = on) }
            }
        }
        Info(
            "Home-screen widget",
            "Long-press your home screen → Widgets → LG Remote, and drag it onto the screen.",
        )

        Section("Turning the TV on")
        Info(
            "Switch the TV on from the phone",
            "On the TV, turn on \"Mobile TV On\" (also called \"Turn on via Wi-Fi\"). " +
                "It's in the TV's settings under General or Connection, depending on the model. " +
                "Then connect once while the TV is on.",
        )

        // TV picture/sound settings — only when connected
        if (state.connected) {
            Section("Picture & Sound")

            Text("Backlight", color = Lg.Text, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
            var backlight by remember { mutableFloatStateOf(80f) }
            Slider(
                value = backlight,
                onValueChange = { backlight = it },
                onValueChangeFinished = { TvManager.setBacklight(backlight.toInt()) },
                valueRange = 0f..100f,
                colors = SliderDefaults.colors(thumbColor = Lg.Accent, activeTrackColor = Lg.Accent),
            )

            Text("Picture mode", color = Lg.Text, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            val pictureModes = listOf("vivid" to "Vivid", "standard" to "Standard", "cinema" to "Cinema", "sport" to "Sport", "game" to "Game")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(pictureModes) { (id, label) ->
                    FilterChip(
                        selected = false,
                        onClick = { TvManager.setPictureMode(id) },
                        label = { Text(label, fontSize = 13.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Lg.Surface,
                            labelColor = Lg.Text,
                            selectedContainerColor = Lg.Accent,
                            selectedLabelColor = Lg.Bg,
                        ),
                    )
                }
            }

            Text("Sound output", color = Lg.Text, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            val soundOutputs = listOf(
                "tv_speaker" to "TV Speaker",
                "bluetooth_soundbar" to "Bluetooth",
                "optical" to "Optical",
                "external_arc" to "HDMI ARC",
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(soundOutputs) { (id, label) ->
                    FilterChip(
                        selected = state.soundOutput == id,
                        onClick = { TvManager.setSoundOutput(id) },
                        label = { Text(label, fontSize = 13.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Lg.Surface,
                            labelColor = Lg.Text,
                            selectedContainerColor = Lg.Accent,
                            selectedLabelColor = Lg.Bg,
                        ),
                    )
                }
            }
        }

        // Device information — only shown when connected and info is available
        if (state.connected && (state.deviceModel != null || state.deviceWebOs != null)) {
            Section("Device information")
            state.deviceModel?.let { InfoRow("Device", it) }
            state.deviceBoardType?.let { InfoRow("Type", it) }
            state.deviceWebOs?.let { InfoRow("webOS", it) }
            state.deviceSerial?.let { InfoRow("Serial number", it) }
            InfoRow("IP address", state.host ?: "—")
        }

        Section("About")
        val ctx = LocalContext.current
        fun openUrl(url: String) = ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        Info("WebOS Remote ${BuildConfig.VERSION_NAME}", "Works on the same Wi-Fi as your LG webOS TV. No account needed.")
        InfoRow("Developer", "Bensal")
        InfoRow(
            "Source code",
            "github.com/Bensalk/webos-remote",
            modifier = Modifier.clickable { openUrl("https://github.com/Bensalk/webos-remote") },
            valueColor = Lg.Accent,
        )
        InfoRow(
            "Report a bug",
            "Open GitHub Issues",
            modifier = Modifier.clickable { openUrl("https://github.com/Bensalk/webos-remote/issues/new") },
            valueColor = Lg.Accent,
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        color = Lg.Accent,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun Toggle(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Lg.Text, fontSize = 15.sp)
            if (subtitle != null) Text(subtitle, color = Lg.Dim, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Lg.Red),
        )
    }
}

@Composable
private fun Info(title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(title, color = Lg.Text, fontSize = 15.sp)
        Text(body, color = Lg.Dim, fontSize = 12.sp)
    }
}

@Composable
private fun InfoRow(label: String, value: String, modifier: Modifier = Modifier, valueColor: androidx.compose.ui.graphics.Color = Lg.Text) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Lg.Dim, fontSize = 13.sp, modifier = Modifier.width(130.dp))
        Text(value, color = valueColor, fontSize = 13.sp)
    }
}
