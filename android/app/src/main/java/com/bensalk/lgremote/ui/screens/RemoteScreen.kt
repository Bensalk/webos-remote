package com.bensalk.lgremote.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsInputHdmi
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bensalk.lgremote.tv.TvManager
import com.bensalk.lgremote.ui.components.IconKey
import com.bensalk.lgremote.ui.components.RemoteKey
import com.bensalk.lgremote.ui.components.TextKey
import com.bensalk.lgremote.ui.components.TvIcon
import com.bensalk.lgremote.ui.theme.Lg

/** Main remote, laid out like the LG Magic Remote / ThinQ remote. */
@Composable
fun RemoteScreen() {
    val state by TvManager.state.collectAsState()
    val settings by TvManager.settings.collectAsState()
    var showNumbers by remember { mutableStateOf(false) }
    var showInputs by remember { mutableStateOf(false) }
    var showTvSwitcher by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }
    var showUrlDialog by remember { mutableStateOf(false) }
    var urlText by remember { mutableStateOf("") }
    var volumeOverlayVisible by remember { mutableStateOf(false) }
    val voice = rememberVoiceTyping()

    // Show volume overlay for 2 s whenever volume changes.
    LaunchedEffect(state.volume) {
        if (state.volume != null) {
            volumeOverlayVisible = true
            delay(2_000)
            volumeOverlayVisible = false
        }
    }

    Box(Modifier.fillMaxWidth()) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Top row: power, numbers, input, sleep, quick settings
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconKey(
                Icons.Filled.PowerSettingsNew, "Power", { TvManager.powerToggle() },
                color = Lg.Red, pressedColor = Lg.RedPressed, tint = Color.White,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextKey("123", { showNumbers = true }, label = "Numbers")
                IconKey(Icons.Filled.SettingsInputHdmi, "Input", {
                    TvManager.refreshInputs()
                    showInputs = true
                })
                IconKey(
                    Icons.Filled.Bedtime,
                    if (state.sleepTimerMinutes != null) "Sleep: ${state.sleepTimerMinutes}m" else "Sleep timer",
                    { showSleepTimer = true },
                    tint = if (state.sleepTimerMinutes != null) Lg.Accent else Lg.Text,
                )
                IconKey(Icons.Filled.Language, "Open URL", { showUrlDialog = true })
                IconKey(Icons.Filled.Settings, "Quick settings", { TvManager.button("MENU") })
            }
        }

        Spacer(Modifier.height(14.dp))

        // Volume rocker | mute, mic, guide | channel rocker
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Rocker(
                label = state.volume?.toString() ?: "VOL",
                caption = if (state.volume != null) "VOL" else null,
                upIcon = Icons.Filled.Add,
                downIcon = Icons.Filled.Remove,
                upLabel = "Volume up",
                downLabel = "Volume down",
                onUp = { TvManager.volumeUp() },
                onDown = { TvManager.volumeDown() },
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                IconKey(
                    if (state.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    if (state.muted) "Unmute" else "Mute",
                    { TvManager.toggleMute() },
                    tint = if (state.muted) Lg.Accent else Lg.Text,
                )
                IconKey(Icons.Filled.Mic, "Voice typing", voice, color = Lg.Key, tint = Lg.Accent)
                IconKey(Icons.Filled.LiveTv, "Guide", { TvManager.button("GUIDE") })
            }
            Rocker(
                label = "CH",
                caption = null,
                upIcon = Icons.Filled.KeyboardArrowUp,
                downIcon = Icons.Filled.KeyboardArrowDown,
                upLabel = "Channel up",
                downLabel = "Channel down",
                onUp = { TvManager.channelUp() },
                onDown = { TvManager.channelDown() },
            )
        }

        Spacer(Modifier.height(14.dp))
        DPad(size = 226.dp)
        Spacer(Modifier.height(12.dp))

        // Back / Home / Exit
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            IconKey(Icons.AutoMirrored.Filled.ArrowBack, "Back", { TvManager.button("BACK") })
            IconKey(Icons.Filled.Home, "Home", { TvManager.button("HOME") })
            IconKey(Icons.Filled.Close, "Exit", { TvManager.button("EXIT") })
        }

        Spacer(Modifier.height(12.dp))

        // Media
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            IconKey(Icons.Filled.FastRewind, "Rewind", { TvManager.button("REWIND") }, size = 52.dp)
            IconKey(Icons.Filled.PlayArrow, "Play", { TvManager.play() }, size = 52.dp)
            IconKey(Icons.Filled.Pause, "Pause", { TvManager.pause() }, size = 52.dp)
            IconKey(Icons.Filled.Stop, "Stop", { TvManager.button("STOP") }, size = 52.dp)
            IconKey(Icons.Filled.FastForward, "Fast forward", { TvManager.button("FASTFORWARD") }, size = 52.dp)
        }

        // Extra gap so the colour keys start just below the screen edge instead of half-showing.
        Spacer(Modifier.height(48.dp))

        // Colour keys
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ColorKey(Color(0xFFDC2626), "Red", Modifier.weight(1f)) { TvManager.button("RED") }
            ColorKey(Color(0xFF16A34A), "Green", Modifier.weight(1f)) { TvManager.button("GREEN") }
            ColorKey(Color(0xFFEAB308), "Yellow", Modifier.weight(1f)) { TvManager.button("YELLOW") }
            ColorKey(Color(0xFF2563EB), "Blue", Modifier.weight(1f)) { TvManager.button("BLUE") }
        }

        // Pinned apps (like the app buttons on the Magic Remote)
        val pinned = settings.pinnedApps.mapNotNull { id -> state.apps.firstOrNull { it.id == id } }
        if (pinned.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Text(
                "Quick apps  ·  pin more in the Apps tab",
                color = Lg.Faint,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                pinned.forEach { app ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(68.dp)) {
                        RemoteKey(
                            onClick = { TvManager.launch(app.id) },
                            modifier = Modifier.size(60.dp),
                            label = app.title,
                            shape = RoundedCornerShape(16.dp),
                        ) { TvIcon(app.icon, app.title, Modifier.size(60.dp)) }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            app.title, color = Lg.Dim, fontSize = 11.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        // App keys: always shown, switch the TV on first if it is off (like the Magic Remote).
        Spacer(Modifier.height(24.dp))
        Text(
            "Apps  ·  turns the TV on if needed",
            color = Lg.Faint,
            fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        val appKeys = listOf(
            Triple("YouTube", "youtube", "youtube.leanback.v4"),
            Triple("Netflix", "netflix", "netflix"),
            Triple("Prime", "prime", "amazon"),
            Triple("Hotstar", "hotstar", "hotstar"),
            Triple("HomeVision", "homevision", "com.bensal.homevision"),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            appKeys.forEach { (label, keyword, id) ->
                RemoteKey(
                    onClick = { TvManager.launchAppKey(keyword, id) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    label = label,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(
                        label, color = Lg.Text, fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center).padding(horizontal = 2.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showNumbers) NumberPadSheet { showNumbers = false }
    if (showInputs) InputsSheet { showInputs = false }
    if (showSleepTimer) SleepTimerSheet { showSleepTimer = false }
    if (showTvSwitcher) TvSwitcherSheet { showTvSwitcher = false }

    // Volume overlay — floats over the remote, fades in/out.
    AnimatedVisibility(
        visible = volumeOverlayVisible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.TopCenter).padding(top = 70.dp),
    ) {
        Box(
            Modifier
                .background(Lg.Surface.copy(alpha = 0.95f), RoundedCornerShape(16.dp))
                .padding(horizontal = 32.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    if (state.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    null, tint = Lg.Accent, modifier = Modifier.size(22.dp),
                )
                Text(
                    state.volume?.toString() ?: "--",
                    color = Lg.Text,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
    } // end Box wrapper

    // URL dialog
    if (showUrlDialog) {
        AlertDialog(
            onDismissRequest = { showUrlDialog = false; urlText = "" },
            title = { Text("Open URL on TV", color = Lg.Text) },
            text = {
                OutlinedTextField(
                    value = urlText,
                    onValueChange = { urlText = it },
                    placeholder = { Text("https://youtube.com", color = Lg.Faint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (urlText.isNotBlank()) TvManager.openUrl(urlText.trim())
                    showUrlDialog = false; urlText = ""
                }) { Text("Open", color = Lg.Accent) }
            },
            dismissButton = {
                TextButton(onClick = { showUrlDialog = false; urlText = "" }) {
                    Text("Cancel", color = Lg.Dim)
                }
            },
            containerColor = Lg.Surface,
        )
    }
}

/** Big round arrow pad with OK in the middle. Hold an arrow to repeat. */
@Composable
fun DPad(size: Dp) {
    val arrow = size * 0.32f
    Box(
        Modifier.size(size).background(Lg.Surface, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        RemoteKey(
            { TvManager.button("UP") }, Modifier.align(Alignment.TopCenter).padding(top = 6.dp).size(arrow),
            label = "Up", color = Color.Transparent, repeat = true,
        ) { Icon(Icons.Filled.KeyboardArrowUp, null, tint = Lg.Text, modifier = Modifier.size(34.dp)) }
        RemoteKey(
            { TvManager.button("DOWN") }, Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(arrow),
            label = "Down", color = Color.Transparent, repeat = true,
        ) { Icon(Icons.Filled.KeyboardArrowDown, null, tint = Lg.Text, modifier = Modifier.size(34.dp)) }
        RemoteKey(
            { TvManager.button("LEFT") }, Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(arrow),
            label = "Left", color = Color.Transparent, repeat = true,
        ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = Lg.Text, modifier = Modifier.size(34.dp)) }
        RemoteKey(
            { TvManager.button("RIGHT") }, Modifier.align(Alignment.CenterEnd).padding(end = 6.dp).size(arrow),
            label = "Right", color = Color.Transparent, repeat = true,
        ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Lg.Text, modifier = Modifier.size(34.dp)) }
        RemoteKey(
            { TvManager.button("ENTER") }, Modifier.size(size * 0.38f),
            label = "OK", color = Lg.Key,
        ) { Text("OK", color = Lg.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    }
}

/** Tall rounded rocker for volume or channel. Hold to repeat. */
@Composable
private fun Rocker(
    label: String,
    caption: String?,
    upIcon: ImageVector,
    downIcon: ImageVector,
    upLabel: String,
    downLabel: String,
    onUp: () -> Unit,
    onDown: () -> Unit,
) {
    Column(
        Modifier
            .width(72.dp)
            .height(204.dp)
            .background(Lg.Surface, RoundedCornerShape(36.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RemoteKey(
            onUp, Modifier.fillMaxWidth().weight(1f),
            label = upLabel, shape = RoundedCornerShape(36.dp), color = Color.Transparent, repeat = true,
        ) { Icon(upIcon, null, tint = Lg.Text, modifier = Modifier.size(28.dp)) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = Lg.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (caption != null) Text(caption, color = Lg.Faint, fontSize = 10.sp)
        }
        RemoteKey(
            onDown, Modifier.fillMaxWidth().weight(1f),
            label = downLabel, shape = RoundedCornerShape(36.dp), color = Color.Transparent, repeat = true,
        ) { Icon(downIcon, null, tint = Lg.Text, modifier = Modifier.size(28.dp)) }
    }
}

@Composable
private fun ColorKey(color: Color, label: String, modifier: Modifier, onClick: () -> Unit) {
    RemoteKey(
        onClick, modifier.height(30.dp),
        label = label, shape = RoundedCornerShape(15.dp), color = Lg.Key,
    ) {
        Box(Modifier.width(34.dp).height(8.dp).background(color, RoundedCornerShape(4.dp)))
    }
}

/** Mic button: speak, and the words are typed into the TV's search box. */
@Composable
fun rememberVoiceTyping(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val words = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!words.isNullOrBlank()) TvManager.insertText(words)
    }
    return {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say what to type on the TV")
        try {
            launcher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Voice typing isn't available on this phone", Toast.LENGTH_SHORT).show()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NumberPadSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Lg.Surface) {
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "-", "0", "LIST")
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp).padding(bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(keys) { key ->
                val button = when (key) {
                    "-" -> "DASH"
                    else -> key
                }
                TextKey(
                    text = if (key == "LIST") "List" else key,
                    onClick = { TvManager.button(button) },
                    modifier = Modifier.fillMaxWidth(),
                    size = 60.dp,
                    fontSize = if (key.length > 1) 14.sp else 22.sp,
                    shape = RoundedCornerShape(16.dp),
                    label = if (key == "LIST") "Channel list" else key,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InputsSheet(onDismiss: () -> Unit) {
    val state by TvManager.state.collectAsState()
    LaunchedEffect(Unit) { TvManager.refreshInputs() }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Lg.Surface) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text("Choose input", color = Lg.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            InputRow("Live TV", "Aerial / cable", true) {
                TvManager.launch("com.webos.app.livetv")
                onDismiss()
            }
            if (state.inputs.isEmpty()) {
                Text("Loading inputs…", color = Lg.Dim, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
            }
            state.inputs.forEach { input ->
                InputRow(input.label, if (input.connected) "Connected" else "Nothing plugged in", input.connected) {
                    TvManager.switchInput(input)
                    onDismiss()
                }
            }
        }
    }
}

@Composable
private fun InputRow(title: String, subtitle: String, active: Boolean, onClick: () -> Unit) {
    RemoteKey(
        onClick, Modifier.fillMaxWidth().padding(vertical = 4.dp).height(60.dp),
        label = title, shape = RoundedCornerShape(14.dp), color = Lg.Key,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(10.dp).background(if (active) Lg.Green else Lg.Faint, CircleShape),
            )
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, color = Lg.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, color = Lg.Dim, fontSize = 12.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SleepTimerSheet(onDismiss: () -> Unit) {
    val state by TvManager.state.collectAsState()
    val options = listOf(30, 60, 90, 120)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Lg.Surface) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 36.dp)) {
            Text("Sleep timer", color = Lg.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("TV turns off automatically after the set time.", color = Lg.Dim, fontSize = 13.sp)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                options.forEach { mins ->
                    FilterChip(
                        selected = state.sleepTimerMinutes == mins,
                        onClick = { TvManager.setSleepTimer(mins); onDismiss() },
                        label = { Text("${mins}m") },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Lg.Accent,
                            selectedLabelColor = Lg.Bg,
                        ),
                    )
                }
            }
            if (state.sleepTimerMinutes != null) {
                Spacer(Modifier.height(12.dp))
                RemoteKey(
                    { TvManager.cancelSleepTimer(); onDismiss() },
                    Modifier.fillMaxWidth().height(52.dp),
                    label = "Cancel timer",
                    shape = RoundedCornerShape(14.dp),
                    color = Lg.Key,
                ) { Text("Cancel timer (${state.sleepTimerMinutes}m remaining)", color = Lg.Text, fontSize = 15.sp) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TvSwitcherSheet(onDismiss: () -> Unit) {
    val state by TvManager.state.collectAsState()
    val tvs = remember { TvManager.savedTvs() }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Lg.Surface) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 36.dp)) {
            Text("Switch TV", color = Lg.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            tvs.forEach { tv ->
                val current = tv.host == state.host
                RemoteKey(
                    onClick = { if (!current) TvManager.connect(tv.host, tv.name); onDismiss() },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(60.dp),
                    label = tv.name,
                    shape = RoundedCornerShape(14.dp),
                    color = if (current) Lg.Accent.copy(alpha = 0.15f) else Lg.Key,
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(10.dp).background(if (current) Lg.Green else Lg.Faint, CircleShape))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tv.name, color = Lg.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text(tv.host, color = Lg.Dim, fontSize = 12.sp)
                        }
                        if (current) Text("Connected", color = Lg.Accent, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
