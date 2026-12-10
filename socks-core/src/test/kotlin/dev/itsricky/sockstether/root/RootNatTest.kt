package dev.itsricky.sockstether.root

import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RootNatTest {
    private val plan = RootNat.Plan(
        clientIface = "p2p-wlan0-0",
        subnet = "192.168.49.0/24",
        outIface = "v4-rmnet_data2",
        tableIface = "rmnet_data2",
        tableIfaceIndex = 31,
        dnsServer = "10.0.0.2",
    )

    @Test
    fun subnetMath() {
        assertEquals("192.168.49.0/24", RootNat.subnetOf(byteArrayOf(192.toByte(), 168.toByte(), 49, 1), 24))
        assertEquals("192.168.0.0/16", RootNat.subnetOf(byteArrayOf(192.toByte(), 168.toByte(), 49, 1), 16))
        assertEquals("10.1.2.128/25", RootNat.subnetOf(byteArrayOf(10, 1, 2, 200.toByte()), 25))
        assertEquals("0.0.0.0/0", RootNat.subnetOf(byteArrayOf(10, 1, 2, 3), 0))
    }

    @Test
    fun upstreamTableFollowsNetdNumbering() {
        assertEquals(1031, plan.upstreamTable)
    }

    @Test
    fun setupContainsTheExpectedRules() {
        val s = RootNat.setupScript(plan)
        assertTrue("ip rule add from 192.168.49.0/24 lookup 1031 pref 5000" in s)
        assertTrue("ip rule add to 192.168.49.0/24 lookup 51949 pref 4999" in s)
        assertTrue("-s 192.168.49.0/24 -o v4-rmnet_data2 -j MASQUERADE" in s)
        assertTrue("-i p2p-wlan0-0 -p udp --dport 53 -j DNAT --to-destination 10.0.0.2:53" in s)
        assertTrue("-i p2p-wlan0-0 -p tcp --dport 53 -j DNAT --to-destination 10.0.0.2:53" in s)
        assertTrue("-I FORWARD 1 -j ST_FWD" in s)
        assertTrue("-s 192.168.49.0/24 -j TTL --ttl-set 64" in s)
        assertTrue("-t mangle -I POSTROUTING 1 -o v4-rmnet_data2 -j ST_TTL" in s)
    }

    @Test
    fun rejectsAnythingThatCouldInjectShell() {
        assertFailsWith<IllegalArgumentException> { RootNat.setupScript(plan.copy(clientIface = "p2p; reboot")) }
        assertFailsWith<IllegalArgumentException> { RootNat.setupScript(plan.copy(outIface = "a b")) }
        assertFailsWith<IllegalArgumentException> { RootNat.setupScript(plan.copy(subnet = "192.168.49.0/24; id")) }
        assertFailsWith<IllegalArgumentException> { RootNat.setupScript(plan.copy(dnsServer = "1.1.1.1 && id")) }
        assertFailsWith<IllegalArgumentException> { RootNat.setupScript(plan.copy(dnsServer = "999.1.1.1")) }
    }

    @Test
    fun teardownRestoresForwardingOnlyWithAValidValue() {
        assertTrue("echo 0 > /proc/sys/net/ipv4/ip_forward" in RootNat.teardownScript("0"))
        assertTrue("ip_forward" !in RootNat.teardownScript("; reboot"))
        assertTrue("ip_forward" !in RootNat.teardownScript(null))
    }

    @Test
    fun scriptsAreValidShellSyntax() {
        for ((name, body) in listOf("setup" to RootNat.setupScript(plan), "teardown" to RootNat.teardownScript("0"))) {
            val f = File.createTempFile("st-$name", ".sh").apply { writeText(body); deleteOnExit() }
            val p = ProcessBuilder("sh", "-n", f.path).redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            assertTrue(p.waitFor(10, TimeUnit.SECONDS))
            assertEquals(0, p.exitValue(), "sh -n failed for $name: $out")
        }
    }
}
