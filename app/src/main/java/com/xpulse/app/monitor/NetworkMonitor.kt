package com.xpulse.app.monitor

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import com.xpulse.app.core.LatencyResult
import com.xpulse.app.core.NetInfo
import java.net.InetSocketAddress
import java.net.Socket

class NetworkMonitor(ctx: Context) {
    private val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun read(latencies: List<LatencyResult>): NetInfo {
        val net: Network? = cm.activeNetwork
        val caps = if (net != null) cm.getNetworkCapabilities(net) else null
        val lp = if (net != null) cm.getLinkProperties(net) else null

        val vpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true || anyVpn()
        val transport = if (caps == null) "Yok" else transportName(caps, vpn)

        var underlying: String? = null
        if (vpn) {
            underlying = underlyingTransport(caps, net)
        }

        val route = lp?.routes?.firstOrNull { it.isDefaultRoute }
        val routeText = if (route != null) {
            "${route.gateway?.hostAddress ?: "on-link"} → ${lp?.interfaceName ?: "?"}"
        } else {
            null
        }

        val rssi = if (Build.VERSION.SDK_INT >= 29 && caps != null) {
            val s = caps.signalStrength
            if (s == NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED) null else s
        } else {
            null
        }

        val okMs = latencies.mapNotNull { it.ms }.sorted()
        val median = if (okMs.isEmpty()) null else okMs[okMs.size / 2]

        return NetInfo(
            connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
            transport = transport,
            vpnActive = vpn,
            underlying = underlying,
            iface = lp?.interfaceName,
            dns = lp?.dnsServers?.map { it.hostAddress ?: "?" } ?: emptyList(),
            defaultRoute = routeText,
            mtu = if (Build.VERSION.SDK_INT >= 29) lp?.mtu?.takeIf { it > 0 } else null,
            downKbps = caps?.linkDownstreamBandwidthKbps?.takeIf { it > 0 },
            upKbps = caps?.linkUpstreamBandwidthKbps?.takeIf { it > 0 },
            rssi = rssi,
            latencies = latencies,
            latencyMedianMs = median
        )
    }

    @Suppress("DEPRECATION")
    private fun anyVpn(): Boolean {
        return try {
            cm.allNetworks.any { n ->
                cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
        } catch (e: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun underlyingTransport(vpnCaps: NetworkCapabilities?, active: Network?): String? {
        try {
            // NetworkCapabilities.getUnderlyingNetworks() is not public API, so the underlying link is
            // inferred: the first non-VPN network that has internet access.
            for (n in cm.allNetworks) {
                if (n == active) continue
                val c = cm.getNetworkCapabilities(n) ?: continue
                if (c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                if (c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return transportName(c, false)
            }
        } catch (e: Exception) {
            // fall through
        }
        return null
    }

    private fun transportName(c: NetworkCapabilities, vpn: Boolean): String = when {
        vpn -> "VPN"
        c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobil veri"
        c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        c.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "Bluetooth"
        else -> "Diğer"
    }

    companion object {
        val DEFAULT_TARGETS = listOf(
            Pair("1.1.1.1", 443),
            Pair("8.8.8.8", 443),
            Pair("www.roblox.com", 443)
        )

        /** TCP connect time. Blocking; call from a background thread. */
        fun tcpConnect(host: String, port: Int, timeoutMs: Int = 1500): LatencyResult {
            val label = "$host:$port"
            return try {
                val addr = InetSocketAddress(host, port)
                if (addr.isUnresolved) {
                    LatencyResult(label, null, "DNS çözülemedi")
                } else {
                    val t0 = System.nanoTime()
                    Socket().use { it.connect(addr, timeoutMs) }
                    LatencyResult(label, (System.nanoTime() - t0) / 1_000_000f, null)
                }
            } catch (e: Exception) {
                LatencyResult(label, null, e.javaClass.simpleName)
            }
        }
    }
}
