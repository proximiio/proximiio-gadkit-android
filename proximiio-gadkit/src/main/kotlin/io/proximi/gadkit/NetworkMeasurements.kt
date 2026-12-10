package io.proximi.gadkit

import android.os.SystemClock
import io.proximi.sdk.blueiot.binding.BlueiotBindingDiagnostics
import io.proximi.sdk.blueiot.binding.BlueiotBindingState
import io.proximi.sdk.blueiot.binding.BlueiotWristbandBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.util.Locale
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

@ProximiGadAppApi
public object NetworkMeasurementSettings {
    /** The window of the position statistics, in seconds. */
    public const val WINDOW: Double = 60.0

    /** Two positions closer than this, in seconds, arrived in a burst. */
    public const val BURST_INTERVAL: Double = 0.05

    /** A longer time between two positions, in seconds, is a gap. */
    public const val GAP_INTERVAL: Double = 2.0

    /** Milliseconds between two response time requests. */
    public const val PROBE_INTERVAL_MILLIS: Long = 10_000L

    /** Milliseconds between two `network:` lines in the field log. */
    public const val LOG_INTERVAL_MILLIS: Long = 30_000L

    /** Response times kept per host. */
    public const val PROBES_KEPT: Int = 30

    /** Every this many response time requests, one more request opens a new connection and reports its parts. */
    public const val NEW_CONNECTION_EVERY: Int = 6

    /** Requests per host in the test on a button, and the milliseconds between two of them. */
    public const val TEST_REQUESTS: Int = 20
    public const val TEST_SPACING_MILLIS: Long = 100L
}

/** Statistics of the positions that arrived in the last `window` seconds. Pure; covered by tests. */
@ProximiGadAppApi
public class PositionLatencyStats {
    public data class Snapshot(
        public val count: Int = 0,
        public val perSecond: Double = 0.0,
        public val lastLatency: Double? = null,
        public val meanLatency: Double? = null,
        public val p95Latency: Double? = null,
        public val maxLatency: Double? = null,
        public val sinceLast: Double? = null,
        public val longestGap: Double? = null,
        public val gaps: Int = 0,
        public val bursts: Int = 0,
    )

    private class Sample(val arrival: Double, val latency: Double)

    private val samples = ArrayDeque<Sample>()

    public var total: Int = 0
        private set

    /** A position that arrived at [arrival] (seconds on any steady clock) with [latency]. */
    @Synchronized
    public fun add(arrival: Double, latency: Double, window: Double = NetworkMeasurementSettings.WINDOW) {
        samples.addLast(Sample(arrival, latency))
        total += 1
        samples.removeAll { it.arrival < arrival - window }
    }

    @Synchronized
    public fun snapshot(
        now: Double,
        window: Double = NetworkMeasurementSettings.WINDOW,
        burstInterval: Double = NetworkMeasurementSettings.BURST_INTERVAL,
        gapInterval: Double = NetworkMeasurementSettings.GAP_INTERVAL,
    ): Snapshot {
        val recent = samples.filter { it.arrival >= now - window }
        val sinceLast = samples.lastOrNull()?.let { now - it.arrival }
        val first = recent.firstOrNull() ?: return Snapshot(sinceLast = sinceLast)
        val last = recent.last()
        val span = maxOf(1.0, minOf(window, now - first.arrival))
        val latencies = recent.map { it.latency }.sorted()
        var longest = now - last.arrival
        var bursts = 0
        var gaps = 0
        recent.zipWithNext { previous, next ->
            val interval = next.arrival - previous.arrival
            longest = maxOf(longest, interval)
            if (interval < burstInterval) bursts += 1
            if (interval > gapInterval) gaps += 1
        }
        if (now - last.arrival > gapInterval) gaps += 1
        return Snapshot(
            count = recent.size,
            perSecond = recent.size / span,
            lastLatency = last.latency,
            meanLatency = latencies.sum() / latencies.size,
            p95Latency = latencies[minOf(latencies.size - 1, (latencies.size * 0.95).toInt())],
            maxLatency = latencies.last(),
            sinceLast = sinceLast,
            longestGap = longest,
            gaps = gaps,
            bursts = bursts,
        )
    }
}

/** One response time request. [seconds] is the time from the request to the whole answer; `null` when it failed. */
@ProximiGadAppApi
public data class NetworkProbeResult(val atMillis: Long, val seconds: Double? = null, val status: Int? = null, val error: String? = null)

/** The parts of one request on a new connection, in seconds. Pure; covered by tests. */
@ProximiGadAppApi
public data class ConnectionTiming(val dns: Double?, val connect: Double?, val tls: Double?, val firstByte: Double?, val httpVersion: String?) {
    /** "dns 5 · tcp 20 · tls 35 · first byte 40 ms · h2". */
    public val summary: String
        get() {
            fun part(name: String, value: Double?) = "$name ${value?.let { String.format(Locale.ROOT, "%.0f", it * 1000) } ?: "-"}"
            return listOf(part("dns", dns), part("tcp", connect), part("tls", tls), part("first byte", firstByte) + " ms", httpVersion ?: "-")
                .joinToString(" · ")
        }
}

/** The result of the test of several requests to one host: [times] in order, `null` for a failed one. Pure; covered by tests. */
@ProximiGadAppApi
public class NetworkTestResult(times: List<Double?>) {
    public val sent: Int = times.size
    private val answered = times.filterNotNull()
    public val lost: Int = sent - answered.size
    public val shortest: Double? = answered.minOrNull()
    public val longest: Double? = answered.maxOrNull()
    public val mean: Double? = answered.takeIf { it.isNotEmpty() }?.average()

    /** The mean difference between the times of two requests in a row. */
    public val jitter: Double? = answered.zipWithNext { a, b -> kotlin.math.abs(b - a) }.takeIf { it.isNotEmpty() }?.average()

    /** "20 sent, 1 lost (5 %) · min 30 avg 42 max 120 ms · jitter 8 ms". */
    public val summary: String
        get() {
            val loss = if (sent == 0) 0.0 else lost.toDouble() / sent * 100
            fun ms(value: Double?) = value?.let { String.format(Locale.ROOT, "%.0f", it * 1000) } ?: "-"
            return String.format(Locale.ROOT, "%d sent, %d lost (%.0f %%)", sent, lost, loss) +
                " · min ${ms(shortest)} avg ${ms(mean)} max ${ms(longest)} ms · jitter ${ms(jitter)} ms"
        }
}

/** The response times of one host. Immutable; [adding] returns the next one. Pure; covered by tests. */
@ProximiGadAppApi
public data class NetworkProbeHistory(val results: List<NetworkProbeResult> = emptyList(), val failures: Int = 0, val total: Int = 0) {
    public fun adding(result: NetworkProbeResult, kept: Int = NetworkMeasurementSettings.PROBES_KEPT): NetworkProbeHistory =
        NetworkProbeHistory((results + result).takeLast(kept), failures + if (result.seconds == null) 1 else 0, total + 1)

    public val last: NetworkProbeResult? get() = results.lastOrNull()
    public val mean: Double? get() = results.mapNotNull { it.seconds }.takeIf { it.isNotEmpty() }?.average()
    public val max: Double? get() = results.mapNotNull { it.seconds }.maxOrNull()

    /** "85 ms · HTTP 200 (avg 90 ms, max 140 ms, failed 0/12)", or the failure of the last request. */
    public val summary: String
        get() {
            val last = last ?: return "-"
            val now = last.seconds?.let { NetworkMeasurements.milliseconds(it) } ?: last.error ?: "failed"
            val status = last.status?.let { " · HTTP $it" }.orEmpty()
            val mean = mean
            val max = max
            if (mean == null || max == null) return "$now$status (failed $failures/$total)"
            return "$now$status (avg ${NetworkMeasurements.milliseconds(mean)}, max ${NetworkMeasurements.milliseconds(max)}, failed $failures/$total)"
        }
}

/**
 * The network measurements of the field log (Metis K-83, GADKit 1.88.1), moved from the Proximi GAD
 * app's network panel, a port of the iOS app's `NetworkPanel` (iOS build 2026111603, Metis K-5). While
 * the followed binding has a session (`Binding` or `Active`) and the field log is on, it:
 *
 * - counts the relay positions: latency (the phone's time at arrival minus the position's time,
 *   corrected by the relay clock offset when the relay sends `server_time`), positions per second, the
 *   time since the last position, the longest gap, positions that arrive in a burst;
 * - sends `GET <relay>/v1/meta` with the relay app token and `GET <Proximi.io API>` every 10 s, and
 *   once a minute one more request of each on a new connection, with the time of its parts;
 * - writes `network: positions …` every 30 s and `network connection: relay … · api …` once a minute,
 *   the text of the iOS app.
 *
 * The response times are the time of one request on a kept connection. The first request of a
 * connection also holds the DNS lookup and the TLS handshake. Without a known API URL (a host app
 * whose `ProximiMapView` has not been shown yet) the `api` parts are `-`. The network path at the end of
 * the 30 s line is the one of [NetworkFieldLog]; its changes are the `network:` lines of that object.
 *
 * [shared] is the one instance: `ProximiMap` and [FieldLog.startUploading] start it through
 * `BindingFieldLog`, unless [FieldLog.measuresNetwork] is `false`. The Proximi GAD app shows its
 * values in its test settings.
 */
@ProximiGadAppApi
public class NetworkMeasurements internal constructor() {
    public data class State(
        public val positions: PositionLatencyStats.Snapshot = PositionLatencyStats.Snapshot(),
        public val positionsTotal: Int = 0,
        public val diagnostics: BlueiotBindingDiagnostics? = null,
        public val bindingState: String = "-",
        public val relay: NetworkProbeHistory = NetworkProbeHistory(),
        public val api: NetworkProbeHistory = NetworkProbeHistory(),
        /** relay-api clock minus the phone clock, in seconds, from the last `/v1/meta` with `server_time`. */
        public val clockOffset: Double? = null,
        public val path: String = "-",
        public val relayHost: String = "-",
        public val apiHost: String = "-",
        /** `true` once the library follows a binding. The requests run while it has a session. */
        public val isRunning: Boolean = false,
        /** The parts of the last request on a new connection, per host. */
        public val relayConnection: ConnectionTiming? = null,
        public val apiConnection: ConnectionTiming? = null,
        public val relayTest: NetworkTestResult? = null,
        public val apiTest: NetworkTestResult? = null,
        public val isTesting: Boolean = false,
        public val marks: Int = 0,
    ) {
        /** The position latency with the relay clock offset applied. */
        public fun corrected(latency: Double?): Double? = latency?.let { it + (clockOffset ?: 0.0) }
    }

    private val mutableState = MutableStateFlow(State())
    public val state: StateFlow<State> = mutableState.asStateFlow()

    private val stats = PositionLatencyStats()
    private var probes = 0
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var followed: BlueiotWristbandBinding? = null
    private var followJobs: List<Job> = emptyList()
    private var sessionJobs: List<Job> = emptyList()

    private class Hosts(val metaUrl: URI, val relayToken: String)

    @Volatile
    private var hosts: Hosts? = null

    @Volatile
    private var apiUrl: URI? = null

    /** The Proximi.io API of the build, for the `api` parts. */
    internal fun useApi(url: URI) {
        apiUrl = url
        mutableState.update { it.copy(apiHost = url.host ?: "-") }
    }

    /**
     * Follows [binding] until another binding is followed; a second call with the same binding does
     * nothing. Does nothing while the field log is off or [FieldLog.measuresNetwork] is `false`.
     */
    @Synchronized
    internal fun follow(binding: BlueiotWristbandBinding) {
        if (!FieldLog.isEnabled || !FieldLog.measuresNetwork || followed === binding) return
        followed = binding
        followJobs.forEach { it.cancel() }
        setSession(false)
        val relayUrl = binding.configuration.relayURL.baseUrl
        hosts = Hosts(URI(relayUrl.scheme, relayUrl.authority, "/v1/meta", null, null), binding.configuration.appToken)
        mutableState.update { it.copy(relayHost = relayUrl.host ?: "-", isRunning = true) }
        followJobs = listOf(
            scope.launch {
                binding.positionProvider.samples().collect { sample ->
                    stats.add(uptime(), (System.currentTimeMillis() - sample.timestamp) / 1000.0)
                }
            },
            scope.launch {
                binding.stateChanges().collect { state ->
                    mutableState.update { it.copy(bindingState = state.toString()) }
                    setSession(state is BlueiotBindingState.Binding || state is BlueiotBindingState.Active)
                }
            },
            scope.launch {
                while (isActive) {
                    NetworkFieldLog.checkRoam()
                    val diagnostics = binding.diagnostics()
                    mutableState.update {
                        it.copy(diagnostics = diagnostics, positions = stats.snapshot(uptime()), positionsTotal = stats.total, path = NetworkFieldLog.pathText())
                    }
                    delay(1_000)
                }
            },
        )
    }

    /** Starts the requests and the 30 s line while the binding has a session, and stops them after it. */
    @Synchronized
    private fun setSession(hasSession: Boolean) {
        if (hasSession == sessionJobs.isNotEmpty()) return
        sessionJobs.forEach { it.cancel() }
        sessionJobs = emptyList()
        val hosts = hosts
        if (!hasSession || hosts == null) return
        sessionJobs = listOf(
            scope.launch {
                while (isActive) {
                    probe(hosts)
                    delay(NetworkMeasurementSettings.PROBE_INTERVAL_MILLIS)
                }
            },
            scope.launch {
                while (isActive) {
                    delay(NetworkMeasurementSettings.LOG_INTERVAL_MILLIS)
                    FieldLog.log(logLine(mutableState.value))
                }
            },
        )
    }

    private suspend fun probe(hosts: Hosts) = coroutineScope {
        val apiUrl = apiUrl
        val relayAnswer = async { request(hosts.metaUrl, hosts.relayToken) }
        val apiAnswer = apiUrl?.let { async { request(it, null) } }
        val (relayResult, body) = relayAnswer.await()
        val apiResult = apiAnswer?.await()?.first
        // The answer left the relay about half a round trip before it arrived.
        val offset = relayResult.seconds?.let { seconds ->
            body?.let { serverTimeMillis(it) }?.let { serverTime ->
                (serverTime - (relayResult.atMillis + seconds * 1000)) / 1000 + seconds / 2
            }
        }
        mutableState.update {
            it.copy(
                relay = it.relay.adding(relayResult),
                api = apiResult?.let { result -> it.api.adding(result) } ?: it.api,
                clockOffset = offset ?: it.clockOffset,
            )
        }
        // One round in `NEW_CONNECTION_EVERY` also opens a new connection, to measure its parts.
        val opensConnection = probes % NetworkMeasurementSettings.NEW_CONNECTION_EVERY == 0
        probes += 1
        if (opensConnection) {
            val relayParts = async { newConnection(hosts.metaUrl, hosts.relayToken) }
            val apiParts = apiUrl?.let { async { newConnection(it, null) } }
            val (relayTiming, relayError) = relayParts.await()
            val (apiTiming, apiError) = apiParts?.await() ?: (null to null)
            mutableState.update {
                it.copy(relayConnection = relayTiming ?: it.relayConnection, apiConnection = apiTiming ?: it.apiConnection)
            }
            FieldLog.log("network connection: relay ${relayTiming?.summary ?: relayError ?: "-"} · api ${apiTiming?.summary ?: apiError ?: "-"}")
        }
    }

    /** Sends `TEST_REQUESTS` requests to each host on a kept connection and reports loss and jitter. */
    public fun runTest() {
        val hosts = hosts ?: return
        if (mutableState.value.isTesting) return
        mutableState.update { it.copy(isTesting = true) }
        FieldLog.log("network test: started")
        val apiUrl = apiUrl
        scope.launch {
            val relayTimes = async { times(hosts.metaUrl, hosts.relayToken) }
            val apiTimes = apiUrl?.let { async { times(it, null) } }
            val relay = NetworkTestResult(relayTimes.await())
            val api = apiTimes?.let { NetworkTestResult(it.await()) }
            mutableState.update { it.copy(relayTest = relay, apiTest = api, isTesting = false) }
            FieldLog.log("network test: relay ${relay.summary} · api ${api?.summary ?: "-"} · ${mutableState.value.path}")
        }
    }

    /** Writes a `PROBLEM MARK` line with [note] and the current values. */
    public fun markProblem(note: String) {
        val marks = mutableState.updateAndGet { it.copy(marks = it.marks + 1) }.marks
        val text = note.trim()
        FieldLog.log("PROBLEM MARK $marks${if (text.isEmpty()) "" else ": $text"}")
        FieldLog.log(logLine(mutableState.value))
    }

    public companion object {
        /** The one instance. */
        public val shared: NetworkMeasurements = NetworkMeasurements()

        public fun milliseconds(seconds: Double): String = String.format(Locale.ROOT, "%.0f ms", seconds * 1000)

        public fun seconds(value: Double?): String = value?.let { String.format(Locale.ROOT, "%.2f s", it) } ?: "-"

        public fun offset(value: Double?): String = value?.let { String.format(Locale.ROOT, "%+.2f s", it) } ?: "unknown"

        /** The clock of the arrivals, in seconds. */
        private fun uptime(): Double = SystemClock.elapsedRealtime() / 1000.0

        /** One `GET`, off the main thread, so that a busy main thread does not add to the time. */
        private suspend fun request(url: URI, bearer: String?): Pair<NetworkProbeResult, String?> = withContext(Dispatchers.IO) {
            val at = System.currentTimeMillis()
            val began = System.nanoTime()
            var connection: HttpURLConnection? = null
            try {
                connection = url.toURL().openConnection() as HttpURLConnection
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.useCaches = false
                if (bearer != null) connection.setRequestProperty("Authorization", "Bearer $bearer")
                val status = connection.responseCode
                // The whole answer is read, so that the connection is kept for the next request.
                val body = (if (status >= 400) connection.errorStream else connection.inputStream)?.use { it.readBytes() }
                val seconds = (System.nanoTime() - began) / 1e9
                NetworkProbeResult(at, seconds, status) to body?.toString(Charsets.UTF_8)
            } catch (error: Exception) {
                connection?.disconnect()
                NetworkProbeResult(at, error = error.javaClass.simpleName) to null
            }
        }

        /** The times of `TEST_REQUESTS` requests in a row. The first one opens the connection and is left out. */
        private suspend fun times(url: URI, bearer: String?): List<Double?> {
            request(url, bearer)
            return List(NetworkMeasurementSettings.TEST_REQUESTS) {
                request(url, bearer).first.seconds.also { delay(NetworkMeasurementSettings.TEST_SPACING_MILLIS) }
            }
        }

        /**
         * One `GET` on a new socket, with the time of each part, or the name of the failure. The
         * request is HTTP/1.1 without a kept connection. The system may answer the DNS lookup from
         * its cache.
         */
        private suspend fun newConnection(url: URI, bearer: String?): Pair<ConnectionTiming?, String?> = withContext(Dispatchers.IO) {
            val isSecure = url.scheme.equals("https", ignoreCase = true)
            val host = url.host ?: return@withContext null to "no host"
            val port = if (url.port > 0) url.port else if (isSecure) 443 else 80
            var socket: Socket? = null
            try {
                fun since(from: Long) = (System.nanoTime() - from) / 1e9
                var mark = System.nanoTime()
                val address = InetAddress.getByName(host)
                val dns = since(mark)
                mark = System.nanoTime()
                val plain = Socket().also { socket = it }
                plain.soTimeout = 10_000
                plain.connect(InetSocketAddress(address, port), 10_000)
                val connect = since(mark)
                var tls: Double? = null
                var stream: Socket = plain
                if (isSecure) {
                    mark = System.nanoTime()
                    val secure = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(plain, host, port, true) as SSLSocket
                    socket = secure
                    secure.startHandshake()
                    tls = since(mark)
                    stream = secure
                }
                val path = (url.rawPath?.takeIf { it.isNotEmpty() } ?: "/") + (url.rawQuery?.let { "?$it" } ?: "")
                val head = buildString {
                    append("GET $path HTTP/1.1\r\nHost: $host\r\nAccept: */*\r\nConnection: close\r\n")
                    if (bearer != null) append("Authorization: Bearer $bearer\r\n")
                    append("\r\n")
                }
                mark = System.nanoTime()
                stream.getOutputStream().apply { write(head.toByteArray(Charsets.US_ASCII)) }.flush()
                if (stream.getInputStream().read() < 0) return@withContext null to "no answer"
                ConnectionTiming(dns, connect, tls, since(mark), "http/1.1") to null
            } catch (error: Exception) {
                null to error.javaClass.simpleName
            } finally {
                runCatching { socket?.close() }
            }
        }

        /** `server_time` (epoch ms) of a `/v1/meta` answer. Pure; covered by tests. */
        public fun serverTimeMillis(body: String): Double? = SERVER_TIME.find(body)?.groupValues?.get(1)?.toDoubleOrNull()

        private val SERVER_TIME = Regex(""""server_time"\s*:\s*(-?\d+(?:\.\d+)?)""")

        /** The text of a network path, as the iOS app's `NetworkPanelModel.describe`. Pure; covered by tests. */
        public fun describe(wifi: Boolean, cellular: Boolean, ethernet: Boolean, isExpensive: Boolean, isConstrained: Boolean): String {
            val parts = mutableListOf<String>()
            if (wifi) parts += "Wi-Fi"
            if (cellular) parts += "cellular"
            if (ethernet) parts += "ethernet"
            if (parts.isEmpty()) parts += "other"
            if (isExpensive) parts += "expensive"
            if (isConstrained) parts += "low data mode"
            return parts.joinToString(", ")
        }

        public fun logLine(state: State): String = logLine(
            state.positions, state.clockOffset,
            state.diagnostics?.let { StreamCounts(it.connections, it.reconnects, it.secondsSinceLastKeepAlive) },
            state.relay, state.api, state.path,
        )

        /** The stream numbers of the `network:` line. */
        public data class StreamCounts(val connections: Int, val reconnects: Int, val secondsSinceLastKeepAlive: Double?)

        /** The `network:` line of the field log, the same text as iOS. Pure; covered by tests. */
        public fun logLine(
            positions: PositionLatencyStats.Snapshot,
            clockOffset: Double?,
            stream: StreamCounts?,
            relay: NetworkProbeHistory,
            api: NetworkProbeHistory,
            path: String,
        ): String {
            val offset = clockOffset ?: 0.0
            fun latency(value: Double?) = value?.let { String.format(Locale.ROOT, "%.2f", it + offset) } ?: "-"
            val parts = mutableListOf(
                String.format(Locale.ROOT, "network: positions %.1f/s", positions.perSecond) +
                    " · latency ${latency(positions.lastLatency)} avg ${latency(positions.meanLatency)}" +
                    " p95 ${latency(positions.p95Latency)} max ${latency(positions.maxLatency)} s",
                "since last ${seconds(positions.sinceLast)} · longest gap ${seconds(positions.longestGap)}" +
                    " · gaps ${positions.gaps} · bursts ${positions.bursts}",
                "clock offset ${offset(clockOffset)}",
                "relay ${relay.summary}",
                "api ${api.summary}",
            )
            if (stream != null) {
                parts += "stream connections ${stream.connections} reconnects ${stream.reconnects} keep-alive ${seconds(stream.secondsSinceLastKeepAlive)}"
            }
            parts += path
            return parts.joinToString(" · ")
        }
    }
}
