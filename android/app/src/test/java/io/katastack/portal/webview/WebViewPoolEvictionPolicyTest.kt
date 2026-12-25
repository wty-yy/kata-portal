package io.katastack.portal.webview

import io.katastack.portal.model.WebViewSessionInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewPoolEvictionPolicyTest {

    private fun session(
        id: String,
        lastUsedAt: Long,
        pinned: Boolean = false,
        keepActiveInBackground: Boolean = false,
    ): WebViewSessionInfo = WebViewSessionInfo(
        serviceId = id,
        serviceName = id,
        loadedHost = "10.11.11.1",
        currentUrl = "http://10.11.11.1:3789/",
        lastUsedAt = lastUsedAt,
        isPinned = pinned,
        keepActiveInBackground = keepActiveInBackground,
    )

    @Test
    fun `does not evict when session count is within limit`() {
        val sessions = listOf(
            session("s1", lastUsedAt = 100),
            session("s2", lastUsedAt = 200),
            session("s3", lastUsedAt = 300),
        )
        val evicted = WebViewPoolEvictionPolicy.selectEvictionCandidates(
            sessions = sessions,
            activeServiceId = "s3",
            targetMaxSize = 6,
        )
        assertTrue(evicted.isEmpty())
    }

    @Test
    fun `evicts oldest non-pinned non-active session first`() {
        val sessions = listOf(
            session("pinned-oldest", lastUsedAt = 10, pinned = true),
            session("unpinned-old", lastUsedAt = 20, pinned = false),
            session("unpinned-mid", lastUsedAt = 30, pinned = false),
            session("active-oldest", lastUsedAt = 5, pinned = false),
        )
        val evicted = WebViewPoolEvictionPolicy.selectEvictionCandidates(
            sessions = sessions,
            activeServiceId = "active-oldest",
            targetMaxSize = 3,
        )
        assertEquals(listOf("unpinned-old"), evicted)
    }

    @Test
    fun `falls back to oldest pinned non-active session when all background sessions are pinned`() {
        val sessions = listOf(
            session("pinned-1", lastUsedAt = 100, pinned = true),
            session("pinned-2", lastUsedAt = 200, pinned = true),
            session("active", lastUsedAt = 50, pinned = true),
        )
        val evicted = WebViewPoolEvictionPolicy.selectEvictionCandidates(
            sessions = sessions,
            activeServiceId = "active",
            targetMaxSize = 2,
        )
        assertEquals(listOf("pinned-1"), evicted)
        assertFalse(evicted.contains("active"))
    }

    @Test
    fun `shrinking pool limit evicts multiple sessions in strict LRU priority order`() {
        val sessions = listOf(
            session("active", lastUsedAt = 1, pinned = false),
            session("p1", lastUsedAt = 10, pinned = true),
            session("p2", lastUsedAt = 20, pinned = true),
            session("u1", lastUsedAt = 30, pinned = false),
            session("u2", lastUsedAt = 40, pinned = false),
            session("u3", lastUsedAt = 50, pinned = false),
        )
        // Shrink from 6 down to 2 -> must evict 4 sessions: u1, u2, u3, then p1 (keeping active + p2)
        val evicted = WebViewPoolEvictionPolicy.selectEvictionCandidates(
            sessions = sessions,
            activeServiceId = "active",
            targetMaxSize = 2,
        )
        assertEquals(listOf("u1", "u2", "u3", "p1"), evicted)
    }

    @Test
    fun `WebViewLifecyclePolicy pauses hidden tabs in foreground without pausing global timers`() {
        // Active foreground tab stays unpaused
        assertFalse(
            WebViewLifecyclePolicy.shouldPauseEntry(
                isActive = true,
                pauseBackgroundWebViews = true,
                appInBackground = false,
            ),
        )
        // Background tab (or returned to Home list where no tab is active) pauses when enabled
        assertTrue(
            WebViewLifecyclePolicy.shouldPauseEntry(
                isActive = false,
                pauseBackgroundWebViews = true,
                appInBackground = false,
            ),
        )
        // Global timers NEVER pause while app is in foreground
        assertFalse(
            WebViewLifecyclePolicy.shouldPauseGlobalTimers(
                pauseBackgroundWebViews = true,
                appInBackground = false,
                keepAliveNotificationEnabled = false,
            ),
        )
    }

    @Test
    fun `WebViewLifecyclePolicy pauses all entries and timers on whole-app background unless keep-alive or opted out`() {
        // Whole app in background with pauseBackgroundWebViews=true -> pause even active entry
        assertTrue(
            WebViewLifecyclePolicy.shouldPauseEntry(
                isActive = true,
                pauseBackgroundWebViews = true,
                appInBackground = true,
            ),
        )
        // Global timers pause when backgrounded and keepAliveNotificationEnabled=false
        assertTrue(
            WebViewLifecyclePolicy.shouldPauseGlobalTimers(
                pauseBackgroundWebViews = true,
                appInBackground = true,
                keepAliveNotificationEnabled = false,
            ),
        )
        // Global timers stay running when keepAliveNotificationEnabled=true
        assertFalse(
            WebViewLifecyclePolicy.shouldPauseGlobalTimers(
                pauseBackgroundWebViews = true,
                appInBackground = true,
                keepAliveNotificationEnabled = true,
            ),
        )
        // When user disables pauseBackgroundWebViews, neither entries nor global timers pause
        assertFalse(
            WebViewLifecyclePolicy.shouldPauseEntry(
                isActive = false,
                pauseBackgroundWebViews = false,
                appInBackground = true,
            ),
        )
        assertFalse(
            WebViewLifecyclePolicy.shouldPauseGlobalTimers(
                pauseBackgroundWebViews = false,
                appInBackground = true,
                keepAliveNotificationEnabled = false,
            ),
        )
    }

    @Test
    fun `WebViewLifecyclePolicy keeps keepActiveInBackground tabs alive while pausing others`() {
        // Agent Monitor with keepActiveInBackground=true stays unpaused even when hidden & app backgrounded
        assertFalse(
            WebViewLifecyclePolicy.shouldPauseEntry(
                isActive = false,
                pauseBackgroundWebViews = true,
                appInBackground = true,
                keepActiveInBackground = true,
            ),
        )
        // noVNC with keepActiveInBackground=false still auto-pauses when hidden
        assertTrue(
            WebViewLifecyclePolicy.shouldPauseEntry(
                isActive = false,
                pauseBackgroundWebViews = true,
                appInBackground = false,
                keepActiveInBackground = false,
            ),
        )
        // Global timers stay running when ANY pooled session has keepActiveInBackground=true
        assertFalse(
            WebViewLifecyclePolicy.shouldPauseGlobalTimers(
                pauseBackgroundWebViews = true,
                appInBackground = true,
                keepAliveNotificationEnabled = false,
                hasAnyKeepActiveSession = true,
            ),
        )
        // Once no session has keepActiveInBackground, global timers pause again in background
        assertTrue(
            WebViewLifecyclePolicy.shouldPauseGlobalTimers(
                pauseBackgroundWebViews = true,
                appInBackground = true,
                keepAliveNotificationEnabled = false,
                hasAnyKeepActiveSession = false,
            ),
        )
    }

    @Test
    fun `WebViewPoolEvictionPolicy protects keepActiveInBackground sessions ahead of normal and pinned-only tabs`() {
        val sessions = listOf(
            session("active", lastUsedAt = 1),
            session("notify-only", lastUsedAt = 5, pinned = false, keepActiveInBackground = true),
            session("pinned-only", lastUsedAt = 10, pinned = true, keepActiveInBackground = false),
            session("normal-old", lastUsedAt = 20, pinned = false, keepActiveInBackground = false),
            session("normal-new", lastUsedAt = 30, pinned = false, keepActiveInBackground = false),
        )
        // Evicting 3 of 5 should drop normal-old, normal-new, then pinned-only — keeping active & notify-only
        val evicted = WebViewPoolEvictionPolicy.selectEvictionCandidates(
            sessions = sessions,
            activeServiceId = "active",
            targetMaxSize = 2,
        )
        assertEquals(listOf("normal-old", "normal-new", "pinned-only"), evicted)
    }
}
