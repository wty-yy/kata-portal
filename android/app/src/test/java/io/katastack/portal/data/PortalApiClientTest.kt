package io.katastack.portal.data

import io.katastack.portal.model.AppSettings
import io.katastack.portal.model.PortalProfile
import io.katastack.portal.model.PortalRoute
import io.katastack.portal.model.RouteKind
import io.katastack.portal.model.RouteSelectionMode
import io.katastack.portal.model.ServiceInput
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PortalApiClientTest {

    @Test
    fun `fetches pairing, discover, create, update, reorder, and delete endpoints cleanly`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val baseUrl = server.url("/").toString().trimEnd('/')
            val client = PortalApiClient()

            // GET /api/pairing
            server.enqueue(
                MockResponse().setBody(
                    """
                    {
                      "version": 1,
                      "title": "Kata Portal",
                      "subtitle": "Unified Gateway",
                      "port": 1109,
                      "endpoints": [
                        {
                          "iface": "easytier0",
                          "address": "10.11.11.1",
                          "kind": "easytier",
                          "label": "EasyTier (easytier0)",
                          "priority": 8,
                          "portalUrl": "http://10.11.11.1:1109"
                        }
                      ],
                      "pairingUri": "kataportal://pair?title=Kata%20Portal&urls=http%3A%2F%2F10.11.11.1%3A1109"
                    }
                    """.trimIndent(),
                ),
            )
            val pairing = client.fetchPairing(baseUrl).getOrThrow()
            assertEquals(1, pairing.version)
            assertEquals("easytier", pairing.endpoints.first().kind)
            assertTrue(pairing.pairingUri.startsWith("kataportal://pair?"))

            // GET /api/discover
            server.enqueue(
                MockResponse().setBody(
                    """
                    {
                      "discovered": [
                        {
                          "port": 8080,
                          "processName": "node",
                          "bind": "0.0.0.0",
                          "isHttp": true,
                          "statusCode": 200,
                          "title": "Dev Console",
                          "embeddable": true,
                          "latencyMs": 3
                        }
                      ],
                      "checkedAt": "2026-01-01T00:00:00.000Z"
                    }
                    """.trimIndent(),
                ),
            )
            val discovered = client.discoverPorts(baseUrl).getOrThrow()
            assertEquals(1, discovered.discovered.size)
            assertEquals(8080, discovered.discovered[0].port)
            assertEquals("Dev Console", discovered.discovered[0].title)

            // POST /api/services
            val bootstrapJson = """
                {
                  "service": {
                    "id": "dev-console",
                    "name": "Dev Console",
                    "port": 8080,
                    "path": "/",
                    "protocol": "http",
                    "group": "tools",
                    "icon": "code",
                    "pinned": false,
                    "embeddable": true
                  },
                  "title": "Kata Portal",
                  "subtitle": "",
                  "services": [
                    {
                      "id": "dev-console",
                      "name": "Dev Console",
                      "port": 8080,
                      "path": "/",
                      "protocol": "http",
                      "group": "tools",
                      "icon": "code",
                      "pinned": false,
                      "embeddable": true,
                      "status": {"online": true, "statusCode": 200, "latencyMs": 5, "probeType": "http"}
                    }
                  ],
                  "networkInterfaces": [],
                  "checkedAt": "2026-01-01T00:00:01.000Z"
                }
            """.trimIndent()

            server.enqueue(MockResponse().setResponseCode(201).setBody(bootstrapJson))
            val created = client.createService(baseUrl, ServiceInput(name = "Dev Console", port = 8080, icon = "code")).getOrThrow()
            assertEquals("dev-console", created.service?.id)
            assertEquals(1, created.toBootstrapPayload().services.size)

            // PUT /api/services/dev-console
            server.enqueue(MockResponse().setResponseCode(200).setBody(bootstrapJson))
            val updated = client.updateService(baseUrl, "dev-console", ServiceInput(name = "Dev Console", port = 8080, pinned = true)).getOrThrow()
            assertEquals("dev-console", updated.service?.id)

            // POST /api/services/reorder
            server.enqueue(MockResponse().setResponseCode(200).setBody(bootstrapJson))
            val reordered = client.reorderServices(baseUrl, listOf("dev-console")).getOrThrow()
            assertEquals(1, reordered.services.size)
            val reorderReq = server.takeRequest() // pairing
            server.takeRequest() // discover
            server.takeRequest() // create
            server.takeRequest() // update
            val actualReorderReq = server.takeRequest()
            assertEquals("/api/services/reorder", actualReorderReq.path)
            assertTrue(actualReorderReq.body.readUtf8().contains("dev-console"))
            assertEquals("/api/pairing", reorderReq.path)

            // DELETE /api/services/dev-console
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """{"title":"Kata Portal","subtitle":"","services":[],"networkInterfaces":[],"checkedAt":"2026-01-01T00:00:02.000Z"}""",
                ),
            )
            val deleted = client.deleteService(baseUrl, "dev-console").getOrThrow()
            assertTrue(deleted.services.isEmpty())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `PortalProfile resolves active route respecting MANUAL pinned mode vs AUTO mode`() {
        val r1 = PortalRoute(id = "r1", url = "http://10.11.11.1:1109", kind = RouteKind.EASYTIER, reachable = false)
        val r2 = PortalRoute(id = "r2", url = "http://192.168.1.10:1109", kind = RouteKind.LAN, reachable = true)

        val manual = PortalProfile(
            id = "p1",
            routes = listOf(r1, r2),
            selectionMode = RouteSelectionMode.MANUAL,
            pinnedRouteId = "r1",
            activeRouteId = "r2",
        )
        assertEquals("r1", manual.resolveActiveRoute()?.id)

        val auto = PortalProfile(
            id = "p1",
            routes = listOf(r1, r2),
            selectionMode = RouteSelectionMode.AUTO,
            activeRouteId = null,
        )
        assertEquals("r2", auto.resolveActiveRoute()?.id)
    }

    @Test
    fun `AppSettings legacy JSON defaults new fields cleanly and round-trips`() {
        val legacyJson = """{"themeMode":"DARK","language":"ZH","maxKeepAliveCount":8,"autoReloadOnRouteSwitch":true,"keepAliveNotificationEnabled":false}"""
        val decodedLegacy = PortalJson.decodeFromString<AppSettings>(legacyJson)
        assertFalse(decodedLegacy.defaultOpenFullscreen)
        assertTrue(decodedLegacy.pauseBackgroundWebViews)
        assertTrue(decodedLegacy.autoCheckUpdates)
        assertEquals("", decodedLegacy.updateMirrorPrefix)
        assertEquals(0L, decodedLegacy.lastUpdateCheckAt)
        assertEquals("", decodedLegacy.ignoredUpdateVersion)
        assertEquals(8, decodedLegacy.maxKeepAliveCount)

        val updated = decodedLegacy.copy(
            defaultOpenFullscreen = true,
            pauseBackgroundWebViews = false,
            autoCheckUpdates = false,
            updateMirrorPrefix = "https://gh-proxy.com/",
            lastUpdateCheckAt = 1_700_000_000_000L,
            ignoredUpdateVersion = "1.2.0",
        )
        val encoded = PortalJson.encodeToString(updated)
        val roundTripped = PortalJson.decodeFromString<AppSettings>(encoded)
        assertTrue(roundTripped.defaultOpenFullscreen)
        assertFalse(roundTripped.pauseBackgroundWebViews)
        assertFalse(roundTripped.autoCheckUpdates)
        assertEquals("https://gh-proxy.com/", roundTripped.updateMirrorPrefix)
        assertEquals(1_700_000_000_000L, roundTripped.lastUpdateCheckAt)
        assertEquals("1.2.0", roundTripped.ignoredUpdateVersion)
    }
}
