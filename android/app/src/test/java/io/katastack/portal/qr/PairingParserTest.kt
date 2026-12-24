package io.katastack.portal.qr

import io.katastack.portal.model.RouteKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingParserTest {

    @Test
    fun `parses kataportal pairing URI with encoded title and multiple URLs`() {
        val raw = "kataportal://pair?title=My%20Lab%20Portal&urls=http%3A%2F%2F10.11.11.1%3A1109,http%3A%2F%2F192.168.1.20%3A1109%2F,http%3A%2F%2F10.11.11.1%3A1109"
        val parsed = PairingParser.parse(raw).getOrThrow()

        assertEquals("My Lab Portal", parsed.title)
        assertEquals(
            listOf("http://10.11.11.1:1109", "http://192.168.1.20:1109"),
            parsed.urls,
        )
        assertEquals(2, parsed.routes.size)
    }

    @Test
    fun `parses kataportal pairing URI with unencoded comma-separated URLs and CJK title`() {
        val raw = "kataportal://pair?title=%E5%AE%9E%E9%AA%8C%E5%AE%A4&urls=http://10.11.11.1:1109,http://100.64.0.2:1109"
        val parsed = PairingParser.parse(raw).getOrThrow()

        assertEquals("实验室", parsed.title)
        assertEquals(listOf("http://10.11.11.1:1109", "http://100.64.0.2:1109"), parsed.urls)
    }

    @Test
    fun `parses server api pairing JSON preserving endpoint kinds and priorities`() {
        val json = """
            {
              "version": 1,
              "title": "Kata Workstation",
              "subtitle": "Unified Gateway",
              "port": 1109,
              "endpoints": [
                {
                  "iface": "eth0",
                  "address": "192.168.1.10",
                  "kind": "lan",
                  "label": "LAN (eth0)",
                  "priority": 20,
                  "portalUrl": "http://192.168.1.10:1109"
                },
                {
                  "iface": "easytier0",
                  "address": "10.11.11.1",
                  "kind": "easytier",
                  "label": "EasyTier (easytier0)",
                  "priority": 8,
                  "portalUrl": "http://10.11.11.1:1109"
                }
              ],
              "pairingUri": "kataportal://pair?title=Kata+Workstation&urls=http://10.11.11.1:1109,http://192.168.1.10:1109"
            }
        """.trimIndent()

        val parsed = PairingParser.parse(json).getOrThrow()
        assertEquals("Kata Workstation", parsed.title)
        assertEquals(2, parsed.routes.size)
        // Sorted by priority: EasyTier (8) before LAN (20)
        assertEquals(RouteKind.EASYTIER, parsed.routes[0].kind)
        assertEquals("http://10.11.11.1:1109", parsed.routes[0].url)
        assertEquals("EasyTier (easytier0)", parsed.routes[0].label)
        assertEquals(8, parsed.routes[0].priority)

        assertEquals(RouteKind.LAN, parsed.routes[1].kind)
        assertEquals("http://192.168.1.10:1109", parsed.routes[1].url)
        assertEquals(20, parsed.routes[1].priority)
    }

    @Test
    fun `parses JSON array of raw URLs`() {
        val json = """["http://10.11.11.1:1109/", "https://portal.example.com:443/"]"""
        val parsed = PairingParser.parse(json).getOrThrow()

        assertNull(parsed.title)
        assertEquals(listOf("http://10.11.11.1:1109", "https://portal.example.com"), parsed.urls)
    }

    @Test
    fun `parses plain host port without scheme and raw http URLs`() {
        val parsed = PairingParser.parse("10.11.11.1:1109\nhttps://portal.local:8443/").getOrThrow()
        assertEquals(listOf("http://10.11.11.1:1109", "https://portal.local:8443"), parsed.urls)
    }

    @Test
    fun `rejects empty or invalid inputs cleanly`() {
        assertTrue(PairingParser.parse("").isFailure)
        assertTrue(PairingParser.parse("   ").isFailure)
        assertTrue(PairingParser.parse("kataportal://pair?title=Empty").isFailure)
        assertTrue(PairingParser.parse("ftp://192.168.1.1:21").isFailure)
        assertTrue(PairingParser.parse("{\"title\":\"no-urls\"}").isFailure)
    }
}
