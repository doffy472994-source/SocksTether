package dev.itsricky.sockstether.root

import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OptimizeTest {
    private val pkg = "dev.itsricky.sockstether"

    @Test
    fun snapshotParsesTheApplyOutput() {
        val s = Optimize.Snapshot.parse("SNAP_BT=1\nSNAP_LP=null\nSNAP_RB=0\nSWEPT")
        assertEquals(Optimize.Snapshot("1", "0", "0"), s)
        assertEquals("100", s!!.encode())
        assertEquals(s, Optimize.Snapshot.decode(s.encode()))
        assertNull(Optimize.Snapshot.parse("SWEPT"))
        assertNull(Optimize.Snapshot.decode("12x"))
    }

    @Test
    fun restoreOnlyUndoesWhatWasOff() {
        val r = Optimize.restoreScript(Optimize.Snapshot("1", "1", "1"))
        assertFalse("restrict-background false" in r)
        assertFalse("low_power 0" in r)
        assertTrue("svc bluetooth enable" in r)
        val r2 = Optimize.restoreScript(Optimize.Snapshot("0", "0", "0"))
        assertTrue("restrict-background false" in r2)
        assertTrue("low_power 0" in r2)
        assertFalse("bluetooth enable" in r2)
    }

    @Test
    fun applyKeepsOwnAppAndNeverTouchesSystemUi() {
        val a = Optimize.applyScript(pkg)
        assertTrue("KEEP=\" $pkg \"" in a)
        assertTrue("pm list packages -3" in a)
        assertFalse("systemui" in a.lowercase())
        assertFalse("pm disable" in a)
    }

    @Test
    fun rejectsShellInjectionInPackageName() {
        assertFailsWith<IllegalArgumentException> { Optimize.applyScript("a.b\"; rm -rf / #") }
    }

    @Test
    fun scriptsAreValidShellSyntax() {
        for ((name, body) in listOf(
            "apply" to Optimize.applyScript(pkg), "sweep" to Optimize.sweepScript(pkg),
            "restore" to Optimize.restoreScript(Optimize.Snapshot("1", "0", "1")),
        )) {
            val f = File.createTempFile("st-opt-$name", ".sh").apply { writeText(body); deleteOnExit() }
            val p = ProcessBuilder("sh", "-n", f.path).redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            assertTrue(p.waitFor(10, TimeUnit.SECONDS))
            assertEquals(0, p.exitValue(), "sh -n failed for $name: $out")
        }
    }
}
