package com.bensalk.lgremote.tv

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URLDecoder

/** Finds LG webOS TVs on the Wi-Fi by asking "who's there?" (SSDP). */
object TvDiscovery {

    private const val SEARCH_TARGET = "urn:lge-com:service:webos-second-screen:1"

    suspend fun discover(context: Context, timeoutMs: Long = 3_500): List<FoundTv> =
        withContext(Dispatchers.IO) {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val lock = wifi.createMulticastLock("lgremote-discovery").apply {
                setReferenceCounted(false)
                acquire()
            }
            val found = LinkedHashMap<String, FoundTv>()
            val locations = HashMap<String, String>()
            try {
                DatagramSocket().use { socket ->
                    socket.soTimeout = 400
                    val query = (
                        "M-SEARCH * HTTP/1.1\r\n" +
                            "HOST: 239.255.255.250:1900\r\n" +
                            "MAN: \"ssdp:discover\"\r\n" +
                            "MX: 2\r\n" +
                            "ST: $SEARCH_TARGET\r\n\r\n"
                        ).toByteArray()
                    val group = InetAddress.getByName("239.255.255.250")
                    val deadline = System.currentTimeMillis() + timeoutMs
                    var lastSend = 0L
                    val buffer = ByteArray(2048)
                    while (System.currentTimeMillis() < deadline) {
                        if (System.currentTimeMillis() - lastSend > 1_200) {
                            try {
                                socket.send(DatagramPacket(query, query.size, group, 1900))
                            } catch (ignored: Exception) {
                            }
                            lastSend = System.currentTimeMillis()
                        }
                        val packet = DatagramPacket(buffer, buffer.size)
                        try {
                            socket.receive(packet)
                        } catch (ignored: SocketTimeoutException) {
                            continue
                        }
                        val host = packet.address?.hostAddress ?: continue
                        val reply = String(packet.data, 0, packet.length)
                        if (!reply.contains("webos", ignoreCase = true) &&
                            !reply.contains("lge", ignoreCase = true)
                        ) {
                            continue
                        }
                        val headers = reply.split("\r\n").mapNotNull { line ->
                            val i = line.indexOf(':')
                            if (i <= 0) null else line.substring(0, i).trim().lowercase() to line.substring(i + 1).trim()
                        }.toMap()
                        val dlnaName = headers["dlnadevicename.lge.com"]?.let {
                            try {
                                URLDecoder.decode(it, "UTF-8")
                            } catch (ignored: Exception) {
                                it
                            }
                        }
                        headers["location"]?.let { locations[host] = it }
                        val uuid = headers["usn"]?.let { Regex("uuid:([^:]+)").find(it)?.groupValues?.get(1) }
                        val previous = found[host]
                        if (previous == null || dlnaName != null || (previous.uuid == null && uuid != null)) {
                            found[host] = FoundTv(
                                host,
                                dlnaName?.takeIf { it.isNotBlank() } ?: previous?.name ?: "LG TV",
                                uuid ?: previous?.uuid,
                            )
                        }
                    }
                }
            } catch (ignored: Exception) {
                // No Wi-Fi or blocked: return whatever was found.
            } finally {
                lock.release()
            }
            // Ask each TV for its friendly name if we only have the generic one.
            found.values.map { tv ->
                if (tv.name != "LG TV") return@map tv
                val name = locations[tv.host]?.let { friendlyName(it) }
                if (name != null) tv.copy(name = name) else tv
            }
        }

    private fun friendlyName(location: String): String? = try {
        Http.fetchClient.newCall(Request.Builder().url(location).build()).execute().use { response ->
            val body = response.body?.string() ?: ""
            Regex("<friendlyName>(.*?)</friendlyName>").find(body)?.groupValues?.get(1)?.trim()
                ?.takeIf { it.isNotBlank() }
        }
    } catch (ignored: Exception) {
        null
    }
}
