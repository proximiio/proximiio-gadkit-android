package io.proximi.gadkit

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import androidx.core.content.ContextCompat
import java.util.Locale

/**
 * The network of the phone in the field log, for infra's Wi-Fi coverage map of the museum (Metis
 * T-1936, GADKit 1.85.0, as iOS):
 *
 *     network: wifi|cellular|wired|other|none · expensive <bool> · constrained <bool>
 *
 * when the field log starts, when the log of a binding starts ([logCurrent]) and at every change of
 * one of the three values, so a log can hold the same line twice in a row (as iOS). The parts that
 * [BindingFieldLog][io.proximi.gadkit.wristband.BindingFieldLog] appends to each `relay position:`
 * line are [positionParts]:
 *
 *     · net wifi · wifi rssi <dBm> · bssid <aa:bb:cc:dd:ee:ff>
 *
 * The type is the first of Wi-Fi, cellular and Ethernet that the default network has, else `other`
 * (a VPN over Wi-Fi is `wifi`, as on iOS); `none` without a default network. `expensive` is a metered
 * network, `constrained` is Data Saver. RSSI and BSSID are Android only, read when the line is
 * written. The BSSID is the address of the museum's access point (the operator agreed on 2026-12-05);
 * without the location permission or with location off Android hides it and the part is `bssid -`.
 * The SSID is not logged.
 */
internal object NetworkFieldLog {
    /** The type of the default network, in the words of the line. */
    enum class Kind(val word: String) { WIFI("wifi"), CELLULAR("cellular"), WIRED("wired"), OTHER("other"), NONE("none") }

    /** The values of the `network:` line. */
    data class Path(val kind: Kind, val expensive: Boolean, val constrained: Boolean)

    /** The RSSI Android gives when it does not know it (`WifiInfo.INVALID_RSSI`, not public). */
    private const val INVALID_RSSI = -127

    /** The BSSID Android gives without the location permission. */
    private const val HIDDEN_BSSID = "02:00:00:00:00:00"

    @Volatile
    private var path: Path? = null
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var dataSaverReceiver: BroadcastReceiver? = null
    @Suppress("StaticFieldLeak") // The application context.
    private var context: Context? = null

    /** The kind of a network that has these transports, or `none` without a network. */
    fun kind(hasNetwork: Boolean, wifi: Boolean, cellular: Boolean, ethernet: Boolean): Kind = when {
        !hasNetwork -> Kind.NONE
        wifi -> Kind.WIFI
        cellular -> Kind.CELLULAR
        ethernet -> Kind.WIRED
        else -> Kind.OTHER
    }

    /** "network: wifi · expensive false · constrained false". */
    fun line(path: Path): String = "network: ${path.kind.word} · expensive ${path.expensive} · constrained ${path.constrained}"

    /**
     * The parts after `age` in a `relay position:` line: " · net <kind>", and on Wi-Fi
     * " · wifi rssi <dBm|-> · bssid <address|->". Empty before the field log started.
     */
    fun positionParts(kind: Kind?, rssi: Int?, bssid: String?): String {
        kind ?: return ""
        if (kind != Kind.WIFI) return " · net ${kind.word}"
        val signal = rssi?.takeIf { it != INVALID_RSSI }?.toString() ?: "-"
        val address = bssid?.lowercase(Locale.ROOT)?.takeIf { it != HIDDEN_BSSID && it.isNotBlank() } ?: "-"
        return " · net wifi · wifi rssi $signal · bssid $address"
    }

    /** [positionParts] of the network now. */
    fun positionParts(): String {
        val kind = path?.kind ?: return ""
        if (kind != Kind.WIFI) return positionParts(kind, null, null)
        val wifi = context?.applicationContext?.getSystemService(WifiManager::class.java)
        // `connectionInfo` is deprecated since API 31 for apps that also want the network's
        // capabilities; it still gives the RSSI, and the BSSID with the location permission, on
        // every API level of the library (26 and later).
        @Suppress("DEPRECATION")
        val info = runCatching { wifi?.connectionInfo }.getOrNull()
        return positionParts(kind, info?.rssi, info?.bssid)
    }

    /**
     * Follows the default network and writes the `network:` line now and at each change. A second
     * call does nothing. Called by [FieldLog.start].
     */
    @Synchronized
    fun start(context: Context) {
        if (callback != null) return
        val app = context.applicationContext
        val manager = app.getSystemService(ConnectivityManager::class.java) ?: return
        this.context = app
        update(manager, manager.activeNetwork?.let { runCatching { manager.getNetworkCapabilities(it) }.getOrNull() }, hasNetwork = manager.activeNetwork != null)
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                update(manager, capabilities, hasNetwork = true)
            }

            override fun onLost(network: Network) {
                update(manager, null, hasNetwork = false)
            }
        }
        runCatching { manager.registerDefaultNetworkCallback(networkCallback) }
            .onSuccess { callback = networkCallback }
            .onFailure { FieldLog.log("network log: not followed · ${it.javaClass.simpleName}") }
        // Data Saver turned on or off: the `constrained` value.
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val active = manager.activeNetwork
                update(manager, active?.let { runCatching { manager.getNetworkCapabilities(it) }.getOrNull() }, hasNetwork = active != null)
            }
        }
        runCatching {
            ContextCompat.registerReceiver(app, receiver, IntentFilter(ConnectivityManager.ACTION_RESTRICT_BACKGROUND_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        }.onSuccess { dataSaverReceiver = receiver }
    }

    /** Writes the `network:` line of the network now, when the log follows a binding (iOS 1.85.0). */
    fun logCurrent() {
        path?.let { FieldLog.log(line(it)) }
    }

    /** Writes the `network:` line when a value changed. */
    @Synchronized
    private fun update(manager: ConnectivityManager, capabilities: NetworkCapabilities?, hasNetwork: Boolean) {
        val next = Path(
            kind = kind(
                hasNetwork = hasNetwork && capabilities != null,
                wifi = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true,
                cellular = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true,
                ethernet = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true,
            ),
            expensive = capabilities != null && !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            constrained = manager.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED,
        )
        if (next == path) return
        path = next
        FieldLog.log(line(next))
    }
}
