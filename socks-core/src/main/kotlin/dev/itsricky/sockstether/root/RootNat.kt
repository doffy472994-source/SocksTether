package dev.itsricky.sockstether.root

/**
 * Pure (Android-free) logic for root-mode tethering: turns the interface facts the app discovers into
 * the shell scripts that set up / tear down NAT between our Wi-Fi Direct network and the upstream
 * (mobile data) interface. Kept here so it can be unit-tested on the JVM.
 *
 * What the setup does (all through `su`):
 *  - enables IPv4 forwarding,
 *  - policy-routes traffic from the client subnet into the upstream network's routing table
 *    (Android keeps one table per network, numbered 1000 + interface index) and gives replies a
 *    route back to the clients,
 *  - masquerades the clients behind the phone's upstream address,
 *  - redirects the clients' DNS queries to a resolver that is reachable from the upstream network.
 * Everything we add lives in our own iptables chains / ip rule priorities, so teardown is exact.
 */
object RootNat {
    const val FWD_CHAIN = "ST_FWD"
    const val NAT_POST_CHAIN = "ST_NAT_POST"
    const val NAT_PRE_CHAIN = "ST_NAT_PRE"
    const val TTL_CHAIN = "ST_TTL"
    /** INPUT chain that lets clients reach our own DNS forwarder. */
    const val IN_CHAIN = "ST_IN"
    /** TTL Android itself uses for packets it sends. */
    const val PHONE_TTL = 64
    const val RULE_PREF_FROM = 5000
    const val RULE_PREF_TO = 4999
    /** Our own routing table, holding only the client subnet's connected route. */
    const val OWN_TABLE = 51949
    /** netd numbers a network's routing table as 1000 + the interface index. */
    const val NETD_TABLE_OFFSET = 1000

    /** DNS used when the upstream network has no IPv4 resolver of its own (e.g. IPv6-only mobile data). */
    const val FALLBACK_DNS = "1.1.1.1"

    data class Plan(
        /** Our Wi-Fi Direct interface, e.g. p2p-wlan0-0. */
        val clientIface: String,
        /** CIDR of the client subnet, e.g. 192.168.49.0/24. */
        val subnet: String,
        /** Interface the NAT leaves through (the CLAT interface on IPv6-only networks, else the base one). */
        val outIface: String,
        /** Interface whose netd routing table (1000 + index) holds the upstream default route. */
        val tableIface: String,
        val tableIfaceIndex: Int,
        val dnsServer: String,
        /** If set ("ip:port"), clients' UDP DNS goes to our own forwarder there instead of straight to [dnsServer]. */
        val dnsProxy: String? = null,
    ) {
        val upstreamTable: Int get() = NETD_TABLE_OFFSET + tableIfaceIndex
    }

    private val IFACE = Regex("^[A-Za-z0-9._-]{1,15}$")
    private val IPV4 = Regex("^(25[0-5]|2[0-4]\\d|1?\\d?\\d)(\\.(25[0-5]|2[0-4]\\d|1?\\d?\\d)){3}$")
    private val CIDR = Regex("^(25[0-5]|2[0-4]\\d|1?\\d?\\d)(\\.(25[0-5]|2[0-4]\\d|1?\\d?\\d)){3}/([0-9]|[12]\\d|3[0-2])$")

    fun validIface(s: String) = IFACE.matches(s)
    fun validIpv4(s: String) = IPV4.matches(s)

    /** Throws IllegalArgumentException if anything that ends up inside a shell script isn't well-formed. */
    fun validate(p: Plan) {
        require(validIface(p.clientIface)) { "bad client interface name: ${p.clientIface}" }
        require(validIface(p.outIface)) { "bad upstream interface name: ${p.outIface}" }
        require(validIface(p.tableIface)) { "bad table interface name: ${p.tableIface}" }
        require(CIDR.matches(p.subnet)) { "bad subnet: ${p.subnet}" }
        require(validIpv4(p.dnsServer)) { "bad DNS server: ${p.dnsServer}" }
        p.dnsProxy?.let { require(Regex("^[0-9.]{7,15}:[0-9]{2,5}$").matches(it) && validIpv4(it.substringBefore(':'))) { "bad DNS proxy: $it" } }
        require(p.tableIfaceIndex in 1..100000) { "bad interface index: ${p.tableIfaceIndex}" }
    }

    /** Network address of ip/prefix as CIDR, e.g. (192.168.49.1, 24) -> 192.168.49.0/24. */
    fun subnetOf(ipv4: ByteArray, prefix: Int): String {
        require(ipv4.size == 4 && prefix in 0..32)
        var v = 0L
        for (b in ipv4) v = (v shl 8) or (b.toLong() and 0xff)
        val mask = if (prefix == 0) 0L else (0xffffffffL shl (32 - prefix)) and 0xffffffffL
        val n = v and mask
        return "${(n shr 24) and 255}.${(n shr 16) and 255}.${(n shr 8) and 255}.${n and 255}/$prefix"
    }

    /** Removes everything setup() adds. Safe to run when nothing is set up. */
    private fun teardownBody(): String = """
        IPT="iptables -w"
        while ${'$'}IPT -D FORWARD -j $FWD_CHAIN 2>/dev/null; do :; done
        while ${'$'}IPT -D INPUT -j $IN_CHAIN 2>/dev/null; do :; done
        ${'$'}IPT -F $IN_CHAIN 2>/dev/null; ${'$'}IPT -X $IN_CHAIN 2>/dev/null
        while ${'$'}IPT -t nat -D POSTROUTING -j $NAT_POST_CHAIN 2>/dev/null; do :; done
        while ${'$'}IPT -t nat -D PREROUTING -j $NAT_PRE_CHAIN 2>/dev/null; do :; done
        ${'$'}IPT -F $FWD_CHAIN 2>/dev/null; ${'$'}IPT -X $FWD_CHAIN 2>/dev/null
        ${'$'}IPT -t nat -F $NAT_POST_CHAIN 2>/dev/null; ${'$'}IPT -t nat -X $NAT_POST_CHAIN 2>/dev/null
        ${'$'}IPT -t nat -F $NAT_PRE_CHAIN 2>/dev/null; ${'$'}IPT -t nat -X $NAT_PRE_CHAIN 2>/dev/null
        while ${'$'}IPT -t mangle -D POSTROUTING -j $TTL_CHAIN 2>/dev/null; do :; done
        ${'$'}IPT -t mangle -F $TTL_CHAIN 2>/dev/null; ${'$'}IPT -t mangle -X $TTL_CHAIN 2>/dev/null
        while ip rule del pref $RULE_PREF_FROM 2>/dev/null; do :; done
        while ip rule del pref $RULE_PREF_TO 2>/dev/null; do :; done
        ip route flush table $OWN_TABLE 2>/dev/null
    """.trimIndent()

    fun teardownScript(restoreForwarding: String?): String = buildString {
        appendLine(teardownBody())
        if (restoreForwarding == "0" || restoreForwarding == "1") {
            appendLine("echo $restoreForwarding > /proc/sys/net/ipv4/ip_forward")
        }
        appendLine("exit 0")
    }

    /**
     * Full setup script (tears down our previous state first, so it's idempotent). Prints
     * `PREV_FWD=<0|1>` (the forwarding sysctl before we touched it) and exits non-zero with a
     * `FAIL: ...` line on the first command that doesn't work.
     */
    fun setupScript(p: Plan): String {
        validate(p)
        return buildString {
            appendLine("command -v iptables >/dev/null 2>&1 || { echo 'FAIL: iptables not found'; exit 1; }")
            appendLine("command -v ip >/dev/null 2>&1 || { echo 'FAIL: ip not found'; exit 1; }")
            appendLine("echo PREV_FWD=\$(cat /proc/sys/net/ipv4/ip_forward)")
            appendLine(teardownBody())
            appendLine("IPT=\"iptables -w\"")
            appendLine("step() { \"\$@\" || { echo \"FAIL: \$*\"; exit 1; }; }")
            appendLine("echo 1 > /proc/sys/net/ipv4/ip_forward || { echo 'FAIL: enabling ip_forward'; exit 1; }")
            appendLine("echo 0 > /proc/sys/net/ipv4/conf/${p.clientIface}/rp_filter 2>/dev/null")
            // Routing: replies to clients, and clients' traffic into the upstream network's table.
            appendLine("step ip route add ${p.subnet} dev ${p.clientIface} table $OWN_TABLE")
            appendLine("step ip rule add to ${p.subnet} lookup $OWN_TABLE pref $RULE_PREF_TO")
            appendLine("step ip rule add from ${p.subnet} lookup ${p.upstreamTable} pref $RULE_PREF_FROM")
            // Filter: forward both ways, ahead of whatever Android's tethering chains do.
            appendLine("step \$IPT -N $FWD_CHAIN")
            appendLine("step \$IPT -A $FWD_CHAIN -i ${p.clientIface} -o ${p.outIface} -j ACCEPT")
            appendLine("step \$IPT -A $FWD_CHAIN -i ${p.outIface} -o ${p.clientIface} -m state --state ESTABLISHED,RELATED -j ACCEPT")
            appendLine("step \$IPT -I FORWARD 1 -j $FWD_CHAIN")
            // NAT: masquerade out, and send DNS to a resolver the upstream can reach.
            appendLine("step \$IPT -t nat -N $NAT_POST_CHAIN")
            appendLine("step \$IPT -t nat -A $NAT_POST_CHAIN -s ${p.subnet} -o ${p.outIface} -j MASQUERADE")
            appendLine("step \$IPT -t nat -I POSTROUTING 1 -j $NAT_POST_CHAIN")
            appendLine("step \$IPT -t nat -N $NAT_PRE_CHAIN")
            appendLine("step \$IPT -t nat -A $NAT_PRE_CHAIN -i ${p.clientIface} -p udp --dport 53 -j DNAT --to-destination ${p.dnsProxy ?: "${p.dnsServer}:53"}")
            appendLine("step \$IPT -t nat -A $NAT_PRE_CHAIN -i ${p.clientIface} -p tcp --dport 53 -j DNAT --to-destination ${p.dnsServer}:53")
            appendLine("step \$IPT -t nat -I PREROUTING 1 -j $NAT_PRE_CHAIN")
            p.dnsProxy?.let { px ->
                appendLine("step \$IPT -N $IN_CHAIN")
                appendLine("step \$IPT -A $IN_CHAIN -i ${p.clientIface} -p udp --dport ${px.substringAfter(':')} -j ACCEPT")
                appendLine("step \$IPT -I INPUT 1 -j $IN_CHAIN")
            }
            // Forwarded packets arrive one hop "older" than the phone's own. Stamp them with the TTL the
            // phone itself uses so they look like the phone's own traffic. Needs the xt_TTL kernel
            // module, so a failure here is reported (TTL_FIX=no) but doesn't stop the tether.
            appendLine("if \$IPT -t mangle -N $TTL_CHAIN && \$IPT -t mangle -A $TTL_CHAIN -s ${p.subnet} -j TTL --ttl-set $PHONE_TTL && \$IPT -t mangle -I POSTROUTING 1 -o ${p.outIface} -j $TTL_CHAIN; then echo TTL_FIX=yes; else \$IPT -t mangle -F $TTL_CHAIN 2>/dev/null; \$IPT -t mangle -X $TTL_CHAIN 2>/dev/null; echo TTL_FIX=no; fi")
            appendLine("echo OK")
            appendLine("exit 0")
        }
    }
}
