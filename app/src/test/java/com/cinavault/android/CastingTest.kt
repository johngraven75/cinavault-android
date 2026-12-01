package com.cinavault.android

import com.cinavault.android.cast.CastMedia
import com.cinavault.android.cast.dlna.DlnaProtocol
import com.cinavault.android.cast.dlna.LanHttp
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for casting: Chromecast MIME/auth helpers and the pure
 * DLNA/UPnP protocol layer (SSDP, device descriptions, SOAP). The Android
 * wrappers ([CastPlayer], [DlnaDiscovery], [DlnaController]) are thin
 * transports over these and are covered by lint + the CI debug build;
 * device/emulator playback still needs a real renderer (see docs/casting.md).
 */
class CastingTest {

    // ---- Chromecast: MIME mapping (review F2) ----

    @Test
    fun mimeType_prefersContainerExtension() {
        assertEquals("video/x-matroska", CastMedia.mimeTypeFor("movie", "h265", "https://x/film.mkv"))
        assertEquals("video/webm", CastMedia.mimeTypeFor("movie", null, "https://x/film.webm"))
        assertEquals("video/mp4", CastMedia.mimeTypeFor("movie", null, "https://x/film.mp4"))
        assertEquals("video/quicktime", CastMedia.mimeTypeFor("movie", null, "https://x/film.mov"))
        assertEquals("application/x-mpegURL", CastMedia.mimeTypeFor("movie", null, "https://x/live.m3u8"))
        assertEquals("application/dash+xml", CastMedia.mimeTypeFor("movie", null, "https://x/live.mpd"))
    }

    @Test
    fun mimeType_fallsBackToCodecThenMediaType() {
        assertEquals("video/mp4", CastMedia.mimeTypeFor("movie", "hevc", "https://x/stream"))
        assertEquals("video/webm", CastMedia.mimeTypeFor("movie", "vp9", "https://x/stream"))
        assertEquals("audio/mpeg", CastMedia.mimeTypeFor("audio", null, "https://x/stream"))
        assertEquals("video/mp4", CastMedia.mimeTypeFor("movie", null, "https://x/stream"))
        assertEquals("video/mp4", CastMedia.mimeTypeFor(null, null, null))
    }

    @Test
    fun mimeType_ignoresQueryStringWhenReadingExtension() {
        assertEquals("video/x-matroska", CastMedia.mimeTypeForExtension("https://x/f.mkv?token=abc"))
        assertNull(CastMedia.mimeTypeForExtension("https://x/stream"))
        assertNull(CastMedia.mimeTypeForExtension(null))
    }

    @Test
    fun castCustomData_carriesBearerToken_escaped() {
        assertEquals(
            """{"cinavault":{"authorization":"Bearer abc123"}}""",
            CastMedia.castCustomDataJson("abc123"),
        )
        assertEquals(
            """{"cinavault":{"authorization":"Bearer a\"b\\c"}}""",
            CastMedia.castCustomDataJson("a\"b\\c"),
        )
        assertNull(CastMedia.castCustomDataJson(null))
        assertNull(CastMedia.castCustomDataJson("   "))
    }

    // ---- DLNA: SSDP ----

    @Test
    fun ssdpSearchRequest_targetsMediaRenderers() {
        val request = DlnaProtocol.ssdpSearchRequest()
        assertTrue(request.startsWith("M-SEARCH * HTTP/1.1"))
        assertTrue(request.contains("239.255.255.250:1900"))
        assertTrue(request.contains("urn:schemas-upnp-org:device:MediaRenderer:1"))
    }

    @Test
    fun parseSsdpHeaders_isCaseInsensitiveAndSkipsNonResponses() {
        val raw = "HTTP/1.1 200 OK\r\nLOCATION: http://192.168.1.20:1400/desc.xml\r\nUsn: uuid:abc::urn:schemas-upnp-org:device:MediaRenderer:1\r\nST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n"
        val headers = DlnaProtocol.parseSsdpHeaders(raw)
        assertEquals("http://192.168.1.20:1400/desc.xml", headers["location"])
        assertEquals("uuid:abc::urn:schemas-upnp-org:device:MediaRenderer:1", headers["usn"])
        assertTrue(DlnaProtocol.parseSsdpHeaders("garbage").isEmpty())
        assertTrue(DlnaProtocol.parseSsdpHeaders("HTTP/1.1 404 Not Found\r\n\r\n").isEmpty())
    }

    @Test
    fun isPrivateLanHost_onlyAcceptsPrivateAndLoopback() {
        assertTrue(DlnaProtocol.isPrivateLanHost("192.168.1.20"))
        assertTrue(DlnaProtocol.isPrivateLanHost("10.0.0.9"))
        assertTrue(DlnaProtocol.isPrivateLanHost("172.16.5.4"))
        assertTrue(DlnaProtocol.isPrivateLanHost("172.31.255.255"))
        assertTrue(DlnaProtocol.isPrivateLanHost("127.0.0.1"))
        assertTrue(DlnaProtocol.isPrivateLanHost("localhost"))
        assertFalse(DlnaProtocol.isPrivateLanHost("172.32.0.1"))
        assertFalse(DlnaProtocol.isPrivateLanHost("8.8.8.8"))
        assertFalse(DlnaProtocol.isPrivateLanHost("example.com"))
        assertFalse(DlnaProtocol.isPrivateLanHost(null))
        assertFalse(DlnaProtocol.isPrivateLanHost(""))
    }

    // ---- DLNA: device descriptions ----

    private val descriptionXml = """
        <?xml version="1.0"?>
        <root xmlns="urn:schemas-upnp-org:device-1-0">
          <device>
            <friendlyName>Living Room TV</friendlyName>
            <manufacturer>Acme</manufacturer>
            <modelName>TV-1000</modelName>
            <serviceList>
              <service>
                <serviceType>urn:schemas-upnp-org:service:RenderingControl:1</serviceType>
                <controlURL>/rc</controlURL>
              </service>
              <service>
                <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                <controlURL>/avt</controlURL>
              </service>
            </serviceList>
          </device>
        </root>
    """.trimIndent()

    @Test
    fun parseDeviceDescription_findsAvTransportAndResolvesRelativeControlUrl() {
        val device = DlnaProtocol.parseDeviceDescription(
            usn = "uuid:abc",
            location = "http://192.168.1.20:1400/desc.xml",
            xml = descriptionXml,
        )
        assertEquals("Living Room TV", device?.friendlyName)
        assertEquals("http://192.168.1.20:1400/avt", device?.controlUrl)
        assertEquals("urn:schemas-upnp-org:service:AVTransport:1", device?.serviceType)
        assertEquals("Acme", device?.manufacturer)
        assertEquals("TV-1000", device?.modelName)
    }

    @Test
    fun parseDeviceDescription_returnsNullWithoutAvTransport() {
        val xml = descriptionXml.replace("AVTransport", "ConnectionManager")
        assertNull(
            DlnaProtocol.parseDeviceDescription("uuid:abc", "http://192.168.1.20:1400/desc.xml", xml),
        )
        assertNull(
            DlnaProtocol.parseDeviceDescription("uuid:abc", "http://192.168.1.20:1400/desc.xml", "not xml"),
        )
    }

    @Test
    fun parseDeviceDescription_rejectsDoctypeXxe() {
        val xxe = """<?xml version="1.0"?>
            <!DOCTYPE root [<!ENTITY xxe "pwned">]>
            <root><device><friendlyName>&xxe;</friendlyName></device></root>"""
        assertNull(
            DlnaProtocol.parseDeviceDescription("uuid:abc", "http://192.168.1.20:1400/desc.xml", xxe),
        )
    }

    @Test
    fun resolveControlUrl_keepsAbsoluteAndResolvesRelative() {
        assertEquals(
            "http://192.168.1.20:1400/avt",
            DlnaProtocol.resolveControlUrl("http://192.168.1.20:1400/desc.xml", "/avt"),
        )
        assertEquals(
            "http://192.168.1.20:9000/upnp/control/avt",
            DlnaProtocol.resolveControlUrl("http://192.168.1.20:9000/upnp/control/avt", "http://192.168.1.20:9000/upnp/control/avt"),
        )
    }

    // ---- DLNA: SOAP ----

    @Test
    fun soapActions_carryInstanceZeroAndEscapedMetadata() {
        val setUri = DlnaProtocol.setAvTransportUri(
            "https://relay/film.mkv",
            "A <Film> & Friends",
            "video/x-matroska",
        )
        assertEquals("SetAVTransportURI", setUri.action)
        assertTrue(setUri.body.contains("<InstanceID>0</InstanceID>"))
        assertTrue(setUri.body.contains("https://relay/film.mkv"))
        // The DIDL-Lite document is itself XML-escaped when embedded in
        // CurrentURIMetaData, so its entities are escaped a second time:
        // "&lt;" inside the DIDL becomes "&amp;lt;" in the SOAP body. That
        // double escaping is correct — the renderer unescapes once to
        // recover the DIDL document, then parses it for the title.
        assertTrue(setUri.body.contains("A &amp;lt;Film&amp;gt; &amp;amp; Friends"))
        assertTrue(setUri.body.contains("video/x-matroska"))
        assertTrue(setUri.body.contains("DIDL-Lite"))

        val play = DlnaProtocol.play()
        assertTrue(play.body.contains("<u:Play"))
        assertTrue(play.body.contains("<Speed>1</Speed>"))

        val seek = DlnaProtocol.seek(90)
        assertTrue(seek.body.contains("<Target>0:01:30</Target>"))
    }

    @Test
    fun hms_roundTrips() {
        assertEquals("0:00:00", DlnaProtocol.formatHms(0))
        assertEquals("0:01:30", DlnaProtocol.formatHms(90))
        assertEquals("1:02:03", DlnaProtocol.formatHms(3723))
        assertEquals(90L, DlnaProtocol.parseHmsToSeconds("0:01:30"))
        assertEquals(3723L, DlnaProtocol.parseHmsToSeconds("1:02:03"))
        assertEquals(90L, DlnaProtocol.parseHmsToSeconds("01:30"))
        assertNull(DlnaProtocol.parseHmsToSeconds("nope"))
        assertNull(DlnaProtocol.parseHmsToSeconds(null))
    }

    @Test
    fun parsePositionInfoSeconds_readsRelTime() {
        val xml = "<Envelope><Body><GetPositionInfoResponse>" +
            "<RelTime>0:00:42</RelTime><TrackDuration>1:30:00</TrackDuration>" +
            "</GetPositionInfoResponse></Body></Envelope>"
        assertEquals(42L, DlnaProtocol.parsePositionInfoSeconds(xml))
        assertNull(DlnaProtocol.parsePositionInfoSeconds("<Envelope/>"))
        assertNull(DlnaProtocol.parsePositionInfoSeconds(null))
    }

    // ---- LAN HTTP transport (loopback only) ----

    @Test
    fun lanHttp_getAndPost_roundTripOverLoopback() {
        val server = ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))
        val port = server.localPort
        val seen = ArrayList<String>()
        val worker = Thread {
            repeat(2) {
                server.accept().use { socket ->
                    val input = socket.getInputStream()
                    val requestBytes = readHttpRequest(input)
                    seen.add(String(requestBytes, Charsets.UTF_8))
                    val body = "hello".toByteArray(Charsets.UTF_8)
                    val response = "HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\n" +
                        "Content-Type: text/plain\r\nConnection: close\r\n\r\n"
                    val out = socket.getOutputStream()
                    out.write(response.toByteArray(Charsets.UTF_8))
                    out.write(body)
                    out.flush()
                }
            }
            server.close()
        }
        worker.isDaemon = true
        worker.start()
        try {
            assertEquals("hello", LanHttp.get("http://127.0.0.1:$port/desc.xml"))
            val post = LanHttp.post(
                "http://127.0.0.1:$port/ctl",
                "<s:Envelope/>".toByteArray(Charsets.UTF_8),
                "text/xml; charset=\"utf-8\"",
                mapOf("SOAPAction" to "\"urn:test#Play\""),
            )
            assertEquals(200, post.statusCode)
            assertEquals("hello", post.body)
            assertTrue(seen[0].startsWith("GET /desc.xml HTTP/1.1"))
            assertTrue(seen[1].contains("SOAPAction: \"urn:test#Play\""))
            assertTrue(seen[1].contains("<s:Envelope/>"))
        } finally {
            worker.join(5000)
        }
    }

    @Test
    fun lanHttp_refusesNonLanHostsWithoutConnecting() {
        try {
            LanHttp.get("http://8.8.8.8/desc.xml")
            throw AssertionError("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("non-private"))
        }
        try {
            LanHttp.get("https://192.168.1.20/desc.xml")
            throw AssertionError("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("plain HTTP"))
        }
    }

    @Test
    fun lanHttp_parseResponse_handlesChunkedAndCloseDelimited() {
        val chunked = "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n" +
            "5\r\nhello\r\n0\r\n\r\n"
        assertEquals("hello", LanHttp.parseResponse(chunked.toByteArray(Charsets.UTF_8)).body)
        val closeDelimited = "HTTP/1.1 200 OK\r\n\r\nplain-body"
        val parsed = LanHttp.parseResponse(closeDelimited.toByteArray(Charsets.UTF_8))
        assertEquals(200, parsed.statusCode)
        assertEquals("plain-body", parsed.body)
    }

    @Test
    fun didlLiteMetadata_usesAudioClassForAudio() {
        val audio = DlnaProtocol.didlLiteMetadata("http://192.168.1.20/song.mp3", "Song", "audio/mpeg")
        assertTrue(audio.contains("object.item.audioItem.musicTrack"))
        assertFalse(audio.contains("object.item.videoItem"))
        val video = DlnaProtocol.didlLiteMetadata("http://192.168.1.20/film.mp4", "Film", "video/mp4")
        assertTrue(video.contains("object.item.videoItem"))
    }

    @Test
    fun lanHttp_readCapped_acceptsUpToCap() {
        val input = java.io.ByteArrayInputStream(ByteArray(LanHttp.MAX_RESPONSE_BYTES) { 0x78 })
        assertEquals(LanHttp.MAX_RESPONSE_BYTES, LanHttp.readCapped(input).size)
    }

    @Test
    fun lanHttp_readCapped_rejectsOversizedInput() {
        val input = java.io.ByteArrayInputStream(ByteArray(LanHttp.MAX_RESPONSE_BYTES + 1) { 0x78 })
        try {
            LanHttp.readCapped(input)
            throw AssertionError("expected IOException")
        } catch (expected: java.io.IOException) {
            assertTrue(expected.message!!.contains("exceeds"))
        }
    }

    private fun readHttpRequest(input: java.io.InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(1)
        var matched = 0
        val terminator = "\r\n\r\n".toByteArray(Charsets.UTF_8)
        while (input.read(buffer) != -1) {
            out.write(buffer, 0, 1)
            matched = if (buffer[0] == terminator[matched]) matched + 1 else 0
            if (matched == terminator.size) break
        }
        val head = String(out.toByteArray(), Charsets.UTF_8)
        val contentLength = Regex("Content-Length: (\\d+)", RegexOption.IGNORE_CASE)
            .find(head)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        var remaining = contentLength
        val chunk = ByteArray(1024)
        while (remaining > 0) {
            val read = input.read(chunk, 0, minOf(chunk.size, remaining))
            if (read == -1) break
            out.write(chunk, 0, read)
            remaining -= read
        }
        return out.toByteArray()
    }
}
