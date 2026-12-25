package io.katastack.portal.webview

import io.katastack.portal.data.PortalJson
import io.katastack.portal.model.ServiceLocalPrefs
import io.katastack.portal.service.KeepAliveForegroundService
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebNotificationTest {

    @Test
    fun `ServiceLocalPrefs legacy JSON defaults keepActiveInBackground to false and round-trips`() {
        val legacyJson = """{"openExternal":false,"preferFullscreen":true,"preferLandscape":false}"""
        val decoded = PortalJson.decodeFromString<ServiceLocalPrefs>(legacyJson)
        assertFalse(decoded.keepActiveInBackground)
        assertTrue(decoded.preferFullscreen)

        val updated = decoded.copy(keepActiveInBackground = true)
        val roundTripped = PortalJson.decodeFromString<ServiceLocalPrefs>(PortalJson.encodeToString(updated))
        assertTrue(roundTripped.keepActiveInBackground)
    }

    @Test
    fun `computeNotificationId deduplicates by tag within a service and separates tags, services, and untagged IDs`() {
        val id1 = WebNotificationHelper.computeNotificationId(
            serviceId = "agent-monitor",
            tag = "am-pane-1",
            notifId = "kp_n_1",
        )
        val id2 = WebNotificationHelper.computeNotificationId(
            serviceId = "agent-monitor",
            tag = "am-pane-1",
            notifId = "kp_n_2",
        )
        assertEquals(id1, id2)

        val otherTag = WebNotificationHelper.computeNotificationId(
            serviceId = "agent-monitor",
            tag = "am-pane-2",
            notifId = "kp_n_1",
        )
        assertNotEquals(id1, otherTag)

        val otherServiceSameTag = WebNotificationHelper.computeNotificationId(
            serviceId = "training-pulse",
            tag = "am-pane-1",
            notifId = "kp_n_1",
        )
        assertNotEquals(id1, otherServiceSameTag)

        val untagged1 = WebNotificationHelper.computeNotificationId(
            serviceId = "agent-monitor",
            tag = "",
            notifId = "kp_n_10",
        )
        val untagged2 = WebNotificationHelper.computeNotificationId(
            serviceId = "agent-monitor",
            tag = null,
            notifId = "kp_n_11",
        )
        assertNotEquals(untagged1, untagged2)

        // Never collides with 0 or KeepAliveForegroundService.NOTIFICATION_ID (1109)
        listOf(id1, otherTag, otherServiceSameTag, untagged1, untagged2).forEach { id ->
            assertTrue(id > 0)
            assertNotEquals(KeepAliveForegroundService.NOTIFICATION_ID, id)
        }
    }

    @Test
    fun `WebNotificationPolyfillJs defines W3C Notification surface and tap-to-jump hook`() {
        val script = WebNotificationPolyfillJs.SCRIPT
        assertTrue(script.contains("__kataPortalPolyfill"))
        assertTrue(script.contains("requestPermission"))
        assertTrue(script.contains("__kataPortalNotifyResolvePerm"))
        assertTrue(script.contains("__kataPortalNotifyClick"))
        assertTrue(script.contains("window.Notification"))
    }
}
