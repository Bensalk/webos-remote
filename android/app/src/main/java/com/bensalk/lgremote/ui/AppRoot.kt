package com.bensalk.lgremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bensalk.lgremote.tv.ConnState
import com.bensalk.lgremote.tv.TvManager
import com.bensalk.lgremote.tv.TvState
import com.bensalk.lgremote.ui.components.LocalHaptics
import com.bensalk.lgremote.ui.screens.AppsScreen
import com.bensalk.lgremote.ui.screens.AutomationScreen
import com.bensalk.lgremote.ui.screens.ChannelsScreen
import com.bensalk.lgremote.ui.screens.ConnectScreen
import com.bensalk.lgremote.ui.screens.KeyboardSheet
import com.bensalk.lgremote.ui.screens.RemoteScreen
import com.bensalk.lgremote.ui.screens.SettingsScreen
import com.bensalk.lgremote.ui.screens.TouchpadScreen
import com.bensalk.lgremote.ui.theme.Lg

private enum class Tab(val title: String, val icon: ImageVector) {
    REMOTE("Remote", Icons.Filled.SettingsRemote),
    TOUCHPAD("Touchpad", Icons.Filled.TouchApp),
    APPS("Apps", Icons.Filled.Apps),
    CHANNELS("Channels", Icons.Filled.LiveTv),
}

@Composable
fun AppRoot() {
    val state by TvManager.state.collectAsState()
    val settings by TvManager.settings.collectAsState()
    var showConnect by rememberSaveable { mutableStateOf(TvManager.savedTvs().isEmpty()) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showAutomation by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.conn) {
        if (state.conn == ConnState.CONNECTED) showConnect = false
    }

    CompositionLocalProvider(LocalHaptics provides settings.haptics) {
        when {
            showConnect -> {
                val canGoBack = TvManager.savedTvs().isNotEmpty()
                if (canGoBack) BackHandler { showConnect = false }
                ConnectScreen(onBack = if (canGoBack) ({ showConnect = false }) else null)
            }
            showSettings -> {
                BackHandler { showSettings = false }
                SettingsScreen(
                    onBack = { showSettings = false },
                    onAddTv = {
                        showSettings = false
                        showConnect = true
                    },
                )
            }
            showAutomation -> {
                BackHandler { showAutomation = false }
                AutomationScreen(onBack = { showAutomation = false })
            }
            else -> MainScaffold(
                state = state,
                onDevices = { showConnect = true },
                onSettings = { showSettings = true },
                onAutomation = { showAutomation = true },
            )
        }

        if (state.conn == ConnState.PAIRING) {
            AlertDialog(
                onDismissRequest = {},
                confirmButton = {
                    TextButton(onClick = { TvManager.disconnect() }) { Text("Cancel") }
                },
                icon = { CircularProgressIndicator(color = Lg.Accent) },
                title = { Text("Check your TV") },
                text = { Text("A message is showing on the TV. Use the TV remote to choose Allow / Accept. This is needed only once.") },
                containerColor = Lg.Surface,
            )
        }
    }
}

@Composable
private fun MainScaffold(state: TvState, onDevices: () -> Unit, onSettings: () -> Unit, onAutomation: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.REMOTE) }
    var showKeyboard by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        TvManager.events.collect { snackbar.showSnackbar(it) }
    }

    Scaffold(
        containerColor = Lg.Bg,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopBar(
                state = state,
                onKeyboard = { showKeyboard = true },
                onDevices = onDevices,
                onSettings = onSettings,
                onAutomation = onAutomation,
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Lg.Surface) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(t.icon, null) },
                        label = { Text(t.title) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Lg.Text,
                            selectedTextColor = Lg.Text,
                            indicatorColor = Lg.Red,
                            unselectedIconColor = Lg.Dim,
                            unselectedTextColor = Lg.Dim,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                Tab.REMOTE -> RemoteScreen()
                Tab.TOUCHPAD -> TouchpadScreen()
                Tab.APPS -> AppsScreen()
                Tab.CHANNELS -> ChannelsScreen()
            }
        }
    }

    if (showKeyboard) KeyboardSheet(onDismiss = { showKeyboard = false })
}

@Composable
private fun TopBar(state: TvState, onKeyboard: () -> Unit, onDevices: () -> Unit, onSettings: () -> Unit, onAutomation: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val dotColor = when (state.conn) {
        ConnState.CONNECTED -> Lg.Green
        ConnState.CONNECTING, ConnState.PAIRING -> Lg.Amber
        ConnState.FAILED -> Lg.Accent
        ConnState.IDLE -> Lg.Faint
    }
    val currentApp = state.apps.firstOrNull { it.id == state.foregroundAppId }?.title
    val subtitle = when (state.conn) {
        ConnState.CONNECTED -> (currentApp?.let { "Watching $it" } ?: "Connected") +
            (state.latencyMs?.let { "  ·  $it ms" } ?: "")
        ConnState.CONNECTING -> "Connecting…"
        ConnState.PAIRING -> "Waiting for Allow on the TV"
        ConnState.FAILED, ConnState.IDLE -> (state.message ?: "Not connected") + " · tap to retry"
    }

    Row(
        Modifier
            .fillMaxWidth()
            .background(Lg.Bg)
            .padding(start = 18.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .clickable(enabled = !state.connected) { TvManager.reconnect() },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).background(dotColor, CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(
                    state.tvName ?: "LG TV",
                    color = Lg.Text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(subtitle, color = Lg.Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onKeyboard) { Icon(Icons.Filled.Keyboard, "Keyboard", tint = Lg.Text) }
        IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, "Settings", tint = Lg.Text) }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More", tint = Lg.Text) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Scenes & schedules") }, onClick = {
                    menu = false
                    onAutomation()
                })
                DropdownMenuItem(text = { Text("Switch TV on") }, onClick = {
                    menu = false
                    TvManager.powerOn()
                })
                DropdownMenuItem(text = { Text("Turn screen off (sound only)") }, onClick = {
                    menu = false
                    TvManager.screenOff()
                })
                DropdownMenuItem(text = { Text("Turn screen back on") }, onClick = {
                    menu = false
                    TvManager.screenOn()
                })
                DropdownMenuItem(text = { Text("Reconnect") }, onClick = {
                    menu = false
                    TvManager.reconnect()
                })
                DropdownMenuItem(text = { Text("Change TV") }, onClick = {
                    menu = false
                    onDevices()
                })
            }
        }
    }
}
