package dev.itsricky.sockstether

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import dev.itsricky.sockstether.root.RootNat
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Root mode: real NAT between our Wi-Fi Direct network and the upstream (mobile data) network, so a
 * PC that joins the Wi-Fi just has a normal internet connection and needs no client app.
 * Follows the upstream network: if mobile data reconnects on another interface the rules are redone.
 */
class RootTether(
    ctx: Context,
    private val forceCellular: Boolean,
    private val onState: (RootStatus) -> Unit,
) {
    private val cm = ctx.applicationContext.getSystemService(ConnectivityManager::class.java)
    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "root-tether").apply { isDaemon = true } }

    @Volatile private var clientIface: String? = null
    @Volatile private var network: Network? = null
    @Volatile private var props: LinkProperties? = null
    @Volatile private var stopped = false
    private var applied: RootNat.Plan? = null
    private var prevForward: String? = null
    private var rootChecked = false
    private var proxy: DnsProxy? = null

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(n: Network) { network = n; props = cm.getLinkProperties(n); reapply() }
        override fun onLinkPropertiesChanged(n: Network, lp: LinkProperties) {
            if (n == network) { props = lp; reapply() }
        }
        override fun onLost(n: Network) {
            if (n == network) { network = null; props = null; reapply() }
        }
    }

    /** [p2pIface] is the Wi-Fi Direct interface name; call once the group exists. */
    fun start(p2pIface: String?) {
        clientIface = p2pIface?.takeIf { RootNat.validIface(it) }
        onState(RootStatus.Starting)
        proxy = DnsProxy(DnsProxy.PORT).takeIf { it.start() }
        try {
            if (forceCellular) {
                cm.requestNetwork(
                    NetworkRequest.Builder()
                        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                        .build(),
                    callback,
                )
            } else {
                cm.registerDefaultNetworkCallback(callback)
            }
        } catch (e: Exception) {
            onState(RootStatus.Failed("Couldn't watch the upstream network: ${e.message}"))
            return
        }
        reapply()
    }

    fun stop() {
        stopped = true
        runCatching { cm.unregisterNetworkCallback(callback) }
        runCatching { proxy?.stop() }
        val done = runCatching {
            exec.submit {
                if (applied != null || prevForward != null) {
                    val r = RootShell.run(RootNat.teardownScript(prevForward))
                    TetherState.log(if (r.ok) "Root NAT removed" else "Root NAT cleanup problem: ${r.output}")
                }
                applied = null
            }.get(8, TimeUnit.SECONDS)
        }
        if (done.isFailure) TetherState.log("Root NAT cleanup didn't finish in time")
        exec.shutdown()
    }

    private fun reapply() {
        if (stopped) return
        runCatching { exec.execute { if (!stopped) apply() } }
    }

    private fun apply() {
        if (!rootChecked) {
            if (!RootShell.hasRoot()) {
                onState(RootStatus.Failed("Root access unavailable. Grant superuser to SocksTether in your root manager (Magisk/KernelSU), then Stop and Start again."))
                stopped = true
                return
            }
            rootChecked = true
        }
        val p2p = clientIface
        if (p2p == null) { onState(RootStatus.Failed("The Wi-Fi Direct interface name is unknown.")); return }
        val lp = props
        val base = lp?.interfaceName
        if (lp == null || base == null) {
            if (applied != null) {
                RootShell.run(RootNat.teardownScript(null))
                applied = null
                TetherState.log("Upstream network lost; root NAT paused")
            }
            onState(RootStatus.Waiting("Waiting for ${if (forceCellular) "mobile data" else "an internet connection"}…"))
            return
        }
        val clientAddr = waitForAddress(p2p)
        if (clientAddr == null) { onState(RootStatus.Failed("The hotspot interface $p2p has no IPv4 address.")); return }
        val index = runCatching { NetworkInterface.getByName(base)?.index }.getOrNull()
        if (index == null) { onState(RootStatus.Failed("Couldn't find upstream interface $base.")); return }

        // On IPv6-only mobile data Android adds a stacked CLAT interface that carries the IPv4 side.
        val clat = "v4-$base"
        val out = if (runCatching { NetworkInterface.getByName(clat)?.isUp }.getOrNull() == true) clat else base
        val dns = (lp.dnsServers.filterIsInstance<Inet4Address>().firstOrNull()?.hostAddress)
            ?.takeIf { RootNat.validIpv4(it) } ?: RootNat.FALLBACK_DNS
        val plan = RootNat.Plan(
            clientIface = p2p,
            subnet = RootNat.subnetOf(clientAddr.first.address, clientAddr.second),
            outIface = out,
            tableIface = base,
            tableIfaceIndex = index,
            dnsServer = dns,
            dnsProxy = proxy?.let { "${clientAddr.first.hostAddress}:${DnsProxy.PORT}" },
        )
        proxy?.let { it.upstream = java.net.InetAddress.getByName(dns); it.network = network }
        if (plan == applied) return

        val script = try { RootNat.setupScript(plan) } catch (e: IllegalArgumentException) {
            onState(RootStatus.Failed(e.message ?: "Invalid network details.")); return
        }
        val r = RootShell.run(script)
        r.output.lineSequence().firstOrNull { it.startsWith("PREV_FWD=") }?.removePrefix("PREV_FWD=")?.trim()?.let {
            if (prevForward == null) prevForward = it
        }
        if (r.ok && r.output.lineSequence().any { it == "OK" }) {
            applied = plan
            TetherState.log("Root NAT on: $p2p → $out (DNS ${plan.dnsServer})")
            if ("TTL_FIX=no" in r.output) TetherState.log("TTL stamping unavailable on this kernel; packets keep their forwarded TTL")
            onState(RootStatus.On(out, plan.subnet))
        } else {
            applied = null
            val why = r.output.lineSequence().lastOrNull { it.startsWith("FAIL") } ?: r.output.ifBlank { "exit code ${r.code}" }
            TetherState.log("Root NAT failed: $why")
            onState(RootStatus.Failed("Root setup failed: $why"))
        }
    }

    /** The group's address can show up a moment after the group itself; wait briefly. */
    private fun waitForAddress(iface: String): Pair<Inet4Address, Int>? {
        repeat(20) {
            if (stopped) return null
            val ia = runCatching { NetworkInterface.getByName(iface)?.interfaceAddresses }.getOrNull()
                ?.firstOrNull { it.address is Inet4Address }
            if (ia != null) return (ia.address as Inet4Address) to ia.networkPrefixLength.toInt()
            Thread.sleep(500)
        }
        return null
    }
}
