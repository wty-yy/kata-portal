package io.katastack.portal.data

import io.katastack.portal.model.NetworkInterfaceInfo
import io.katastack.portal.model.PortalRoute
import io.katastack.portal.model.PortalService
import io.katastack.portal.model.RouteKind
import io.katastack.portal.model.ServiceLocalPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortalUrlBuilderTest {

    @Test
    fun `normalizes base URLs consistently`() {
        assertEquals("http://10.11.11.1:1109", PortalUrlBuilder.normalizeBaseUrl("10.11.11.1:1109"))
        assertEquals("http://10.11.11.1:1109", PortalUrlBuilder.normalizeBaseUrl("  http://10.11.11.1:1109/api/bootstrap  "))
        assertEquals("https://portal.example.com", PortalUrlBuilder.normalizeBaseUrl("https://portal.example.com:443/"))
        assertEquals("http://portal.local", PortalUrlBuilder.normalizeBaseUrl("http://portal.local:80/"))
        assertEquals("http://[::1]:1109", PortalUrlBuilder.normalizeBaseUrl("http://[::1]:1109/"))
        assertNull(PortalUrlBuilder.normalizeBaseUrl("ftp://10.0.0.1:21"))
        assertNull(PortalUrlBuilder.normalizeBaseUrl(""))
    }

    @Test
    fun `builds local service URL from active portal host, protocol, port, and path`() {
        val novnc = PortalService(
            id = "novnc",
            name = "noVNC",
            port = 6080,
            path = "/vnc.html",
            protocol = "http",
        )
        assertEquals(
            "http://10.11.11.1:6080/vnc.html",
            PortalUrlBuilder.buildServiceUrl(novnc, "http://10.11.11.1:1109"),
        )
        assertEquals(
            "http://192.168.1.50:6080/vnc.html",
            PortalUrlBuilder.buildServiceUrl(novnc, "http://192.168.1.50:1109/"),
        )
    }

    @Test
    fun `adds leading slash and omits default ports when building service URL`() {
        val httpsSvc = PortalService(
            id = "secure-panel",
            name = "Secure Panel",
            port = 443,
            path = "dashboard",
            protocol = "https",
        )
        assertEquals(
            "https://10.11.11.1/dashboard",
            PortalUrlBuilder.buildServiceUrl(httpsSvc, "http://10.11.11.1:1109"),
        )
    }

    @Test
    fun `respects customUrl verbatim regardless of active portal host`() {
        val external = PortalService(
            id = "token-usage",
            name = "Token Usage",
            port = 443,
            path = "/",
            protocol = "https",
            embeddable = false,
            customUrl = "https://token.wty-yy.top/",
        )
        assertEquals(
            "https://token.wty-yy.top/",
            PortalUrlBuilder.buildServiceUrl(external, "http://192.168.1.10:1109"),
        )
    }

    @Test
    fun `opens all services inside WebView by default unless ServiceLocalPrefs openExternal is true`() {
        val nonEmbeddable = PortalService(
            id = "snappymail",
            name = "SnappyMail",
            port = 3801,
            embeddable = false,
        )
        assertFalse(PortalUrlBuilder.shouldOpenExternal(nonEmbeddable, null))
        assertFalse(PortalUrlBuilder.shouldOpenExternal(nonEmbeddable, ServiceLocalPrefs(openExternal = false)))
        assertTrue(PortalUrlBuilder.shouldOpenExternal(nonEmbeddable, ServiceLocalPrefs(openExternal = true)))
    }

    @Test
    fun `replaces host cleanly while keeping port, path, query, and fragment`() {
        val migrated = PortalUrlBuilder.replaceHost(
            originalUrl = "http://192.168.1.10:3789/terminal/main?tab=2#bottom",
            newPortalBaseUrl = "http://10.11.11.1:1109",
        )
        assertEquals("http://10.11.11.1:3789/terminal/main?tab=2#bottom", migrated)
    }

    @Test
    fun `mergeDiscoveredInterfaces preserves manual routes and enriches server interfaces`() {
        val existing = listOf(
            PortalRoute(
                id = "https://portal.example.com",
                url = "https://portal.example.com",
                label = "Public Domain",
                kind = RouteKind.CUSTOM,
                priority = 50,
                autoDiscovered = false,
            ),
            PortalRoute(
                id = "http://10.11.11.1:1109",
                url = "http://10.11.11.1:1109",
                label = "",
                kind = RouteKind.CUSTOM,
                priority = 50,
                autoDiscovered = false,
                lastLatencyMs = 12L,
                reachable = true,
            ),
            PortalRoute(
                id = "http://192.168.99.9:1109",
                url = "http://192.168.99.9:1109",
                label = "Stale LAN",
                kind = RouteKind.LAN,
                priority = 20,
                autoDiscovered = true,
            ),
        )
        val interfaces = listOf(
            NetworkInterfaceInfo(
                iface = "easytier0",
                address = "10.11.11.1",
                kind = "easytier",
                label = "EasyTier (easytier0)",
                priority = 8,
                portalUrl = "http://10.11.11.1:1109",
            ),
            NetworkInterfaceInfo(
                iface = "eth0",
                address = "192.168.1.10",
                kind = "lan",
                label = "LAN (eth0)",
                priority = 20,
                portalUrl = "http://192.168.1.10:1109",
            ),
        )

        val merged = PortalRepository.mergeDiscoveredInterfaces(existing, interfaces)
        assertEquals(3, merged.size)

        // EasyTier enriched & kept latency
        assertEquals("http://10.11.11.1:1109", merged[0].url)
        assertEquals(RouteKind.EASYTIER, merged[0].kind)
        assertEquals("EasyTier (easytier0)", merged[0].label)
        assertEquals(12L, merged[0].lastLatencyMs)

        // New LAN discovered
        assertEquals("http://192.168.1.10:1109", merged[1].url)
        assertEquals(RouteKind.LAN, merged[1].kind)
        assertTrue(merged[1].autoDiscovered)

        // Manual public domain preserved; stale auto-discovered LAN dropped
        assertEquals("https://portal.example.com", merged[2].url)
        assertFalse(merged[2].autoDiscovered)
    }
}
