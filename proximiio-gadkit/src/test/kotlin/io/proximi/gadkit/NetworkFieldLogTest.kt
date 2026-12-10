package io.proximi.gadkit

import io.proximi.gadkit.NetworkFieldLog.Kind
import io.proximi.gadkit.NetworkFieldLog.Path
import io.proximi.gadkit.NetworkFieldLog.WifiPoint
import io.proximi.gadkit.wristband.BindingFieldLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The network lines of the field log (Metis T-1936, 1.85.0; K-83, 1.88.1), in the words infra's parser reads. */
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
    fun theNetworkLineHasTheTypeAndThreeFlags() {
        assertEquals(
            "network: wifi · expensive false · constrained false · validated true",
            NetworkFieldLog.line(Path(Kind.WIFI, expensive = false, constrained = false, validated = true)),
        )
        assertEquals(
            "network: cellular · expensive true · constrained true · validated true",
            NetworkFieldLog.line(Path(Kind.CELLULAR, expensive = true, constrained = true, validated = true)),
        )
        assertEquals("network: none · expensive false · constrained false · validated false", NetworkFieldLog.line(Path(Kind.NONE, expensive = false, constrained = false)))
    }

    /** A Wi-Fi without internet (1.88.1, Metis K-83). */
    @Test
    fun aWifiWithoutInternetIsNotValidated() {
        assertEquals(
            "network: wifi · expensive false · constrained false · validated false",
            NetworkFieldLog.line(Path(Kind.WIFI, expensive = false, constrained = false, validated = false)),
        )
    }

    @Test
    fun aNewAccessPointIsARoamByBssid() {
        val before = WifiPoint("aa:bb:cc:dd:ee:01", 5180, -60)
        assertEquals("network: wifi roam · by bssid · 5500 MHz · rssi -55", NetworkFieldLog.roamLine(before, WifiPoint("aa:bb:cc:dd:ee:02", 5500, -55)))
        // The same channel: seen only through the BSSID.
        assertEquals("network: wifi roam · by bssid · 5180 MHz · rssi -70", NetworkFieldLog.roamLine(before, WifiPoint("aa:bb:cc:dd:ee:02", 5180, -70)))
        // The same access point on another band of the same radio is not a roam.
        assertNull(NetworkFieldLog.roamLine(before, WifiPoint("aa:bb:cc:dd:ee:01", 2412, -50)))
    }

    @Test
    fun withoutTheBssidARoamIsANewChannel() {
        val before = WifiPoint(null, 5180, -60)
        assertEquals("network: wifi roam · by channel · 5500 MHz · rssi -58", NetworkFieldLog.roamLine(before, WifiPoint(null, 5500, -58)))
        assertNull(NetworkFieldLog.roamLine(before, WifiPoint(null, 5180, -75)))
        assertEquals("network: wifi roam · by channel · 2437 MHz · rssi -", NetworkFieldLog.roamLine(before, WifiPoint(null, 2437, null)))
        assertNull(NetworkFieldLog.roamLine(before, WifiPoint(null, null, -60)))
    }

    @Test
    fun theFirstAccessPointIsNoRoam() {
        assertNull(NetworkFieldLog.roamLine(null, WifiPoint("aa:bb:cc:dd:ee:01", 5180, -60)))
    }

    @Test
    fun aHiddenBssidAndAnUnknownRssiAreCleaned() {
        assertEquals(WifiPoint(null, 5180, null), NetworkFieldLog.cleaned(WifiPoint("02:00:00:00:00:00", 5180, -127)))
        assertEquals(WifiPoint("aa:bb:cc:dd:ee:ff", null, -61), NetworkFieldLog.cleaned(WifiPoint("AA:BB:CC:DD:EE:FF", -1, -61)))
    }

    @Test
    fun thePathTextOfThePanel() {
        assertEquals("-", NetworkFieldLog.pathText(null))
        assertEquals("no network", NetworkFieldLog.pathText(Path(Kind.NONE, expensive = false, constrained = false)))
        assertEquals("Wi-Fi", NetworkFieldLog.pathText(Path(Kind.WIFI, expensive = false, constrained = false, validated = true)))
        assertEquals("cellular, expensive, low data mode", NetworkFieldLog.pathText(Path(Kind.CELLULAR, expensive = true, constrained = true)))
        assertEquals("ethernet", NetworkFieldLog.pathText(Path(Kind.WIRED, expensive = false, constrained = false)))
        assertEquals("other", NetworkFieldLog.pathText(Path(Kind.OTHER, expensive = false, constrained = false)))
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
