package io.proximi.gadkit.wristband

import io.proximi.gadkit.FieldLog
import io.proximi.sdk.core.logging.ProximiioLog
import io.proximi.sdk.core.logging.ProximiioLogEntry

/**
 * How the relay stream of a binding ended, in the field log (Metis K-83, 1.88.1, Android only):
 *
 *     relay stream: end · server · close code <n>
 *     relay stream: end · server · close code <n> before the first frame
 *     relay stream: end · server · closed <reason>
 *     relay stream: end · network · no close frame
 *     relay stream: end · phone · watchdog <s> s
 *
 * The SDK writes these ends of the WebSocket transport to its log only. The library reads them from
 * the SDK's log handler (`Proximiio.logSink`, `ProximiioLog.handler`) and passes every entry on to the
 * handler that was set before. A handler the host app sets later replaces this one; the next binding
 * the library follows sets it again, in front of the host app's handler.
 *
 * - `server · close code`: the relay sent a WebSocket Close frame. The SDK does not keep the reason
 *   text of the frame (SDK 6.0.0-beta.43).
 * - `server · closed`: the relay's `closed` event, with its reason.
 * - `network · no close frame`: the TCP or TLS connection broke. The phone cannot tell this from a
 *   relay that stopped.
 * - `phone · watchdog`: the phone closed the stream after no frame and no pong for that long.
 *
 * The line is written after the `relay stream: closed` line of [BindingFieldLog] or before it,
 * whichever the SDK reports first. A stream the phone closes itself (a new session, a token
 * refresh) has no `end` line.
 */
internal object StreamEndLog {
    /** The SDK's log category of the binding (`BINDING_LOG_CATEGORY`, internal in the SDK). */
    const val CATEGORY: String = "BlueiotBinding"

    private var forwarder: ((ProximiioLogEntry) -> Unit)? = null

    /** Sets the forwarder in front of the SDK's log handler, unless it is already there. */
    @Synchronized
    fun install() {
        val previous = ProximiioLog.handler
        if (previous != null && previous === forwarder) return
        val next: (ProximiioLogEntry) -> Unit = { entry ->
            previous?.invoke(entry)
            if (entry.category == CATEGORY) line(entry.message)?.let { FieldLog.log(it) }
        }
        forwarder = next
        ProximiioLog.handler = next
    }

    private val CLOSED_WITH_CODE = Regex("""^Binding WebSocket closed \(code (\S+)\)$""")
    private val CLOSED_BEFORE_FIRST_FRAME = Regex("""^Binding WebSocket closed before its first frame \(code (\S+)\)$""")
    private val CLOSED_BY_RELAY = Regex("""^Binding WebSocket closed by the relay \((.*)\)$""")
    private val WATCHDOG = Regex("""^Binding WebSocket dead: no frame and no pong for (\d+) s""")

    /** The `relay stream: end` line of an SDK log message of the binding, or `null`. Pure; covered by tests. */
    fun line(message: String): String? {
        CLOSED_WITH_CODE.find(message)?.let { return "relay stream: end · server · close code ${it.groupValues[1]}" }
        CLOSED_BEFORE_FIRST_FRAME.find(message)?.let {
            return "relay stream: end · server · close code ${it.groupValues[1]} before the first frame"
        }
        CLOSED_BY_RELAY.find(message)?.let { return "relay stream: end · server · closed ${it.groupValues[1]}" }
        if (message == "Binding WebSocket ended without a close frame") return "relay stream: end · network · no close frame"
        WATCHDOG.find(message)?.let { return "relay stream: end · phone · watchdog ${it.groupValues[1]} s" }
        return null
    }
}
