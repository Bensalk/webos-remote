package com.bensalk.lgremote.tv

enum class ConnState { IDLE, CONNECTING, PAIRING, CONNECTED, FAILED }

data class TvApp(val id: String, val title: String, val icon: String?)

data class TvInput(
    val id: String,
    val label: String,
    val appId: String?,
    val connected: Boolean,
    val icon: String?,
)

data class TvChannel(val id: String, val number: String, val name: String)

data class TvState(
    val conn: ConnState = ConnState.IDLE,
    val host: String? = null,
    val tvName: String? = null,
    val message: String? = null,
    val volume: Int? = null,
    val muted: Boolean = false,
    val foregroundAppId: String? = null,
    val apps: List<TvApp> = emptyList(),
    val inputs: List<TvInput> = emptyList(),
    val channels: List<TvChannel> = emptyList(),
    val channelsLoaded: Boolean = false,
    val channelsError: String? = null,
    val currentChannelId: String? = null,
    /** Set to the host when we just finished connecting for the first time, so the UI can prompt for a name. */
    val promptNameForHost: String? = null,
    /** Device info fetched after connecting. */
    val deviceModel: String? = null,
    val deviceWebOs: String? = null,
    val deviceSerial: String? = null,
    val deviceBoardType: String? = null,
    /** Current active sound output (e.g. "tv_speaker", "bluetooth_soundbar"). */
    val soundOutput: String? = null,
    /** Minutes remaining on the sleep timer, or null if none set. */
    val sleepTimerMinutes: Int? = null,
    /** Round-trip latency to the TV in milliseconds, updated periodically. */
    val latencyMs: Int? = null,
) {
    val connected: Boolean get() = conn == ConnState.CONNECTED
}

/** [uuid] is the TV's permanent ID from the network search; it stays the same when the TV's address changes. */
data class FoundTv(val host: String, val name: String, val uuid: String? = null)

/** The TV answered, but refused or could not do what was asked. */
class TvCommandException(message: String) : Exception(message)
