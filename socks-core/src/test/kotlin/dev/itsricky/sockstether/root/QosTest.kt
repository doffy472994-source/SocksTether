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
