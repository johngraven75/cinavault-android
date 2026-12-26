package com.cinavault.android.cast.dlna

import android.content.Context
import android.net.wifi.WifiManager
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * DLNA/UPnP MediaRenderer discovery over SSDP.
 *
 * Sends M-SEARCH to the SSDP multicast group (239.255.255.250:1900), collects
 * responses for [DlnaProtocol.MEDIA_RENDERER_DEVICE], fetches each
 * renderer's device description, and returns the renderers that expose an
 * AVTransport service. A [WifiManager.MulticastLock] is held only for the
 * duration of the scan — the manifest already requests
 * `CHANGE_WIFI_MULTICAST_STATE` for exactly this (review F15).
 *
 * All network I/O runs on [Dispatchers.IO]; callers invoke from a coroutine
 * scope and never from composition.
 */
class DlnaDiscovery(private val context: Context) {

    /**
     * Discover renderers on the local network.
     *
     * @param timeoutMillis total time to listen for responses; three
     * M-SEARCH bursts are sent inside that window.
     */
    suspend fun discover(timeoutMillis: Long = 4000): List<DlnaProtocol.DlnaDevice> =
        withContext(Dispatchers.IO) {
            val wifiManager = context.applicationContext
                .getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val multicastLock = wifiManager
                ?.createMulticastLock("CinaVaultDlna")
                ?.apply { setReferenceCounted(false) }
            multicastLock?.acquire()
            try {
                discoverLocked(timeoutMillis)
            } finally {
                runCatching { multicastLock?.release() }
            }
        }

    private fun discoverLocked(timeoutMillis: Long): List<DlnaProtocol.DlnaDevice> {
        val request = DlnaProtocol.ssdpSearchRequest().toByteArray(Charsets.UTF_8)
        val group = InetAddress.getByName(DlnaProtocol.MULTICAST_ADDRESS)
        val found = LinkedHashMap<String, DlnaProtocol.DlnaDevice>()
        DatagramSocket().use { socket ->
            socket.soTimeout = 500
            socket.reuseAddress = true
            val deadline = System.currentTimeMillis() + timeoutMillis
            var burstsSent = 0
            var nextBurstAt = 0L
            val buffer = ByteArray(8192)
            while (System.currentTimeMillis() < deadline) {
                val now = System.currentTimeMillis()
                if (burstsSent < 3 && now >= nextBurstAt) {
                    socket.send(
                        DatagramPacket(request, request.size, group, DlnaProtocol.MULTICAST_PORT),
                    )
                    burstsSent++
                    nextBurstAt = now + 1000
                }
                val packet = DatagramPacket(buffer, buffer.size)
                packet.length = buffer.size
                runCatching { socket.receive(packet) }.onFailure { continue }
                val raw = String(packet.data, 0, packet.length, Charsets.UTF_8)
                val headers = DlnaProtocol.parseSsdpHeaders(raw)
                val location = headers["location"] ?: continue
                val usn = headers["usn"] ?: location
                if (found.containsKey(usn)) continue
                val device = runCatching {
                    val description = LanHttp.get(location, timeoutMillis = 3000)
                    DlnaProtocol.parseDeviceDescription(usn, location, description)
                }.getOrNull() ?: continue
                found[usn] = device
            }
        }
        return found.values.sortedBy { it.friendlyName.lowercase() }
    }
}
