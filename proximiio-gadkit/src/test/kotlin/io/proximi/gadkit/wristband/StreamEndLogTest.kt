package io.proximi.gadkit.wristband

import io.proximi.sdk.core.logging.ProximiioLog
import io.proximi.sdk.core.logging.ProximiioLogEntry
import io.proximi.sdk.core.logging.ProximiioLogLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

/** The ends of the relay stream from the SDK's log messages (Metis K-83, 1.88.1). The texts are those of SDK 6.0.0-beta.43. */
class StreamEndLogTest {
    @Test
    fun aCloseFrameIsTheServer() {
        assertEquals("relay stream: end · server · close code 1000", StreamEndLog.line("Binding WebSocket closed (code 1000)"))
        assertEquals("relay stream: end · server · close code none", StreamEndLog.line("Binding WebSocket closed (code none)"))
        assertEquals(
            "relay stream: end · server · close code 1008 before the first frame",
            StreamEndLog.line("Binding WebSocket closed before its first frame (code 1008)"),
        )
    }

    @Test
    fun theRelaysClosedEventHasItsReason() {
        assertEquals("relay stream: end · server · closed SUPERSEDED", StreamEndLog.line("Binding WebSocket closed by the relay (SUPERSEDED)"))
    }

    @Test
    fun aBrokenConnectionIsTheNetwork() {
        assertEquals("relay stream: end · network · no close frame", StreamEndLog.line("Binding WebSocket ended without a close frame"))
    }

    @Test
    fun theWatchdogIsThePhone() {
        assertEquals(
            "relay stream: end · phone · watchdog 45 s",
            StreamEndLog.line("Binding WebSocket dead: no frame and no pong for 45 s; reconnecting"),
        )
    }

    @Test
    fun otherMessagesHaveNoLine() {
        assertNull(StreamEndLog.line("Binding WebSocket opened"))
        assertNull(StreamEndLog.line("Binding trying the WebSocket again after the fallback to SSE"))
        assertNull(StreamEndLog.line(""))
    }

    @Test
    fun theHandlerBeforeGetsEveryEntry() {
        val saved = ProximiioLog.handler
        try {
            val seen = mutableListOf<String>()
            ProximiioLog.handler = { seen += it.message }
            StreamEndLog.install()
            val installed = ProximiioLog.handler
            StreamEndLog.install()
            assertSame(installed, ProximiioLog.handler)
            installed?.invoke(ProximiioLogEntry(ProximiioLogLevel.INFO, StreamEndLog.CATEGORY, "Binding WebSocket opened", 0))
            installed?.invoke(ProximiioLogEntry(ProximiioLogLevel.INFO, "Lifecycle", "started", 0))
            assertEquals(listOf("Binding WebSocket opened", "started"), seen)
        } finally {
            ProximiioLog.handler = saved
        }
    }
}
