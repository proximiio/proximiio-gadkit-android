package io.proximi.gadkit

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The iOS app's `NetworkPanelTests` (build 2026111603), moved from the Proximi GAD app (1.88.1, Metis K-83). */
@OptIn(ProximiGadAppApi::class)
class NetworkMeasurementsTest {
    private fun assertNear(expected: Double, actual: Double?, tolerance: Double = 0.001) {
        assertTrue(actual != null && abs(actual - expected) < tolerance, "expected $expected, got $actual")
    }

    @Test
    fun thePositionStatisticsCoverTheWindow() {
        val stats = PositionLatencyStats()
        // Four positions a second for 10 s, each 0.3 s late; the last one 1.5 s late.
        for (index in 0 until 40) stats.add(arrival = 100 + index * 0.25, latency = if (index == 39) 1.5 else 0.3)
        val snapshot = stats.snapshot(now = 110.0)
        assertEquals(40, snapshot.count)
        assertNear(4.0, snapshot.perSecond, 0.01)
        assertEquals(1.5, snapshot.lastLatency)
        assertEquals(1.5, snapshot.maxLatency)
        assertNear(0.33, snapshot.meanLatency)
        assertEquals(0, snapshot.gaps)
        assertEquals(0, snapshot.bursts)
        assertNear(0.25, snapshot.sinceLast)
    }

    @Test
    fun aGapAndABurstAreCounted() {
        val stats = PositionLatencyStats()
        stats.add(arrival = 10.0, latency = 0.3)
        // 5 s without a position, then three positions at once.
        stats.add(arrival = 15.0, latency = 4.8)
        stats.add(arrival = 15.01, latency = 4.5)
        stats.add(arrival = 15.02, latency = 4.3)
        val snapshot = stats.snapshot(now = 15.5)
        assertEquals(1, snapshot.gaps)
        assertEquals(2, snapshot.bursts)
        assertEquals(5.0, snapshot.longestGap)
    }

    @Test
    fun theTimeSinceTheLastPositionIsAGap() {
        val stats = PositionLatencyStats()
        stats.add(arrival = 10.0, latency = 0.3)
        stats.add(arrival = 10.25, latency = 0.3)
        val snapshot = stats.snapshot(now = 20.25)
        assertEquals(1, snapshot.gaps)
        assertEquals(10.0, snapshot.longestGap)
        assertEquals(10.0, snapshot.sinceLast)
    }

    @Test
    fun positionsOlderThanTheWindowAreLeftOut() {
        val stats = PositionLatencyStats()
        stats.add(arrival = 0.0, latency = 9.0)
        stats.add(arrival = 100.0, latency = 0.2)
        val snapshot = stats.snapshot(now = 100.1)
        assertEquals(1, snapshot.count)
        assertEquals(0.2, snapshot.maxLatency)
        assertEquals(2, stats.total)
    }

    @Test
    fun theProbeHistoryCountsFailures() {
        var history = NetworkProbeHistory()
        history = history.adding(NetworkProbeResult(0, seconds = 0.1, status = 200))
        history = history.adding(NetworkProbeResult(0, seconds = 0.3, status = 200))
        history = history.adding(NetworkProbeResult(0, error = "SocketTimeoutException"))
        assertEquals(1, history.failures)
        assertEquals(3, history.total)
        assertNear(0.2, history.mean, 0.0001)
        assertEquals(0.3, history.max)
        assertEquals("SocketTimeoutException (avg 200 ms, max 300 ms, failed 1/3)", history.summary)
        repeat(40) { history = history.adding(NetworkProbeResult(0, seconds = 0.1, status = 200)) }
        assertEquals(NetworkMeasurementSettings.PROBES_KEPT, history.results.size)
        assertEquals(43, history.total)
        assertEquals("100 ms · HTTP 200 (avg 100 ms, max 100 ms, failed 1/43)", history.summary)
    }

    @Test
    fun theRelayTimeIsReadFromTheMetaAnswer() {
        assertEquals(1_794_822_000_500.0, NetworkMeasurements.serverTimeMillis("""{"api_version":"0.22.0","server_time":1794822000500}"""))
        assertEquals(1_794_822_000_500.0, NetworkMeasurements.serverTimeMillis("""{"server_time" : 1794822000500, "app_logs": true}"""))
        assertNull(NetworkMeasurements.serverTimeMillis("{}"))
        assertNull(NetworkMeasurements.serverTimeMillis("""{"server_time":null}"""))
    }

    @Test
    fun theLogLineAppliesTheClockOffset() {
        val positions = PositionLatencyStats.Snapshot(perSecond = 4.0, lastLatency = 0.3, meanLatency = 0.3, p95Latency = 0.4, maxLatency = 0.5)
        val line = NetworkMeasurements.logLine(positions, clockOffset = 0.1, stream = null, relay = NetworkProbeHistory(), api = NetworkProbeHistory(), path = "Wi-Fi")
        assertTrue(line.startsWith("network: positions 4.0/s · latency 0.40 avg 0.40 p95 0.50 max 0.60 s"), line)
        assertTrue("clock offset +0.10 s" in line, line)
        assertTrue(line.endsWith("· Wi-Fi"), line)
    }

    /** The whole line, as the example in the iOS note (Metis T-1806). */
    @Test
    fun theLogLineHasTheTextOfIos() {
        val positions = PositionLatencyStats.Snapshot(
            count = 234, perSecond = 3.9, lastLatency = 0.23, meanLatency = 0.25, p95Latency = 0.37, maxLatency = 0.82,
            sinceLast = 0.21, longestGap = 1.2, gaps = 0, bursts = 0,
        )
        var relay = NetworkProbeHistory()
        var api = NetworkProbeHistory()
        listOf(0.039 to 0.038, 0.198 to 0.211, 0.039 to 0.039).forEach { (relayTime, apiTime) ->
            relay = relay.adding(NetworkProbeResult(0, relayTime, 200))
            api = api.adding(NetworkProbeResult(0, apiTime, 200))
        }
        val line = NetworkMeasurements.logLine(
            positions, clockOffset = 0.08, stream = NetworkMeasurements.Companion.StreamCounts(1, 0, 0.2), relay = relay, api = api, path = "Wi-Fi",
        )
        assertEquals(
            "network: positions 3.9/s · latency 0.31 avg 0.33 p95 0.45 max 0.90 s · since last 0.21 s · longest gap 1.20 s · gaps 0 · bursts 0" +
                " · clock offset +0.08 s · relay 39 ms · HTTP 200 (avg 92 ms, max 198 ms, failed 0/3)" +
                " · api 39 ms · HTTP 200 (avg 96 ms, max 211 ms, failed 0/3) · stream connections 1 reconnects 0 keep-alive 0.20 s · Wi-Fi",
            line,
        )
    }

    @Test
    fun theTestCountsLossAndJitter() {
        val result = NetworkTestResult(listOf(0.030, 0.050, null, 0.040, 0.040))
        assertEquals(5, result.sent)
        assertEquals(1, result.lost)
        assertEquals(0.030, result.shortest)
        assertEquals(0.050, result.longest)
        assertNear(0.040, result.mean, 0.0001)
        // |50 − 30|, |40 − 50|, |40 − 40| = 20, 10, 0 ms.
        assertNear(0.010, result.jitter, 0.0001)
        assertEquals("5 sent, 1 lost (20 %) · min 30 avg 40 max 50 ms · jitter 10 ms", result.summary)
    }

    @Test
    fun aTestWithoutAnAnswerHasNoTimes() {
        val result = NetworkTestResult(listOf(null, null))
        assertEquals(2, result.lost)
        assertNull(result.mean)
        assertEquals("2 sent, 2 lost (100 %) · min - avg - max - ms · jitter - ms", result.summary)
    }

    @Test
    fun theConnectionPartsAreListedInMilliseconds() {
        val timing = ConnectionTiming(dns = 0.005, connect = 0.020, tls = 0.035, firstByte = 0.040, httpVersion = "h2")
        assertEquals("dns 5 · tcp 20 · tls 35 · first byte 40 ms · h2", timing.summary)
        val reused = ConnectionTiming(dns = null, connect = null, tls = null, firstByte = 0.040, httpVersion = null)
        assertEquals("dns - · tcp - · tls - · first byte 40 ms · -", reused.summary)
    }

    @Test
    fun theNetworkPathNamesItsInterfaces() {
        assertEquals("Wi-Fi", NetworkMeasurements.describe(wifi = true, cellular = false, ethernet = false, isExpensive = false, isConstrained = false))
        assertEquals("cellular, expensive, low data mode", NetworkMeasurements.describe(false, true, false, isExpensive = true, isConstrained = true))
        assertEquals("other", NetworkMeasurements.describe(false, false, false, isExpensive = false, isConstrained = false))
    }
}
