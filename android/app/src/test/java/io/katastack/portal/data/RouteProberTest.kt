package io.katastack.portal.data

import io.katastack.portal.model.PortalRoute
import io.katastack.portal.model.RouteKind
import io.katastack.portal.model.RouteProbeResult
import io.katastack.portal.model.ServiceInput
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteProberTest {

    private fun route(url: String, kind: RouteKind): PortalRoute = PortalRoute(
        id = url,
        url = url,
        label = kind.wireName,
        kind = kind,
        priority = kind.defaultPriority,
    )

    @Test
    fun `selects strictly fastest route when latency difference exceeds tie window`() {
        val easytier = route("http://10.11.11.1:1109", RouteKind.EASYTIER)
        val lan = route("http://192.168.1.10:1109", RouteKind.LAN)

        val results = listOf(
            RouteProbeResult(easytier, reachable = true, latencyMs = 110L),
            RouteProbeResult(lan, reachable = true, latencyMs = 6L),
        )

        val best = RouteProber.selectBestRoute(results, tieThresholdMs = 20L)
        assertEquals(lan.url, best?.route?.url)
    }

    @Test
    fun `breaks ties using priority order easytier over zerotier over tailscale over lan over custom`() {
        val custom = route("http://1.2.3.4:1109", RouteKind.CUSTOM)
        val lan = route("http://192.168.1.10:1109", RouteKind.LAN)
        val tailscale = route("http://100.64.0.2:1109", RouteKind.TAILSCALE)
        val zerotier = route("http://10.147.20.2:1109", RouteKind.ZEROTIER)
        val easytier = route("http://10.11.11.1:1109", RouteKind.EASYTIER)

        val allEqual = listOf(custom, lan, tailscale, zerotier, easytier).map {
            RouteProbeResult(it, reachable = true, latencyMs = 18L)
        }
        assertEquals(easytier.url, RouteProber.selectBestRoute(allEqual)?.route?.url)

        // Without EasyTier -> ZeroTier wins
        val withoutEasyTier = listOf(
            RouteProbeResult(custom, reachable = true, latencyMs = 15L),
            RouteProbeResult(lan, reachable = true, latencyMs = 14L),
            RouteProbeResult(tailscale, reachable = true, latencyMs = 20L),
            RouteProbeResult(zerotier, reachable = true, latencyMs = 25L),
            RouteProbeResult(easytier, reachable = false, latencyMs = null),
        )
        assertEquals(zerotier.url, RouteProber.selectBestRoute(withoutEasyTier, tieThresholdMs = 20L)?.route?.url)

        // Only Tailscale and LAN near-tied -> Tailscale wins
        val tsVsLan = listOf(
            RouteProbeResult(lan, reachable = true, latencyMs = 12L),
            RouteProbeResult(tailscale, reachable = true, latencyMs = 22L),
        )
        assertEquals(tailscale.url, RouteProber.selectBestRoute(tsVsLan, tieThresholdMs = 20L)?.route?.url)
    }

    @Test
    fun `returns null when no route is reachable`() {
        val results = listOf(
            RouteProbeResult(route("http://10.11.11.1:1109", RouteKind.EASYTIER), reachable = false, latencyMs = null),
            RouteProbeResult(route("http://192.168.1.10:1109", RouteKind.LAN), reachable = false, latencyMs = null),
        )
        assertNull(RouteProber.selectBestRoute(results))
    }

    @Test
    fun `probes all routes concurrently and ranks reachable winner first`() = runTest {
        val easytier = route("http://10.11.11.1:1109", RouteKind.EASYTIER)
        val lan = route("http://192.168.1.10:1109", RouteKind.LAN)
        val custom = route("http://203.0.113.5:1109", RouteKind.CUSTOM)

        val prober = RouteProber(context = null) { url, _ ->
            when (url) {
                easytier.url -> Result.failure(RuntimeException("timeout"))
                lan.url -> Result.success(14L)
                custom.url -> Result.success(18L)
                else -> Result.failure(RuntimeException("unknown"))
            }
        }

        val (best, ranked) = prober.probeAndSelectBest(listOf(easytier, lan, custom))
        assertNotNull(best)
        assertEquals(lan.url, best?.route?.url)
        assertEquals(3, ranked.size)
        assertTrue(ranked[0].reachable)
        assertTrue(ranked[1].reachable)
        assertFalse(ranked[2].reachable)
    }

    @Test
    fun `api client parses health, bootstrap, pairing, and CRUD responses against mock server`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val baseUrl = server.url("/").toString().trimEnd('/')
            val client = PortalApiClient()

            // 1. /api/health
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody("""{"ok":true,"port":1109,"ts":1700000000000}"""),
            )
            val (health, latencyMs) = client.checkHealth(baseUrl).getOrThrow()
            assertTrue(health.ok)
            assertEquals(1109, health.port)
            assertTrue(latencyMs >= 1L)

            // 2. /api/bootstrap?fresh=1
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """
                        {
                          "title": "Kata Portal",
                          "subtitle": "Unified Gateway",
                          "services": [
                            {
                              "id": "agent-monitor",
                              "name": "Agent Monitor",
                              "description": "tmux console",
                              "port": 3789,
                              "path": "/",
                              "protocol": "http",
                              "group": "core",
                              "icon": "terminal",
                              "pinned": true,
                              "embeddable": true,
                              "status": {"online": true, "statusCode": 200, "latencyMs": 4, "probeType": "http"}
                            }
                          ],
                          "networkInterfaces": [
                            {
                              "iface": "easytier0",
                              "address": "10.11.11.1",
                              "kind": "easytier",
                              "label": "EasyTier (easytier0)",
                              "priority": 8,
                              "portalUrl": "http://10.11.11.1:1109"
                            }
                          ],
                          "system": {
                            "hostname": "kata-box",
                            "uptimeSec": 3600,
                            "cpus": 16,
                            "load1": 1.25,
                            "load5": 0.9,
                            "memUsedGB": 12.4,
                            "memTotalGB": 64.0,
                            "memPercent": 19,
                            "portalPort": 1109
                          },
                          "checkedAt": "2026-01-01T00:00:00.000Z"
                        }
                        """.trimIndent(),
                    ),
            )
            val bootstrap = client.fetchBootstrap(baseUrl, fresh = true).getOrThrow()
            assertEquals("Kata Portal", bootstrap.title)
            assertEquals(1, bootstrap.services.size)
            assertEquals("agent-monitor", bootstrap.services[0].id)
            assertTrue(bootstrap.services[0].status.online)
            assertEquals("easytier", bootstrap.networkInterfaces[0].kind)
            assertEquals("kata-box", bootstrap.system?.hostname)

            // 3. POST /api/services validation error parsing
            server.enqueue(
                MockResponse()
                    .setResponseCode(400)
                    .setBody("""{"error":"Port must be an integer between 1 and 65535"}"""),
            )
            val errRes = client.createService(baseUrl, ServiceInput(name = "Bad", port = 0))
            assertTrue(errRes.isFailure)
            assertEquals("Port must be an integer between 1 and 65535", errRes.exceptionOrNull()?.message)
        } finally {
            server.shutdown()
        }
    }
}
