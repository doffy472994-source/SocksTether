package dev.itsricky.sockstether.root

import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QosTest {
    private fun r(upBps: Double, downBps: Double, pps: Double, udp: Double) = Qos.Rates(upBps, downBps, pps / 2, pps / 2, udp)

    // a shooter: ~60 packets a second, ~120 bytes each, all UDP
    private val game = r(upBps = 60_000.0, downBps = 120_000.0, pps = 120.0, udp = 1.0)
    // a big download: 40 Mbps of full-size TCP packets
    private val download = r(upBps = 800_000.0, downBps = 40_000_000.0, pps = 3500.0, udp = 0.0)

    @Test
    fun classifiesTheBasicShapes() {
        assertEquals(Qos.Kind.GAME, Qos.classify(game))
        assertEquals(Qos.Kind.BULK, Qos.classify(download))
        assertEquals(Qos.Kind.IDLE, Qos.classify(r(1_000.0, 2_000.0, 1.0, 0.0)))
        // web browsing: bursts of TCP, not UDP, medium packets
        assertEquals(Qos.Kind.NORMAL, Qos.classify(r(100_000.0, 900_000.0, 150.0, 0.0)))
        // a video call is bigger than a game but still UDP and steady: not bulk
        assertEquals(Qos.Kind.NORMAL, Qos.classify(r(1_200_000.0, 2_400_000.0, 400.0, 1.0)))
    }

    @Test
    fun ratesComeFromCounterDifferences() {
        val a = Qos.Counters(upBytes = 1_000, upPkts = 10, upUdpPkts = 5, downBytes = 5_000, downPkts = 20, downUdpPkts = 10)
        val b = Qos.Counters(upBytes = 2_000, upPkts = 20, upUdpPkts = 10, downBytes = 15_000, downPkts = 40, downUdpPkts = 20)
        val x = Qos.rates(a, b, 2.0)
        assertEquals(4_000.0, x.upBps)
        assertEquals(40_000.0, x.downBps)
        assertEquals(0.5, x.udpShare)
        // a counter that went backwards (rules were recreated) counts as zero, not a huge negative
        assertEquals(0.0, Qos.rates(b, a, 2.0).downBps)
    }

    @Test
    fun noGamingMeansNoLimitsAndDownloadsGetFullSpeed() {
        val t = Qos.Tracker()
        var d = t.update(0, mapOf("192.168.49.2" to download), 40)
        d = t.update(3_000, mapOf("192.168.49.2" to download), 40)
        assertTrue(d.caps.isEmpty())
        assertTrue(d.bulk && !d.gaming)
    }

    @Test
    fun gamingPlusDownloadHoldsTheDownloadBack() {
        val t = Qos.Tracker()
        val both = mapOf("192.168.49.2" to game, "192.168.49.3" to download)
        t.update(0, both, 30)
        val d = t.update(3_000, both, 30)
        val cap = assertNotNull(d.caps["192.168.49.3"])
        assertNull(d.caps["192.168.49.2"], "the game itself is never limited")
        val down = assertNotNull(cap.downBps)
        assertTrue(down in 1..40_000_000, "capped below what it was using: $down")
        assertNull(cap.upBps, "upload was only 0.8 Mbps, so it is left alone")
    }

    @Test
    fun capTightensWhenPingClimbsAndEasesWhenItIsCalm() {
        val t = Qos.Tracker()
        val both = mapOf("192.168.49.2" to game, "192.168.49.3" to download)
        t.update(0, both, 30); t.update(3_000, both, 30)
        val start = t.fraction
        t.update(6_000, both, 120)
        t.update(9_000, both, 120)
        assertTrue(t.fraction < start, "ping 90 ms above base should squeeze")
        val squeezed = t.fraction
        repeat(10) { t.update(12_000L + it * 3_000, both, 31) }
        assertTrue(t.fraction > squeezed, "calm ping should ease the cap")
    }

    @Test
    fun aBriefPauseDoesNotDropTheGameLabel() {
        val t = Qos.Tracker()
        val ips = "192.168.49.2"
        val quiet = r(1_000.0, 2_000.0, 1.0, 0.0)
        t.update(0, mapOf(ips to game), null); t.update(3_000, mapOf(ips to game), null)
        assertTrue(t.update(6_000, mapOf(ips to quiet), null).gaming, "still held after 3 s of quiet")
        assertTrue(!t.update(20_000, mapOf(ips to quiet), null).gaming, "released after the hold time")
    }

    @Test
    fun parsesIptablesCountersAndPing() {
        val out = """
== NEIGH
192.168.49.12 lladdr aa:bb:cc:dd:ee:ff REACHABLE
192.168.49.13 FAILED
fe80::1 lladdr aa:bb:cc:dd:ee:01 STALE
== COUNTERS
Chain ST_QACCT (1 references)
    pkts      bytes target     prot opt in     out     source               destination
    1000    900000            all  --  *      *       192.168.49.12        0.0.0.0/0
     400     48000            udp  --  *      *       192.168.49.12        0.0.0.0/0
    2000   2800000            all  --  *      *       0.0.0.0/0            192.168.49.12
     900    120000            udp  --  *      *       0.0.0.0/0            192.168.49.12
== RTT
64 bytes from 1.1.1.1: icmp_seq=1 ttl=57 time=38.4 ms
== END
""".trimIndent()
        val rd = Qos.parseReading(out)
        assertEquals(listOf("192.168.49.12"), rd.clients)
        assertEquals(38, rd.rttMs)
        assertEquals(Qos.Counters(900_000, 1000, 400, 2_800_000, 2000, 900), rd.counters["192.168.49.12"])
    }

    @Test
    fun capScriptWritesPoliciersAndAnEmptyMapClearsThem() {
        val s = Qos.capScript("p2p-wlan0-0", mapOf("192.168.49.3" to Qos.Cap(downBps = 10_000_000, upBps = null)))
        assertTrue("-o p2p-wlan0-0 -d 192.168.49.3 -m limit --limit 892/second" in s, s)
        assertTrue("-o p2p-wlan0-0 -d 192.168.49.3 -j DROP" in s)
        assertTrue("-i p2p-wlan0-0 -s 192.168.49.3" !in s)
        assertEquals(1, Regex("-F ST_QCAP").findAll(Qos.capScript("p2p-wlan0-0", emptyMap())).count())
    }

    @Test
    fun rejectsShellInjection() {
        assertFailsWith<IllegalArgumentException> { Qos.capScript("p2p0; reboot", emptyMap()) }
        assertFailsWith<IllegalArgumentException> { Qos.ensureAccountingScript(listOf("1.2.3.4; reboot")) }
        assertFailsWith<IllegalArgumentException> { Qos.capScript("p2p0", mapOf("1.2.3.4`id`" to Qos.Cap(1, 1))) }
    }

    @Test
    fun scriptsAreValidShellSyntax() {
        val all = listOf(
            "setup" to Qos.setupScript(), "ensure" to Qos.ensureAccountingScript(listOf("192.168.49.12")),
            "read" to Qos.readScript("p2p-wlan0-0", "v4-rmnet_data2"),
            "cap" to Qos.capScript("p2p-wlan0-0", mapOf("192.168.49.3" to Qos.Cap(5_000_000, 2_000_000))),
            "teardown" to Qos.teardownScript(),
        )
        for ((name, body) in all) {
            val f = File.createTempFile("st-qos-$name", ".sh").apply { writeText(body); deleteOnExit() }
            val p = ProcessBuilder("sh", "-n", f.path).redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            assertTrue(p.waitFor(10, TimeUnit.SECONDS))
            assertEquals(0, p.exitValue(), "sh -n failed for $name: $out")
        }
    }
}

class QosDeviceTest {
    private val game = Qos.Rates(60_000.0, 120_000.0, 60.0, 60.0, 1.0)

    @Test
    fun forcedPriorityOverridesWhatTrafficLooksLike() {
        val t = Qos.Tracker()
        val quiet = Qos.Rates(1_000.0, 2_000.0, 0.5, 0.5, 0.0)
        val d = t.update(0, mapOf("192.168.49.2" to quiet), null, forced = mapOf("192.168.49.2" to Qos.Kind.GAME))
        assertTrue(d.gaming)
        assertEquals(Qos.Kind.GAME, t.kindOf("192.168.49.2"))
        // a pinned game plus an ordinary download: the download is held back
        val dl = Qos.Rates(800_000.0, 40_000_000.0, 3500.0, 0.0, 0.0).let { Qos.Rates(it.upBps, it.downBps, 3500.0, 3500.0, 0.0) }
        val d2 = t.update(3_000, mapOf("192.168.49.2" to quiet, "192.168.49.3" to dl), 30, forced = mapOf("192.168.49.2" to Qos.Kind.GAME))
        t.update(6_000, mapOf("192.168.49.2" to quiet, "192.168.49.3" to dl), 30, forced = mapOf("192.168.49.2" to Qos.Kind.GAME))
        val d3 = t.update(9_000, mapOf("192.168.49.2" to quiet, "192.168.49.3" to dl), 30, forced = mapOf("192.168.49.2" to Qos.Kind.GAME))
        assertTrue(d3.caps.containsKey("192.168.49.3"), "download held back for the pinned game ${d2.summary}")
    }

    @Test
    fun userLimitsAndBlocksMergeWithAutomaticOnes() {
        val auto = mapOf("1.1.1.1" to Qos.Cap(10_000_000, null), "1.1.1.2" to Qos.Cap(5_000_000, 5_000_000))
        val user = mapOf("1.1.1.1" to Qos.Cap(4_000_000, 2_000_000), "1.1.1.3" to Qos.Cap(null, null, blocked = true))
        val m = Qos.mergeCaps(auto, user)
        assertEquals(Qos.Cap(4_000_000, 2_000_000), m["1.1.1.1"], "the stricter limit wins per direction")
        assertEquals(Qos.Cap(5_000_000, 5_000_000), m["1.1.1.2"])
        assertTrue(m["1.1.1.3"]!!.blocked)
    }

    @Test
    fun blockedDeviceGetsDropRulesInBothDirections() {
        val s = Qos.capScript("p2p-wlan0-0", mapOf("192.168.49.3" to Qos.Cap(null, null, blocked = true)))
        assertTrue("-o p2p-wlan0-0 -d 192.168.49.3 -j DROP" in s)
        assertTrue("-i p2p-wlan0-0 -s 192.168.49.3 -j DROP" in s)
        assertTrue("limit" !in s)
    }

    @Test
    fun parsesMacAddresses() {
        val out = "== NEIGH\n192.168.49.12 lladdr AA:BB:CC:DD:EE:FF REACHABLE\n== COUNTERS\n== RTT\n== END"
        assertEquals(mapOf("192.168.49.12" to "aa:bb:cc:dd:ee:ff"), Qos.parseReading(out).macs)
    }

    @Test
    fun dnsProxyRedirectOnlyChangesTheUdpRule() {
        val plan = RootNat.Plan("p2p-wlan0-0", "192.168.49.0/24", "rmnet0", "rmnet0", 5, "10.0.0.2", dnsProxy = "192.168.49.1:5353")
        val s = RootNat.setupScript(plan)
        assertTrue("-p udp --dport 53 -j DNAT --to-destination 192.168.49.1:5353" in s)
        assertTrue("-p tcp --dport 53 -j DNAT --to-destination 10.0.0.2:53" in s)
        assertFailsWith<IllegalArgumentException> { RootNat.setupScript(plan.copy(dnsProxy = "1.2.3.4:53; reboot")) }
    }
}

class DnsTest {
    // a real query for "www.roblox.com" type A
    private fun query(name: String, type: Int = 1): ByteArray {
        val b = java.io.ByteArrayOutputStream()
        b.write(byteArrayOf(0x12, 0x34, 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0))
        for (l in name.split('.')) { b.write(l.length); b.write(l.toByteArray()) }
        b.write(0); b.write(type shr 8); b.write(type and 0xff); b.write(0); b.write(1)
        return b.toByteArray()
    }

    @Test
    fun readsTheQuestion() {
        val q = Dns.parseQuestion(query("WWW.Roblox.com"))!!
        assertEquals("www.roblox.com", q.name)
        assertEquals(1, q.type)
        assertEquals(0x1234, q.id)
        assertNull(Dns.parseQuestion(byteArrayOf(1, 2, 3)))
        val resp = query("a.com").also { it[2] = 0x81.toByte() }
        assertNull(Dns.parseQuestion(resp), "responses are not queries")
    }

    @Test
    fun nxdomainKeepsIdAndSetsRcode() {
        val raw = query("ads.doubleclick.net")
        val r = Dns.nxdomain(raw, Dns.parseQuestion(raw)!!)
        assertEquals(0x12, r[0].toInt()); assertEquals(0x34, r[1].toInt())
        assertEquals(0x83, r[3].toInt() and 0xff)
        assertEquals(0x80, r[2].toInt() and 0x80, "QR bit set")
        assertEquals(raw.size, r.size)
    }

    @Test
    fun categorizesByParentDomain() {
        assertEquals(Dns.Category.GAMES, Dns.categorize("gs-us-east.roblox.com"))
        assertEquals(Dns.Category.ADS, Dns.categorize("ad.eu.doubleclick.net"))
        assertEquals(Dns.Category.VIDEO, Dns.categorize("r3---sn.googlevideo.com"))
        assertEquals(Dns.Category.OTHER, Dns.categorize("example.org"))
        assertTrue(Dns.isAd("pagead2.googlesyndication.com"))
        assertTrue(!Dns.isAd("roblox.com"))
    }

    @Test
    fun logCountsOnceForPairedLookupsAndKeepsHourly() {
        var now = 10L * 3_600_000
        val log = RequestLog({ now })
        log.record("d", "roblox.com", false); now += 100; log.record("d", "roblox.com", false) // A + AAAA
        now += 5_000; log.record("d", "roblox.com", false)
        log.record("d", "ads.doubleclick.net", true)
        val e = log.entries("d")
        assertEquals("ads.doubleclick.net", e[0].domain, "newest first")
        assertEquals(2, e.first { it.domain == "roblox.com" }.count)
        assertEquals(1, log.blocked("d"))
        assertEquals(3, log.hourly("d").last())
        now += 3_600_000
        assertEquals(0, log.hourly("d").last())
        assertEquals(3, log.hourly("d")[22])
        log.clear("d"); assertEquals(0, log.total("d"))
    }
}
