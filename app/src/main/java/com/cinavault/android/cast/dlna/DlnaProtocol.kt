package com.cinavault.android.cast.dlna

import java.io.ByteArrayInputStream
import java.net.URL
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * Pure DLNA/UPnP protocol layer — no Android framework types, so every
 * function here is unit-testable on the JVM.
 *
 * Library choice (documented for the PR): manual SSDP + SOAP with only the
 * JDK/Android stdlib, instead of Cling/jUPnP. Cling is unmaintained since
 * 2016, pulls in a large dependency tree for one AVTransport use, and its
 * Android support is stale; a focused ~200-line implementation of the two
 * operations CinaVault needs (M-SEARCH discovery, AVTransport
 * SetAVTransportURI/Play/Pause/Stop/Seek/GetPositionInfo) is smaller,
 * auditable, and adds no Gradle dependency for CI to resolve.
 *
 * Security notes:
 * - Device descriptions come from arbitrary LAN devices, so the XML parser
 *   is hardened against XXE (DOCTYPE disallowed, external entities off).
 * - [isPrivateLanHost] gates every LAN HTTP call in [LanHttp]: SSDP can
 *   only ever point at a private LAN address, never an internet host.
 * - DLNA control is plain HTTP on the LAN by UPnP specification — no
 *   renderer offers HTTPS SOAP. The app keeps `usesCleartextTraffic=false`
 *   and a cleartext=false network-security config for all URL-based traffic;
 *   [LanHttp] speaks HTTP over a raw socket scoped to RFC1918/loopback
 *   hosts only, so the exception is a LAN-only transport, not a hole for
 *   internet cleartext.
 */
object DlnaProtocol {

    const val MULTICAST_ADDRESS = "239.255.255.250"
    const val MULTICAST_PORT = 1900
    const val AV_TRANSPORT_SERVICE = "urn:schemas-upnp-org:service:AVTransport:1"
    const val MEDIA_RENDERER_DEVICE = "urn:schemas-upnp-org:device:MediaRenderer:1"

    data class DlnaDevice(
        val usn: String,
        val friendlyName: String,
        val location: String,
        val controlUrl: String,
        val serviceType: String,
        val manufacturer: String?,
        val modelName: String?,
    )

    /** A single SOAP action: its service, its name, and its request body. */
    data class SoapAction(val serviceType: String, val action: String, val body: String)

    /** The M-SEARCH request sent to the SSDP multicast group. */
    fun ssdpSearchRequest(): String = buildString {
        append("M-SEARCH * HTTP/1.1\r\n")
        append("HOST: $MULTICAST_ADDRESS:$MULTICAST_PORT\r\n")
        append("MAN: \"ssdp:discover\"\r\n")
        append("MX: 3\r\n")
        append("ST: $MEDIA_RENDERER_DEVICE\r\n")
        append("\r\n")
    }

    /**
     * Parse a raw SSDP response (or NOTIFY) into lower-cased header names.
     * Returns an empty map for anything that is not an SSDP response.
     */
    fun parseSsdpHeaders(raw: String): Map<String, String> {
        val lines = raw.lines()
        if (lines.isEmpty()) return emptyMap()
        val first = lines.first().trim()
        if (!first.startsWith("HTTP/1.1 200", ignoreCase = true) &&
            !first.startsWith("NOTIFY", ignoreCase = true)
        ) {
            return emptyMap()
        }
        val headers = LinkedHashMap<String, String>()
        for (line in lines.drop(1)) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) break
            val colon = trimmed.indexOf(':')
            if (colon <= 0) continue
            headers[trimmed.substring(0, colon).trim().lowercase()] =
                trimmed.substring(colon + 1).trim()
        }
        return headers
    }

    /** True for RFC1918 private addresses, loopback, and `localhost`. */
    fun isPrivateLanHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val lower = host.trim().lowercase()
        if (lower == "localhost" || lower == "::1") return true
        val parts = lower.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        return when {
            octets[0] == 10 -> true
            octets[0] == 172 && octets[1] in 16..31 -> true
            octets[0] == 192 && octets[1] == 168 -> true
            octets[0] == 127 -> true
            else -> false
        }
    }

    /** Resolve a (possibly relative) control URL against the description URL. */
    fun resolveControlUrl(location: String, controlUrl: String): String {
        if (controlUrl.startsWith("http://") || controlUrl.startsWith("https://")) {
            return controlUrl
        }
        return runCatching { URL(URL(location), controlUrl).toString() }.getOrNull()
            ?: controlUrl
    }

    /**
     * Parse a UPnP device description document. Returns null when there is
     * no AVTransport service (the device cannot play media) or the document
     * is unparseable — including documents with a DOCTYPE, which the
     * hardened parser rejects outright (XXE protection).
     */
    fun parseDeviceDescription(usn: String, location: String, xml: String): DlnaDevice? {
        return runCatching {
            val factory = DocumentBuilderFactory.newInstance()
            factory.isNamespaceAware = false
            factory.isXIncludeAware = false
            factory.isExpandEntityReferences = false
            // XXE hardening, set directly (not behind runCatching) so the
            // configuration is explicit and statically visible: a DOCTYPE is
            // rejected outright and no external entity/DTD is ever loaded.
            // If a parser rejects any of these features the outer
            // runCatching still fails safe (returns null).
            // NOTE: the "http://" in these feature names is part of the XML
            // parser's feature identifiers, not a network URL — no HTTP
            // request is made here. Sonar rule S5332 flags the literal, so
            // each line carries NOSONAR (false positive, not a suppression
            // of a real cleartext call).
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) // NOSONAR
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false) // NOSONAR
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) // NOSONAR
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) // NOSONAR
            val builder = factory.newDocumentBuilder()
            val doc = builder.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
            val device = doc.getElementsByTagName("device").item(0) as? Element ?: return null
            val friendlyName = device.childText("friendlyName") ?: return null
            val services = device.getElementsByTagName("service")
            for (index in 0 until services.length) {
                val service = services.item(index) as? Element ?: continue
                val serviceType = service.childText("serviceType") ?: continue
                if (!serviceType.contains("AVTransport")) continue
                val controlPath = service.childText("controlURL") ?: continue
                return DlnaDevice(
                    usn = usn,
                    friendlyName = friendlyName,
                    location = location,
                    controlUrl = resolveControlUrl(location, controlPath),
                    serviceType = serviceType.trim(),
                    manufacturer = device.childText("manufacturer"),
                    modelName = device.childText("modelName"),
                )
            }
            null
        }.getOrNull()
    }

    private fun Element.childText(tag: String): String? {
        val children = childNodes
        for (index in 0 until children.length) {
            val child = children.item(index) as? Element ?: continue
            if (child.tagName == tag || child.tagName.endsWith(":$tag")) {
                return child.textContent?.trim()?.takeIf { it.isNotEmpty() }
            }
        }
        return null
    }

    /** XML-escape a value embedded in a SOAP body or DIDL-Lite document. */
    fun xmlEscape(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    /** DIDL-Lite metadata for SetAVTransportURI's CurrentURIMetaData. */
    fun didlLiteMetadata(uri: String, title: String, mime: String): String = buildString {
        append("<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" ")
        append("xmlns:dc=\"http://purl.org/dc/elements/1.1/\" ")
        append("xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">")
        append("<item id=\"0\" parentID=\"0\" restricted=\"1\">")
        append("<dc:title>${xmlEscape(title)}</dc:title>")
        // The UPnP class must match the media: labelling an audio track
        // as a videoItem makes some renderers reject or misclassify it.
        val upnpClass = when {
            mime.startsWith("audio/") -> "object.item.audioItem.musicTrack"
            mime.startsWith("image/") -> "object.item.imageItem.photo"
            else -> "object.item.videoItem"
        }
        append("<upnp:class>$upnpClass</upnp:class>")
        append("<res protocolInfo=\"http-get:*:${xmlEscape(mime)}:*\">${xmlEscape(uri)}</res>")
        append("</item></DIDL-Lite>")
    }

    /** SOAP envelope for one AVTransport action. */
    fun soapEnvelope(serviceType: String, action: String, argumentsXml: String): String =
        """<?xml version="1.0" encoding="utf-8"?>""" +
            "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" " +
            "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
            "<s:Body><u:$action xmlns:u=\"$serviceType\">" +
            argumentsXml +
            "</u:$action></s:Body></s:Envelope>"

    fun setAvTransportUri(uri: String, title: String, mime: String): SoapAction {
        val arguments = "<InstanceID>0</InstanceID>" +
            "<CurrentURI>${xmlEscape(uri)}</CurrentURI>" +
            "<CurrentURIMetaData>${xmlEscape(didlLiteMetadata(uri, title, mime))}</CurrentURIMetaData>"
        return SoapAction(
            AV_TRANSPORT_SERVICE,
            "SetAVTransportURI",
            soapEnvelope(AV_TRANSPORT_SERVICE, "SetAVTransportURI", arguments),
        )
    }

    fun play(): SoapAction = SoapAction(
        AV_TRANSPORT_SERVICE,
        "Play",
        soapEnvelope(
            AV_TRANSPORT_SERVICE,
            "Play",
            "<InstanceID>0</InstanceID><Speed>1</Speed>",
        ),
    )

    fun pause(): SoapAction = SoapAction(
        AV_TRANSPORT_SERVICE,
        "Pause",
        soapEnvelope(AV_TRANSPORT_SERVICE, "Pause", "<InstanceID>0</InstanceID>"),
    )

    fun stop(): SoapAction = SoapAction(
        AV_TRANSPORT_SERVICE,
        "Stop",
        soapEnvelope(AV_TRANSPORT_SERVICE, "Stop", "<InstanceID>0</InstanceID>"),
    )

    fun seek(seconds: Long): SoapAction = SoapAction(
        AV_TRANSPORT_SERVICE,
        "Seek",
        soapEnvelope(
            AV_TRANSPORT_SERVICE,
            "Seek",
            "<InstanceID>0</InstanceID><Unit>REL_TIME</Unit>" +
                "<Target>${formatHms(seconds)}</Target>",
        ),
    )

    fun getPositionInfo(): SoapAction = SoapAction(
        AV_TRANSPORT_SERVICE,
        "GetPositionInfo",
        soapEnvelope(
            AV_TRANSPORT_SERVICE,
            "GetPositionInfo",
            "<InstanceID>0</InstanceID>",
        ),
    )

    /** Seconds as UPnP `H:MM:SS` (hours are not zero-padded by the spec). */
    fun formatHms(totalSeconds: Long): String {
        val clamped = totalSeconds.coerceAtLeast(0)
        val hours = clamped / 3600
        val minutes = (clamped % 3600) / 60
        val seconds = clamped % 60
        return "$hours:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    }

    /** Parse UPnP `H:MM:SS` (or `MM:SS`) into seconds, or null. */
    fun parseHmsToSeconds(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        val parts = value.trim().split(':')
        if (parts.size !in 2..3) return null
        val numbers = parts.map { it.toLongOrNull() ?: return null }
        return when (numbers.size) {
            2 -> numbers[0] * 60 + numbers[1]
            else -> numbers[0] * 3600 + numbers[1] * 60 + numbers[2]
        }
    }

    /** Extract `<RelTime>` from a GetPositionInfo SOAP response, in seconds. */
    fun parsePositionInfoSeconds(xml: String?): Long? {
        if (xml.isNullOrBlank()) return null
        val match = Regex("<RelTime>([^<]*)</RelTime>").find(xml) ?: return null
        return parseHmsToSeconds(match.groupValues[1])
    }
}
