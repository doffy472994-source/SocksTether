package dev.itsricky.sockstether

import android.net.Network
import dev.itsricky.sockstether.root.Dns
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.Executors

/**
 * A small DNS forwarder for the hotspot's devices. Root mode points their UDP DNS here. It notes which
 * device asked for which name (for the Requests screen), answers "no such name" for blocked devices and,
 * if ad blocking is on, for known ad and tracker domains, and passes everything else to the real resolver.
 */
class DnsProxy(private val port: Int) {
    @Volatile var upstream: InetAddress = InetAddress.getByName("1.1.1.1")
    @Volatile var network: Network? = null
    private var sock: DatagramSocket? = null
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "dns-proxy").apply { isDaemon = true } }

    fun start(): Boolean {
        val s = try { DatagramSocket(port) } catch (e: Exception) { TetherState.log("DNS forwarder couldn't start on port $port: ${e.message}"); return false }
        sock = s
        Thread({
            val buf = ByteArray(1500)
            while (!s.isClosed) {
                val p = DatagramPacket(buf, buf.size)
                try { s.receive(p) } catch (e: Exception) { break }
                val data = p.data.copyOf(p.length)
                val from = p.address; val fromPort = p.port
                pool.execute { runCatching { handle(s, data, from, fromPort) } }
            }
        }, "dns-proxy-rx").apply { isDaemon = true }.start()
        TetherState.log("DNS forwarder on port $port")
        return true
    }

    private fun handle(s: DatagramSocket, data: ByteArray, from: InetAddress, fromPort: Int) {
        val q = Dns.parseQuestion(data)
        if (q != null) {
            val ip = from.hostAddress ?: ""
            val blocked = ip in Devices.blockedIps || (Devices.adblock && Dns.isAd(q.name))
            if (q.type == 1 || q.type == 28 || q.type == 65) Devices.log.record(ip, q.name, blocked)
            if (blocked) {
                val r = Dns.nxdomain(data, q)
                s.send(DatagramPacket(r, r.size, from, fromPort))
                return
            }
        }
        DatagramSocket().use { out ->
            network?.bindSocket(out)
            out.soTimeout = 3000
            out.send(DatagramPacket(data, data.size, upstream, 53))
            val buf = ByteArray(4096)
            val resp = DatagramPacket(buf, buf.size)
            out.receive(resp)
            s.send(DatagramPacket(buf, resp.length, from, fromPort))
        }
    }

    fun stop() {
        runCatching { sock?.close() }
        pool.shutdownNow()
    }

    companion object { const val PORT = 5353 }
}
