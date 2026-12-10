package dev.itsricky.sockstether.root

import kotlin.math.max
import kotlin.math.min

/**
 * "Optimization mode": smart traffic priority for the devices on our hotspot (root mode only).
 *
 * Every few seconds it looks at what each connected device is doing and sorts it into
 *  - GAME: little data, but many small packets, mostly UDP (games, voice calls). Needs low ping.
 *  - BULK: a big download or upload. Needs raw speed.
 * If nobody is gaming, nothing is limited: downloads get everything the link has.
 * If someone is gaming while somebody else downloads, the downloader is held to a share of the link's
 * recent peak speed. That keeps the mobile-data queue short, which is what keeps ping low. The share
 * adjusts itself from a live ping to the internet: ping climbing means squeeze more, ping calm means ease off.
 *
 * Everything here is Android-free so it can be unit tested. The limits are plain iptables rules in our own
 * chains (a policer: packets over the allowed rate are dropped, so TCP backs off), which needs no tc support.
 */
object Qos {
    const val ACCT_CHAIN = "ST_QACCT"
    const val CAP_CHAIN = "ST_QCAP"
    private const val AVG_PACKET_BYTES = 1400.0
    private val IPV4 = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")

    fun validIp(s: String) = IPV4.matches(s) && s.split('.').all { it.toInt() in 0..255 }

    enum class Kind { IDLE, NORMAL, GAME, BULK }

    /** Cumulative per-device packet and byte counters, as read from iptables. */
    data class Counters(
        val upBytes: Long = 0, val upPkts: Long = 0, val upUdpPkts: Long = 0,
        val downBytes: Long = 0, val downPkts: Long = 0, val downUdpPkts: Long = 0,
    )

    data class Rates(val upBps: Double, val downBps: Double, val upPps: Double, val downPps: Double, val udpShare: Double) {
        val totalBps get() = upBps + downBps
        val totalPps get() = upPps + downPps
        val avgPacket get() = if (totalPps > 0) totalBps / 8.0 / totalPps else 0.0
    }

    fun rates(prev: Counters, now: Counters, seconds: Double): Rates {
        fun d(a: Long, b: Long) = max(0L, b - a).toDouble()
        val s = max(seconds, 0.1)
        val pkts = d(prev.upPkts, now.upPkts) + d(prev.downPkts, now.downPkts)
        val udp = d(prev.upUdpPkts, now.upUdpPkts) + d(prev.downUdpPkts, now.downUdpPkts)
        return Rates(
            upBps = d(prev.upBytes, now.upBytes) * 8 / s, downBps = d(prev.downBytes, now.downBytes) * 8 / s,
            upPps = d(prev.upPkts, now.upPkts) / s, downPps = d(prev.downPkts, now.downPkts) / s,
            udpShare = if (pkts > 0) min(1.0, udp / pkts) else 0.0,
        )
    }

    /** One look at one device. Tuned for typical mobile games and voice calls: small UDP packets at a steady rate. */
    fun classify(r: Rates): Kind = when {
        r.totalPps < 4 && r.totalBps < 50_000 -> Kind.IDLE
        r.downBps >= 4_000_000 || r.upBps >= 2_000_000 -> Kind.BULK
        r.totalPps in 12.0..400.0 && r.avgPacket <= 400 && r.totalBps <= 1_500_000 && r.udpShare >= 0.3 -> Kind.GAME
        else -> Kind.NORMAL
    }

    /** What to limit right now: bits per second per direction, per device. Null means unlimited. */
    data class Cap(val downBps: Long?, val upBps: Long?, val blocked: Boolean = false)
    data class Decision(val caps: Map<String, Cap>, val summary: String, val gaming: Boolean, val bulk: Boolean)

    /**
     * Keeps the memory between looks: smooths each device's label so a pause doesn't flip it, remembers the
     * link's recent peak speed, and steers the limit from the measured ping.
     */
    class Tracker {
        private class Dev(var kind: Kind = Kind.IDLE, var pending: Int = 0, var lastGame: Long = 0, var lastBulk: Long = 0)
        private val devs = HashMap<String, Dev>()
        private val rtts = ArrayDeque<Pair<Long, Int>>()
        private var peakDown = 2_000_000.0
        private var peakUp = 1_000_000.0
        var fraction = START_FRACTION
            private set

        fun kindOf(ip: String): Kind = devs[ip]?.kind ?: Kind.IDLE

        /** [forced] pins a device to GAME or BULK regardless of what its traffic looks like. */
        fun update(nowMs: Long, rates: Map<String, Rates>, rttMs: Int?, forced: Map<String, Kind> = emptyMap()): Decision {
            devs.keys.retainAll(rates.keys)
            for ((ip, r) in rates) {
                val d = devs.getOrPut(ip) { Dev() }
                val pin = forced[ip]
                if (pin != null) { d.kind = pin; d.pending = 0; if (pin == Kind.GAME) d.lastGame = nowMs else d.lastBulk = nowMs; continue }
                when (val raw = classify(r)) {
                    Kind.GAME, Kind.BULK -> {
                        if (raw == Kind.GAME) d.lastGame = nowMs else d.lastBulk = nowMs
                        if (raw == d.kind) d.pending = 0 else if (++d.pending >= 2) { d.kind = raw; d.pending = 0 }
                    }
                    else -> {
                        d.pending = 0
                        val held = (d.kind == Kind.GAME && nowMs - d.lastGame < GAME_HOLD_MS) || (d.kind == Kind.BULK && nowMs - d.lastBulk < BULK_HOLD_MS)
                        if (!held) d.kind = raw
                    }
                }
            }
            peakDown = max(max(peakDown * PEAK_DECAY, rates.values.sumOf { it.downBps }), MIN_PEAK_DOWN)
            peakUp = max(max(peakUp * PEAK_DECAY, rates.values.sumOf { it.upBps }), MIN_PEAK_UP)

            if (rttMs != null) rtts.addLast(nowMs to rttMs)
            while (rtts.isNotEmpty() && nowMs - rtts.first().first > RTT_WINDOW_MS) rtts.removeFirst()

            // a device with no traffic reading yet can still be pinned
            for ((ip, k) in forced) if (ip !in rates) devs.getOrPut(ip) { Dev() }.kind = k
            val gaming = devs.values.any { it.kind == Kind.GAME }
            val bulkIps = devs.filter { it.value.kind == Kind.BULK }.keys.sorted()
            if (!gaming || bulkIps.isEmpty()) {
                fraction = START_FRACTION
                val summary = when {
                    gaming -> "Gaming detected · ping priority"
                    bulkIps.isNotEmpty() -> "Download detected · full speed"
                    else -> "Optimization on · balanced"
                }
                return Decision(emptyMap(), summary, gaming, bulkIps.isNotEmpty())
            }
            val base = rtts.minOfOrNull { it.second }
            if (rttMs != null && base != null) {
                fraction = when {
                    rttMs > base + SQUEEZE_MS -> max(MIN_FRACTION, fraction * 0.85)
                    rttMs < base + EASE_MS -> min(MAX_FRACTION, fraction * 1.04)
                    else -> fraction
                }
            }
            val caps = bulkIps.associateWith { ip ->
                val r = rates.getValue(ip)
                Cap(
                    downBps = if (r.downBps >= 1_000_000) (fraction * peakDown / bulkIps.size).toLong() else null,
                    upBps = if (r.upBps >= 1_000_000) (fraction * peakUp / bulkIps.size).toLong() else null,
                )
            }
            return Decision(caps, "Gaming detected · downloads held back", true, true)
        }

        companion object {
            const val START_FRACTION = 0.8
            const val MIN_FRACTION = 0.3
            const val MAX_FRACTION = 0.95
            const val GAME_HOLD_MS = 10_000L
            const val BULK_HOLD_MS = 6_000L
            const val RTT_WINDOW_MS = 90_000L
            const val SQUEEZE_MS = 40
            const val EASE_MS = 15
            const val PEAK_DECAY = 0.995
            const val MIN_PEAK_DOWN = 2_000_000.0
            const val MIN_PEAK_UP = 1_000_000.0
        }
    }

    // ---------------------------------------------------------------------------------------------- scripts

    private const val HEAD = "IPT=\"iptables -w 5\"\n"

    /** Creates our two chains and puts them first in FORWARD. Safe to run again. */
    fun setupScript(): String = HEAD + """
${'$'}IPT -N $ACCT_CHAIN 2>/dev/null
${'$'}IPT -N $CAP_CHAIN 2>/dev/null
""".trimStart() + pinScript()

    /** Moves our chains back to the top of FORWARD, ahead of root mode's accept rules (which re-add themselves at the top). */
    fun pinScript(): String = """
for C in $CAP_CHAIN $ACCT_CHAIN; do
  while ${'$'}IPT -D FORWARD -j ${'$'}C 2>/dev/null; do :; done
  ${'$'}IPT -I FORWARD 1 -j ${'$'}C
done
""".trimStart()

    /** Counting rules for the given devices (added only if missing). They have no target, so they just count and fall through. */
    fun ensureAccountingScript(ips: List<String>): String = buildString {
        append(HEAD)
        for (ip in ips) {
            require(validIp(ip)) { "bad ip" }
            appendLine("\$IPT -C $ACCT_CHAIN -s $ip 2>/dev/null || {")
            appendLine("  \$IPT -A $ACCT_CHAIN -s $ip; \$IPT -A $ACCT_CHAIN -s $ip -p udp")
            appendLine("  \$IPT -A $ACCT_CHAIN -d $ip; \$IPT -A $ACCT_CHAIN -d $ip -p udp")
            appendLine("}")
        }
    }

    /** Prints the device list, the counters and a ping, each under a `== NAME` marker. Also re-pins our chains to the top of FORWARD. */
    fun readScript(clientIface: String, outIface: String, pingTarget: String = "1.1.1.1", repin: Boolean = true): String {
        require(RootNat.validIface(clientIface) && RootNat.validIface(outIface)) { "bad interface" }
        require(validIp(pingTarget)) { "bad ping target" }
        return HEAD + (if (repin) pinScript() else "") + """
echo "== NEIGH"
ip neigh show dev $clientIface 2>/dev/null
echo "== COUNTERS"
${'$'}IPT -L $ACCT_CHAIN -n -v -x 2>/dev/null
echo "== RTT"
ping -c 1 -W 1 -I $outIface $pingTarget 2>&1
echo "== END"
""".trimStart()
    }

    /** Replaces all limits with the ones in [caps]. An empty map removes every limit. */
    fun capScript(clientIface: String, caps: Map<String, Cap>): String {
        require(RootNat.validIface(clientIface)) { "bad interface" }
        return buildString {
            append(HEAD)
            appendLine("\$IPT -F $CAP_CHAIN")
            for ((ip, c) in caps) {
                require(validIp(ip)) { "bad ip" }
                if (c.blocked) {
                    appendLine("\$IPT -A $CAP_CHAIN -o $clientIface -d $ip -j DROP")
                    appendLine("\$IPT -A $CAP_CHAIN -i $clientIface -s $ip -j DROP")
                    continue
                }
                c.downBps?.let { limitRules("-o $clientIface -d $ip", it) }
                c.upBps?.let { limitRules("-i $clientIface -s $ip", it) }
            }
        }
    }

    /** Combines the automatic limits with the user's own (per device, per direction the stricter wins; blocked wins over all). */
    fun mergeCaps(auto: Map<String, Cap>, user: Map<String, Cap>): Map<String, Cap> {
        fun low(a: Long?, b: Long?) = if (a == null) b else if (b == null) a else min(a, b)
        val out = HashMap<String, Cap>(auto)
        for ((ip, u) in user) {
            val a = auto[ip]
            out[ip] = if (a == null) u else Cap(low(a.downBps, u.downBps), low(a.upBps, u.upBps), a.blocked || u.blocked)
        }
        return out
    }

    private fun StringBuilder.limitRules(match: String, bps: Long) {
        val pps = (bps / 8.0 / AVG_PACKET_BYTES).toLong()
        if (pps > 10_000) return // too fast for xt_limit to express; leave unlimited
        val rate = max(pps, 5L)
        val burst = max(10L, rate / 4)
        appendLine("\$IPT -A $CAP_CHAIN $match -m limit --limit $rate/second --limit-burst $burst -j RETURN")
        appendLine("\$IPT -A $CAP_CHAIN $match -j DROP")
    }

    fun teardownScript(): String = HEAD + """
for C in $CAP_CHAIN $ACCT_CHAIN; do
  while ${'$'}IPT -D FORWARD -j ${'$'}C 2>/dev/null; do :; done
  ${'$'}IPT -F ${'$'}C 2>/dev/null; ${'$'}IPT -X ${'$'}C 2>/dev/null
done
""".trimStart()

    // ---------------------------------------------------------------------------------------------- parsing

    data class Reading(val clients: List<String>, val counters: Map<String, Counters>, val rttMs: Int?, val macs: Map<String, String> = emptyMap())

    fun parseReading(output: String): Reading {
        val sections = HashMap<String, MutableList<String>>()
        var cur: MutableList<String>? = null
        for (line in output.lines()) {
            if (line.startsWith("== ")) cur = sections.getOrPut(line.removePrefix("== ").trim()) { mutableListOf() } else cur?.add(line)
        }
        val clients = (sections["NEIGH"] ?: emptyList()).mapNotNull { l ->
            val t = l.trim().split(Regex("\\s+"))
            // skip entries that never resolved
            if (t.isNotEmpty() && validIp(t[0]) && t.last() != "FAILED") t[0] else null
        }.distinct()

        val macs = HashMap<String, String>()
        for (l in sections["NEIGH"] ?: emptyList()) {
            val t = l.trim().split(Regex("\\s+"))
            val i = t.indexOf("lladdr")
            if (t.isNotEmpty() && validIp(t[0]) && i >= 0 && i + 1 < t.size && Regex("^[0-9a-fA-F:]{17}$").matches(t[i + 1])) macs[t[0]] = t[i + 1].lowercase()
        }
        val up = HashMap<String, LongArray>() // bytes, pkts, udpPkts
        val down = HashMap<String, LongArray>()
        for (l in sections["COUNTERS"] ?: emptyList()) {
            val t = l.trim().split(Regex("\\s+"))
            if (t.size < 8) continue
            val pkts = t[0].toLongOrNull() ?: continue
            val bytes = t[1].toLongOrNull() ?: continue
            // columns from the right, because the target column is empty for counting rules: prot opt in out source destination
            val src = t[t.size - 2]; val dst = t[t.size - 1]; val prot = t[t.size - 6]
            val udp = prot == "udp" || prot == "17"
            val any = "0.0.0.0/0"
            val row = when {
                validIp(src) && dst == any -> up.getOrPut(src) { LongArray(3) }
                validIp(dst) && src == any -> down.getOrPut(dst) { LongArray(3) }
                else -> continue
            }
            if (udp) row[2] += pkts else { row[0] += bytes; row[1] += pkts }
        }
        val counters = (up.keys + down.keys).associateWith { ip ->
            val u = up[ip] ?: LongArray(3); val d = down[ip] ?: LongArray(3)
            Counters(upBytes = u[0], upPkts = u[1], upUdpPkts = u[2], downBytes = d[0], downPkts = d[1], downUdpPkts = d[2])
        }
        val rtt = Regex("time=([0-9.]+)").find((sections["RTT"] ?: emptyList()).joinToString("\n"))?.groupValues?.get(1)?.toDoubleOrNull()?.toInt()
        return Reading(clients, counters, rtt, macs)
    }
}
