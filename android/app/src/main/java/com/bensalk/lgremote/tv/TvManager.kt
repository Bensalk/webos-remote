package com.bensalk.lgremote.tv

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import com.bensalk.lgremote.R
import com.bensalk.lgremote.data.AutomationStore
import com.bensalk.lgremote.data.Prefs
import com.bensalk.lgremote.data.Scene
import com.bensalk.lgremote.data.SavedTv
import com.bensalk.lgremote.data.UiSettings
import com.bensalk.lgremote.extras.RemoteNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/** Holds the connection to the current TV and offers every remote command. */
object TvManager {

    private lateinit var appContext: Context
    lateinit var prefs: Prefs
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val connectMutex = Mutex()

    private val _state = MutableStateFlow(TvState())
    val state: StateFlow<TvState> = _state

    private val _settings = MutableStateFlow(UiSettings())
    val settings: StateFlow<UiSettings> = _settings

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Short messages to show the user ("Can't reach the TV" etc.). */
    val events: SharedFlow<String> = _events

    @Volatile private var conn: TvConnection? = null
    @Volatile private var initialized = false
    /** Action queued from an app shortcut, executed once after the next successful connection. */
    @Volatile var pendingShortcutAction: String? = null
    private var sleepTimerJob: Job? = null

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            appContext = context.applicationContext
            prefs = Prefs(appContext)
            _settings.value = prefs.settings()
            prefs.currentTv()?.let { tv -> _state.value = TvState(host = tv.host, tvName = tv.name) }
            initialized = true
        }
        registerShortcuts()
    }

    fun registerShortcuts() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return
        val sm = appContext.getSystemService(ShortcutManager::class.java) ?: return
        val launchIntent = appContext.packageManager
            .getLaunchIntentForPackage(appContext.packageName) ?: return

        fun shortcut(id: String, label: String, icon: Int, action: String): ShortcutInfo {
            val intent = Intent(launchIntent).apply {
                this.action = action
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            return ShortcutInfo.Builder(appContext, id)
                .setShortLabel(label)
                .setIcon(Icon.createWithResource(appContext, icon))
                .setIntent(intent)
                .build()
        }
        try {
            val sceneShortcuts = automation.scenes().take(2).map { sceneShortcut(it) }
            sm.dynamicShortcuts = sceneShortcuts + listOf(
                shortcut("mute_tv", "Mute TV", android.R.drawable.ic_lock_silent_mode,
                    "com.bensalk.lgremote.action.MUTE"),
                shortcut("sleep_30", "Sleep in 30 min", android.R.drawable.ic_lock_power_off,
                    "com.bensalk.lgremote.action.SLEEP_30"),
            )
        } catch (ignored: Exception) { }
    }

    /** A shortcut that runs [scene] without opening the app. */
    fun sceneShortcut(scene: Scene): ShortcutInfo {
        val intent = Intent(appContext, com.bensalk.lgremote.extras.SceneActivity::class.java)
            .setAction("com.bensalk.lgremote.action.SCENE")
            .putExtra(com.bensalk.lgremote.extras.SceneActivity.EXTRA_SCENE, scene.id)
        return ShortcutInfo.Builder(appContext, "scene_${scene.id}")
            .setShortLabel(scene.name.take(24))
            .setIcon(Icon.createWithResource(appContext, R.drawable.ic_play))
            .setIntent(intent)
            .build()
    }

    /** Asks the launcher to put a shortcut for [scene] on the home screen. */
    fun pinScene(scene: Scene) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            say("Your phone's Android version can't add shortcuts. Long-press the app icon instead.")
            return
        }
        val sm = appContext.getSystemService(ShortcutManager::class.java) ?: return
        if (!sm.isRequestPinShortcutSupported) {
            say("Your home screen doesn't allow adding shortcuts")
            return
        }
        sm.requestPinShortcut(sceneShortcut(scene), null)
    }

    /** Runs a scene outside the app (home-screen shortcut) and reports the result. */
    fun runSceneInBackground(scene: Scene, report: (Boolean) -> Unit) {
        scope.launch { report(runScene(scene)) }
    }

    // ---------------------------------------------------------------- calls

    /** Phone started ringing or a call began: mute the TV and pause, if the TV is on. */
    suspend fun callStarted() {
        val host = prefs.currentHost ?: return
        if (conn?.isOpen != true && !connectNow(host, null)) return
        delay(300)
        if (_state.value.muted) return // already muted by the user: leave it alone
        if (exec { c -> c.request("audio/setMute", JSONObject().put("mute", true)) }) {
            _state.update { it.copy(muted = true) }
            prefs.quietedForCall = true
            exec { c -> if (!c.button("PAUSE")) fallback(c, "PAUSE") }
        }
    }

    /** Call ended: bring the sound back and resume, only if we were the ones who muted. */
    suspend fun callEnded() {
        if (!prefs.quietedForCall) return
        prefs.quietedForCall = false
        val host = prefs.currentHost ?: return
        if (conn?.isOpen != true && !connectNow(host, null)) return
        exec { c -> c.request("audio/setMute", JSONObject().put("mute", false)) }
        _state.update { it.copy(muted = false) }
        exec { c -> if (!c.button("PLAY")) fallback(c, "PLAY") }
    }

    fun savedTvs(): List<SavedTv> = prefs.tvs()

    private fun say(message: String) {
        _events.tryEmit(message)
    }

    // ---------------------------------------------------------------- connection

    fun connect(host: String, name: String? = null) {
        scope.launch { connectNow(host.trim(), name) }
    }

    /** Reconnect to the last TV if we're not connected (used when the app comes back). */
    fun autoConnect() {
        val s = _state.value
        if (s.conn == ConnState.CONNECTING || s.conn == ConnState.PAIRING) return
        if (conn?.isOpen == true) return
        val host = prefs.currentHost ?: return
        connect(host)
    }

    fun reconnect() {
        val host = prefs.currentHost ?: return
        scope.launch {
            connectMutex.withLock {
                conn?.close()
                conn = null
            }
            connectNow(host, null)
        }
    }

    private suspend fun connectNow(host: String, name: String?): Boolean = connectMutex.withLock {
        if (tryConnect(host, name)) return@withLock true
        // The router may have given the TV a new address. Look for it on the Wi-Fi.
        val newHost = findMovedTv(host) ?: return@withLock false
        prefs.moveTv(host, newHost)
        tryConnect(newHost, name)
    }

    /** Searches the Wi-Fi for a saved TV that answers at a different address. Returns that address. */
    private suspend fun findMovedTv(oldHost: String): String? {
        val saved = prefs.tv(oldHost) ?: return null
        if (saved.clientKey == null) return null // never paired: nothing to move
        val found = try { TvDiscovery.discover(appContext) } catch (ignored: Exception) { emptyList() }
        val otherSaved = prefs.tvs().map { it.host }.toSet() - oldHost
        val match = if (saved.uuid != null) {
            found.firstOrNull { it.uuid == saved.uuid }
        } else {
            // TVs saved before IDs were recorded: only safe when there's no doubt which TV it is.
            found.filter { it.host !in otherSaved }.singleOrNull()?.takeIf { prefs.tvs().size == 1 }
        }
        return match?.host?.takeIf { it != oldHost }
    }

    /** Records the TV's permanent ID the first time we're connected to it. */
    private suspend fun rememberTvId(host: String) {
        val saved = prefs.tv(host) ?: return
        if (saved.uuid != null) return
        val found = try { TvDiscovery.discover(appContext) } catch (ignored: Exception) { return }
        val uuid = found.firstOrNull { it.host == host }?.uuid ?: return
        prefs.tv(host)?.let { prefs.saveTv(it.copy(uuid = uuid)) }
    }

    private suspend fun tryConnect(host: String, name: String?): Boolean {
        conn?.let { if (it.isOpen && it.host == host) return true }
        conn?.close()
        conn = null

        val saved = prefs.tv(host)
        val displayName = name ?: saved?.name ?: "LG TV"
        prefs.currentHost = host
        _state.value = TvState(conn = ConnState.CONNECTING, host = host, tvName = displayName)

        val connection = TvConnection(Http.socketClient, host)
        return try {
            val key = connection.connect(saved?.clientKey) {
                _state.update { it.copy(conn = ConnState.PAIRING) }
            }
            connection.onClosed = { onDropped(connection) }
            conn = connection
            val isNew = saved?.clientKey == null  // first time pairing this TV
            prefs.saveTv(SavedTv(host, displayName, key, saved?.macs ?: emptyList(), saved?.uuid))
            _state.update {
                it.copy(
                    conn = ConnState.CONNECTED,
                    message = null,
                    promptNameForHost = if (isNew) host else null,
                )
            }
            scope.launch { afterConnect(connection) }
            scope.launch { rememberTvId(host) }
            true
        } catch (e: Exception) {
            connection.close()
            _state.update { it.copy(conn = ConnState.FAILED, message = friendly(e)) }
            false
        }
    }

    private fun onDropped(connection: TvConnection) {
        if (conn !== connection) return
        conn = null
        _state.update { it.copy(conn = ConnState.IDLE, message = "Disconnected from the TV") }
    }

    fun disconnect() {
        scope.launch {
            connectMutex.withLock {
                conn?.close()
                conn = null
            }
            _state.update { it.copy(conn = ConnState.IDLE, message = null) }
        }
    }

    fun renameTv(host: String, newName: String) {
        prefs.tv(host)?.let { prefs.saveTv(it.copy(name = newName.trim().ifBlank { it.name })) }
        if (_state.value.host == host) _state.update { it.copy(tvName = newName.trim().ifBlank { it.tvName }) }
        _state.update { it.copy(promptNameForHost = null) }
    }

    fun dismissNamePrompt() {
        _state.update { it.copy(promptNameForHost = null) }
    }

    fun forget(host: String) {
        if (_state.value.host == host) disconnect()
        prefs.removeTv(host)
        if (prefs.currentHost == null) _state.value = TvState()
    }

    private suspend fun afterConnect(c: TvConnection) {
        // Device info: model, webOS version, serial number.
        try {
            val info = c.request("system/getSystemInfo")
            val model = info.optString("modelName").ifBlank { null }
            val webOs = info.optString("sdkVersion").ifBlank {
                info.optString("firmwareVersion").ifBlank { null }
            }
            val board = info.optString("boardType").ifBlank { null }
            _state.update { it.copy(deviceModel = model, deviceWebOs = webOs, deviceBoardType = board) }
        } catch (ignored: Exception) { }
        try {
            val prop = c.request("com.webos.service.tv.systemproperty/getSystemInfo")
            val serial = prop.optString("serialNumber").ifBlank { null }
            if (serial != null) _state.update { it.copy(deviceSerial = serial) }
        } catch (ignored: Exception) { }
        try {
            val so = c.request("audio/getSoundOutput")
            val output = so.optString("soundOutput").ifBlank { null }
            if (output != null) _state.update { it.copy(soundOutput = output) }
        } catch (ignored: Exception) { }

        // Learn the TV's network address so the phone can switch it on later.
        try {
            val info = c.request("com.webos.service.connectionmanager/getinfo")
            val macs = listOf("wiredInfo", "wifiInfo").mapNotNull { key ->
                info.optJSONObject(key)?.optString("macAddress")?.takeIf { WakeOnLan.parseMac(it) != null }
            }
            if (macs.isNotEmpty()) prefs.tv(c.host)?.let { prefs.saveTv(it.copy(macs = macs)) }
        } catch (ignored: Exception) {
        }

        c.subscribe("audio/getVolume") { p ->
            val status = p.optJSONObject("volumeStatus") ?: p
            val volume = status.optInt("volume", -1)
            val muted = when {
                status.has("muteStatus") -> status.optBoolean("muteStatus")
                status.has("mute") -> status.optBoolean("mute")
                else -> null
            }
            _state.update { s -> s.copy(volume = if (volume >= 0) volume else s.volume, muted = muted ?: s.muted) }
        }
        c.subscribe("audio/getStatus") { p ->
            if (p.has("mute")) _state.update { it.copy(muted = p.optBoolean("mute")) }
        }
        c.subscribe("com.webos.applicationManager/getForegroundAppInfo") { p ->
            val id = p.optString("appId")
            _state.update { it.copy(foregroundAppId = id.ifBlank { null }) }
        }
        loadApps(c)
        loadInputs(c)
        try {
            c.ensurePointer()
        } catch (ignored: Exception) {
        }
        refreshNotification()

        // Execute any action queued from an app shortcut.
        pendingShortcutAction?.let { action ->
            pendingShortcutAction = null
            when (action) {
                "com.bensalk.lgremote.action.MUTE" -> {
                    val mute = !_state.value.muted
                    c.request("audio/setMute", JSONObject().put("mute", mute))
                    _state.update { it.copy(muted = mute) }
                }
                "com.bensalk.lgremote.action.SLEEP_30" -> setSleepTimer(30)
            }
        }

        // Latency ping loop — measure RTT every 10 s while connected.
        scope.launch {
            while (isActive && _state.value.connected) {
                try {
                    val t0 = System.currentTimeMillis()
                    c.request("system/getServiceList")
                    val ms = (System.currentTimeMillis() - t0).toInt()
                    _state.update { it.copy(latencyMs = ms) }
                } catch (ignored: Exception) { }
                delay(10_000)
            }
        }

        // Night auto-dim — if it's between 9 PM and 6 AM, quietly lower the backlight.
        try {
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            if (hour >= 21 || hour < 6) {
                c.request("com.webos.settingsservice/setSystemSettings",
                    JSONObject().put("category", "picture")
                        .put("settings", JSONObject().put("backlight", "40")))
                say("Night mode: backlight lowered to 40")
            }
        } catch (ignored: Exception) { }
    }

    /** Open a URL in the TV's web browser. */
    fun openUrl(url: String) = cmd { c ->
        val target = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        c.request("system.launcher/launch",
            JSONObject().put("id", "com.webos.app.browser").put("params", JSONObject().put("target", target)))
    }

    /**
     * Opens a link shared from another app. YouTube links open in the TV's YouTube app,
     * everything else in the TV's browser. Connects first if needed. Returns false if the TV
     * could not be reached.
     */
    suspend fun openShared(link: String): Boolean {
        val host = prefs.currentHost ?: return false
        if (conn?.isOpen != true && !connectNow(host, null)) return false
        val ytId = youTubeId(link)
        return exec { c ->
            if (ytId != null) {
                c.request("system.launcher/launch", JSONObject()
                    .put("id", "youtube.leanback.v4")
                    .put("params", JSONObject().put("contentTarget", "https://www.youtube.com/tv?v=$ytId")))
            } else {
                val target = if (link.startsWith("http://") || link.startsWith("https://")) link else "https://$link"
                c.request("system.launcher/launch",
                    JSONObject().put("id", "com.webos.app.browser").put("params", JSONObject().put("target", target)))
            }
        }
    }

    private fun youTubeId(link: String): String? {
        val patterns = listOf(
            Regex("""youtu\.be/([A-Za-z0-9_-]{11})"""),
            Regex("""[?&]v=([A-Za-z0-9_-]{11})"""),
            Regex("""youtube\.com/(?:shorts|live|embed)/([A-Za-z0-9_-]{11})"""),
        )
        return patterns.firstNotNullOfOrNull { it.find(link)?.groupValues?.get(1) }
    }

    // ---------------------------------------------------------------- scenes

    val automation: AutomationStore get() = AutomationStore(appContext)

    /** Runs a scene from the app and reports the result. */
    fun playScene(scene: Scene) {
        scope.launch {
            say("Running \"${scene.name}\"…")
            say(if (runScene(scene)) "\"${scene.name}\" done" else "\"${scene.name}\" couldn't finish. Is the TV on?")
        }
    }

    /** Runs every step of [scene] in order. Wakes the TV first if the scene starts with "Turn TV on". */
    suspend fun runScene(scene: Scene): Boolean {
        val tv = prefs.currentTv() ?: return false
        if (conn?.isOpen != true) {
            var ok = connectNow(tv.host, null)
            if (!ok && scene.steps.any { it.type == "power_on" } && tv.macs.isNotEmpty()) {
                WakeOnLan.wake(tv.macs, tv.host)
                for (i in 0 until 10) {
                    delay(2_500)
                    if (connectNow(tv.host, null)) { ok = true; break }
                }
                if (ok) delay(3_000) // let the TV finish starting up
            }
            if (!ok) return false
        }
        var allOk = true
        for (step in scene.steps) {
            if (step.type == "power_on") continue
            val ok = exec { c -> runStep(c, step.type, step.value) }
            if (!ok) allOk = false
            delay(1_200)
        }
        return allOk
    }

    private suspend fun runStep(c: TvConnection, type: String, value: String) {
        when (type) {
            "app" -> c.request("system.launcher/launch", JSONObject().put("id", value))
            "input" -> try {
                c.request("tv/switchInput", JSONObject().put("inputId", value))
            } catch (e: TvCommandException) {
                val app = _state.value.inputs.firstOrNull { it.id == value }?.appId ?: throw e
                c.request("system.launcher/launch", JSONObject().put("id", app))
            }
            "picture" -> c.request(
                "com.webos.settingsservice/setSystemSettings",
                JSONObject().put("category", "picture").put("settings", JSONObject().put("pictureMode", value)),
            )
            "volume" -> c.request("audio/setVolume", JSONObject().put("volume", value.toIntOrNull() ?: 10))
            "sound" -> c.request("audio/setSoundOutput", JSONObject().put("output", value))
            "mute" -> c.request("audio/setMute", JSONObject().put("mute", true))
            "unmute" -> c.request("audio/setMute", JSONObject().put("mute", false))
        }
    }

    /** Scheduled "turn off": connects if needed, then turns the TV off. Does nothing if it's already off. */
    suspend fun scheduledPowerOff() {
        val host = prefs.currentHost ?: return
        if (conn?.isOpen == true || connectNow(host, null)) exec { c -> c.request("system/turnOff") }
    }

    /** Scheduled "turn on": sends the wake-up signal. */
    suspend fun scheduledPowerOn() {
        val tv = prefs.currentTv() ?: return
        if (tv.macs.isNotEmpty()) WakeOnLan.wake(tv.macs, tv.host)
    }

    // ---------------------------------------------------------------- lists

    fun refreshApps() {
        scope.launch { conn?.let { loadApps(it) } }
    }

    fun refreshInputs() {
        scope.launch { conn?.let { loadInputs(it) } }
    }

    private suspend fun loadApps(c: TvConnection) {
        try {
            val array = c.request("com.webos.applicationManager/listLaunchPoints")
                .optJSONArray("launchPoints") ?: JSONArray()
            val apps = (0 until array.length()).mapNotNull { array.optJSONObject(it) }.map { o ->
                TvApp(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    icon = o.optString("largeIcon").ifBlank { o.optString("icon") }.ifBlank { null },
                )
            }.filter { it.id.isNotBlank() && it.title.isNotBlank() }
            _state.update { it.copy(apps = apps) }
        } catch (ignored: Exception) {
        }
    }

    private suspend fun loadInputs(c: TvConnection) {
        try {
            val array = c.request("tv/getExternalInputList").optJSONArray("devices") ?: JSONArray()
            val inputs = (0 until array.length()).mapNotNull { array.optJSONObject(it) }.map { o ->
                TvInput(
                    id = o.optString("id"),
                    label = o.optString("label").ifBlank { o.optString("id") },
                    appId = o.optString("appId").ifBlank { null },
                    connected = o.optBoolean("connected", false),
                    icon = o.optString("icon").ifBlank { null },
                )
            }.filter { it.id.isNotBlank() }
            _state.update { it.copy(inputs = inputs) }
        } catch (ignored: Exception) {
        }
    }

    fun loadChannels() = cmd { c ->
        try {
            val array = c.request("tv/getChannelList", timeoutMs = 15_000)
                .optJSONArray("channelList") ?: JSONArray()
            val channels = (0 until array.length()).mapNotNull { array.optJSONObject(it) }.map { o ->
                TvChannel(
                    id = o.optString("channelId"),
                    number = o.optString("channelNumber"),
                    name = o.optString("channelName"),
                )
            }.filter { it.id.isNotBlank() }
            val current = try {
                c.request("tv/getCurrentChannel").optString("channelId").ifBlank { null }
            } catch (ignored: Exception) {
                null
            }
            _state.update {
                it.copy(channels = channels, channelsLoaded = true, channelsError = null, currentChannelId = current)
            }
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    channelsLoaded = true,
                    channelsError = "No TV channels found. Channels need an aerial or cable connected to the TV.",
                )
            }
        }
    }

    // ---------------------------------------------------------------- command plumbing

    private fun cmd(action: suspend (TvConnection) -> Unit) {
        scope.launch { exec(action) }
    }

    private suspend fun exec(action: suspend (TvConnection) -> Unit): Boolean {
        var c = conn?.takeIf { it.isOpen }
        if (c == null) {
            val host = prefs.currentHost
            if (host == null) {
                say("Choose your TV first")
                return false
            }
            if (!connectNow(host, null)) {
                _state.value.message?.let { say(it) }
                return false
            }
            c = conn ?: return false
        }
        return try {
            action(c)
            true
        } catch (e: Exception) {
            say(friendly(e))
            false
        }
    }

    private fun friendly(e: Throwable): String = when (e) {
        is TvCommandException -> e.message ?: "The TV refused that"
        is TimeoutCancellationException -> "The TV didn't answer in time"
        is IOException -> "Can't reach the TV. Check it's on and on the same Wi-Fi as this phone."
        else -> e.message ?: "Something went wrong"
    }

    // ---------------------------------------------------------------- remote keys

    /** A Magic Remote button, e.g. "UP", "ENTER", "BACK", "HOME", "1". */
    fun button(name: String) = cmd { c ->
        if (!c.button(name)) fallback(c, name)
    }

    private suspend fun fallback(c: TvConnection, name: String) {
        when (name) {
            "VOLUMEUP" -> c.request("audio/volumeUp")
            "VOLUMEDOWN" -> c.request("audio/volumeDown")
            "CHANNELUP" -> c.request("tv/channelUp")
            "CHANNELDOWN" -> c.request("tv/channelDown")
            "PLAY" -> c.request("media.controls/play")
            "PAUSE" -> c.request("media.controls/pause")
            "STOP" -> c.request("media.controls/stop")
            "REWIND" -> c.request("media.controls/rewind")
            "FASTFORWARD" -> c.request("media.controls/fastForward")
            "ENTER" -> c.request("com.webos.service.ime/sendEnterKey")
            else -> throw TvCommandException("That button isn't available right now")
        }
    }

    fun volumeUp() = cmd { c -> c.request("audio/volumeUp") }
    fun volumeDown() = cmd { c -> c.request("audio/volumeDown") }
    fun toggleMute() = cmd { c ->
        val mute = !_state.value.muted
        c.request("audio/setMute", JSONObject().put("mute", mute))
        _state.update { it.copy(muted = mute) }
    }

    fun channelUp() = cmd { c -> c.request("tv/channelUp") }
    fun channelDown() = cmd { c -> c.request("tv/channelDown") }

    fun play() = button("PLAY")
    fun pause() = button("PAUSE")

    fun launch(appId: String) = cmd { c ->
        c.request("system.launcher/launch", JSONObject().put("id", appId))
        prefs.addRecentApp(appId)
    }

    /**
     * Opens an app from the bottom app keys. If the TV is off, switches it on first, waits for it
     * to start, then opens the app. [keyword] finds the app by name on the TV; [fallbackId] is
     * used when the TV's app list isn't loaded.
     */
    fun launchAppKey(keyword: String, fallbackId: String) {
        scope.launch {
            val tv = prefs.currentTv()
            if (tv == null) {
                say("Choose your TV first")
                return@launch
            }
            var woke = false
            if (conn?.isOpen != true && !connectNow(tv.host, null)) {
                if (tv.macs.isEmpty()) {
                    say("Connect once while the TV is on, then the phone can switch it on.")
                    return@launch
                }
                WakeOnLan.wake(tv.macs, tv.host)
                say("Switching the TV on…")
                var ok = false
                for (i in 0 until 10) {
                    delay(2_500)
                    if (connectNow(tv.host, null)) { ok = true; break }
                }
                if (!ok) {
                    say("The TV didn't wake up. Turn on \"Mobile TV On\" in the TV's settings.")
                    return@launch
                }
                woke = true
                delay(4_000) // let the TV finish starting up
            }
            val id = _state.value.apps
                .firstOrNull { it.title.contains(keyword, ignoreCase = true) }?.id ?: fallbackId
            val ok = exec { c ->
                c.request("system.launcher/launch", JSONObject().put("id", id))
                prefs.addRecentApp(id)
            }
            if (!ok && woke) {
                delay(3_000)
                exec { c -> c.request("system.launcher/launch", JSONObject().put("id", id)) }
            }
        }
    }

    fun switchInput(input: TvInput) = cmd { c ->
        try {
            c.request("tv/switchInput", JSONObject().put("inputId", input.id))
        } catch (e: TvCommandException) {
            val app = input.appId ?: throw e
            c.request("system.launcher/launch", JSONObject().put("id", app))
        }
    }

    fun openChannel(channel: TvChannel) = cmd { c ->
        c.request("tv/openChannel", JSONObject().put("channelId", channel.id))
        _state.update { it.copy(currentChannelId = channel.id) }
    }

    // ---------------------------------------------------------------- power

    fun powerToggle() {
        if (conn?.isOpen == true) powerOff() else powerOn()
    }

    fun powerOff() = cmd { c -> c.request("system/turnOff") }

    fun powerOn() {
        scope.launch {
            val tv = prefs.currentTv()
            if (tv == null) {
                say("Choose your TV first")
                return@launch
            }
            if (tv.macs.isEmpty()) {
                say("Connect once while the TV is on, then the phone can switch it on.")
                return@launch
            }
            WakeOnLan.wake(tv.macs, tv.host)
            say("Switching the TV on…")
            repeat(8) {
                delay(2_500)
                if (connectNow(tv.host, null)) return@launch
            }
            say("The TV didn't wake up. Turn on \"Mobile TV On\" in the TV's settings.")
        }
    }

    fun screenOff() = cmd { c ->
        try {
            c.request("com.webos.service.tvpower/power/turnOffScreen")
        } catch (ignored: Exception) {
            c.request("com.webos.service.tv.power/turnOffScreen", JSONObject().put("standbyMode", "active"))
        }
        say("Screen off. Press any button to turn it back on.")
    }

    fun screenOn() = cmd { c ->
        try {
            c.request("com.webos.service.tvpower/power/turnOnScreen")
        } catch (ignored: Exception) {
            c.request("com.webos.service.tv.power/turnOnScreen", JSONObject().put("standbyMode", "active"))
        }
    }

    // ---------------------------------------------------------------- keyboard

    fun insertText(text: String) {
        if (text.isEmpty()) return
        cmd { c -> c.request("com.webos.service.ime/insertText", JSONObject().put("text", text).put("replace", 0)) }
    }

    fun deleteChars(count: Int) {
        if (count <= 0) return
        cmd { c -> c.request("com.webos.service.ime/deleteCharacters", JSONObject().put("count", count)) }
    }

    fun sendEnter() = cmd { c ->
        try {
            c.request("com.webos.service.ime/sendEnterKey")
        } catch (ignored: Exception) {
            c.button("ENTER")
        }
    }

    // ---------------------------------------------------------------- pointer

    fun move(dx: Int, dy: Int) {
        if (dx == 0 && dy == 0) return
        pointerSend("type:move\ndx:$dx\ndy:$dy\ndown:0\n\n")
    }

    fun click() = pointerSend("type:click\n\n")

    fun scroll(dy: Int) {
        if (dy == 0) return
        pointerSend("type:scroll\ndx:0\ndy:$dy\n\n")
    }

    private fun pointerSend(text: String) {
        val c = conn
        if (c != null && c.pointerSend(text)) return
        cmd { live -> if (live.ensurePointer()) live.pointerSend(text) }
    }

    // ---------------------------------------------------------------- widget / notification

    /** Runs a command for the widget or notification, connecting first if needed. */
    suspend fun runQuick(command: String) {
        when (command) {
            "power" -> {
                if (conn?.isOpen == true || connectNow(prefs.currentHost ?: return, null)) {
                    exec { c -> c.request("system/turnOff") }
                } else {
                    powerOn()
                }
            }
            "volup" -> exec { c -> c.request("audio/volumeUp") }
            "voldown" -> exec { c -> c.request("audio/volumeDown") }
            "mute" -> exec { c ->
                val mute = !_state.value.muted
                c.request("audio/setMute", JSONObject().put("mute", mute))
                _state.update { it.copy(muted = mute) }
            }
            "chup" -> exec { c -> c.request("tv/channelUp") }
            "chdown" -> exec { c -> c.request("tv/channelDown") }
            "up" -> exec { c -> if (!c.button("UP")) fallback(c, "UP") }
            "down" -> exec { c -> if (!c.button("DOWN")) fallback(c, "DOWN") }
            "left" -> exec { c -> if (!c.button("LEFT")) fallback(c, "LEFT") }
            "right" -> exec { c -> if (!c.button("RIGHT")) fallback(c, "RIGHT") }
            "ok" -> exec { c -> if (!c.button("ENTER")) fallback(c, "ENTER") }
            "back" -> exec { c -> if (!c.button("BACK")) fallback(c, "BACK") }
            "home" -> exec { c -> if (!c.button("HOME")) fallback(c, "HOME") }
            "play" -> exec { c -> if (!c.button("PLAY")) fallback(c, "PLAY") }
            "pause" -> exec { c -> if (!c.button("PAUSE")) fallback(c, "PAUSE") }
        }
    }

    // ---------------------------------------------------------------- picture / audio

    /** Set picture mode: "vivid", "standard", "cinema", "sport", "game". */
    fun setPictureMode(mode: String) = cmd { c ->
        c.request(
            "com.webos.settingsservice/setSystemSettings",
            JSONObject().put("category", "picture").put("settings", JSONObject().put("pictureMode", mode)),
        )
    }

    /** Set backlight level 0–100. */
    fun setBacklight(level: Int) = cmd { c ->
        c.request(
            "com.webos.settingsservice/setSystemSettings",
            JSONObject().put("category", "picture").put("settings", JSONObject().put("backlight", level.toString())),
        )
    }

    /** Switch sound output: "tv_speaker", "bluetooth_soundbar", "optical", "external_arc". */
    fun setSoundOutput(output: String) = cmd { c ->
        c.request("audio/setSoundOutput", JSONObject().put("output", output))
        _state.update { it.copy(soundOutput = output) }
    }

    // ---------------------------------------------------------------- sleep timer

    /** Schedule the TV to turn off after [minutes]. Pass 0 to cancel. */
    fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        if (minutes <= 0) {
            _state.update { it.copy(sleepTimerMinutes = null) }
            return
        }
        _state.update { it.copy(sleepTimerMinutes = minutes) }
        sleepTimerJob = scope.launch {
            delay(minutes * 60_000L)
            exec { c -> c.request("system/turnOff") }
            _state.update { it.copy(sleepTimerMinutes = null) }
        }
        say("TV will turn off in $minutes min")
    }

    fun cancelSleepTimer() = setSleepTimer(0)

    // ---------------------------------------------------------------- favourite channels

    fun favouriteChannels(): Set<String> = prefs.favouriteChannels()

    fun toggleFavouriteChannel(id: String) = prefs.toggleFavouriteChannel(id)

    // ---------------------------------------------------------------- recent apps

    fun recentApps(): List<String> = prefs.recentApps()

    // ---------------------------------------------------------------- settings

    fun updateSettings(change: (UiSettings) -> UiSettings) {
        val next = change(_settings.value)
        _settings.value = next
        prefs.saveSettings(next)
        refreshNotification()
    }

    fun togglePin(appId: String) = updateSettings { s ->
        s.copy(pinnedApps = if (appId in s.pinnedApps) s.pinnedApps - appId else s.pinnedApps + appId)
    }

    fun refreshNotification() {
        if (!initialized) return
        if (_settings.value.notificationRemote) {
            RemoteNotification.show(appContext, _state.value.tvName ?: "LG TV")
        } else {
            RemoteNotification.hide(appContext)
        }
    }
}
