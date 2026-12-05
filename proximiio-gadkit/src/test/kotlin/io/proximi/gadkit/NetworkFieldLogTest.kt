package io.proximi.gadkit

import io.proximi.gadkit.NetworkFieldLog.Kind
import io.proximi.gadkit.NetworkFieldLog.Path
import io.proximi.gadkit.wristband.BindingFieldLog
import org.junit.Assert.assertEquals
import org.junit.Test

/** The network lines of the field log (Metis T-1936, 1.85.0), in the words infra's parser reads. */
class NetworkFieldLogTest {
    @Test
    fun theKindIsTheFirstOfWifiCellularAndEthernet() {
        assertEquals(Kind.NONE, NetworkFieldLog.kind(hasNetwork = false, wifi = true, cellular = false, ethernet = false))
        assertEquals(Kind.WIFI, NetworkFieldLog.kind(hasNetwork = true, wifi = true, cellular = true, ethernet = true))
        assertEquals(Kind.CELLULAR, NetworkFieldLog.kind(hasNetwork = true, wifi = false, cellular = true, ethernet = true))
        assertEquals(Kind.WIRED, NetworkFieldLog.kind(hasNetwork = true, wifi = false, cellular = false, ethernet = true))
        // A VPN without a known transport, Bluetooth tethering and the like.
        assertEquals(Kind.OTHER, NetworkFieldLog.kind(hasNetwork = true, wifi = false, cellular = false, ethernet = false))
    }

    @Test
    fun theNetworkLineHasTheTypeAndTwoFlags() {
        assertEquals("network: wifi · expensive false · constrained false", NetworkFieldLog.line(Path(Kind.WIFI, expensive = false, constrained = false)))
        assertEquals("network: cellular · expensive true · constrained true", NetworkFieldLog.line(Path(Kind.CELLULAR, expensive = true, constrained = true)))
        assertEquals("network: none · expensive false · constrained false", NetworkFieldLog.line(Path(Kind.NONE, expensive = false, constrained = false)))
    }

    @Test
    fun onWifiThePositionPartsHaveTheRssiAndTheAccessPoint() {
        assertEquals(" · net wifi · wifi rssi -61 · bssid aa:bb:cc:dd:ee:ff", NetworkFieldLog.positionParts(Kind.WIFI, -61, "AA:BB:CC:DD:EE:FF"))
    }

    @Test
    fun anUnknownRssiOrAHiddenAccessPointIsADash() {
        assertEquals(" · net wifi · wifi rssi - · bssid -", NetworkFieldLog.positionParts(Kind.WIFI, -127, "02:00:00:00:00:00"))
        assertEquals(" · net wifi · wifi rssi - · bssid -", NetworkFieldLog.positionParts(Kind.WIFI, null, null))
    }

    @Test
    fun offWifiThePositionPartsHaveTheTypeOnly() {
        assertEquals(" · net cellular", NetworkFieldLog.positionParts(Kind.CELLULAR, -61, "aa:bb:cc:dd:ee:ff"))
        assertEquals(" · net none", NetworkFieldLog.positionParts(Kind.NONE, null, null))
        assertEquals("", NetworkFieldLog.positionParts(null, null, null))
    }

    @Test
    fun theNetworkPartsComeAfterTheAge() {
        assertEquals(
            "relay position: ts 1794822000500 · age 320 · net wifi · wifi rssi -61 · bssid aa:bb:cc:dd:ee:ff",
            BindingFieldLog.positionLine(1_794_822_000_500, 1_794_822_000_820, NetworkFieldLog.positionParts(Kind.WIFI, -61, "aa:bb:cc:dd:ee:ff")),
        )
        assertEquals(
            "relay position: ts 1794822000500 · age 320 · net cellular",
            BindingFieldLog.positionLine(1_794_822_000_500, 1_794_822_000_820, NetworkFieldLog.positionParts(Kind.CELLULAR, null, null)),
        )
    }
}
