package dev.itsricky.sockstether

import android.os.Handler
import android.os.HandlerThread
import dev.itsricky.sockstether.root.Qos
import dev.itsricky.sockstether.root.RootNat
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Optimization mode: every few seconds, look at what each hotspot device is doing and give gamers low ping
 * and downloaders full speed (see [Qos]). Runs only while root mode is up, on the hotspot's own interfaces.
 */
class QosEngine(
    val clientIface: String,
    val outIface: String,
    private val onStatus: (OptStatus) -> Unit,
) {
    private val thread = HandlerThread("qos").also { it.start() }
    private val handler = Handler(thread.looper)
    private val tracker = Qos.Tracker()
    private val known = HashSet<String>()
    private var prev: Map<String, Qos.Counters> = emptyMap()
    private var prevAt = 0L
    private var lastCaps: Map<String, Qos.Cap> = emptyMap()
    @Volatile private var stopped = false
    private var failures = 0

    private val tick = object : Runnable {
        override fun run() {
            if (stopped) return
            try { step() } catch (e: Exception) { TetherState.log("Optimization: ${e.message}") }
            if (!stopped) handler.postDelayed(this, INTERVAL_MS)
        }
    }

    fun start() {
        onStatus(OptStatus.Starting)
        handler.post {
            if (!RootNat.validIface(clientIface) || !RootNat.validIface(outIface)) {
                onStatus(OptStatus.Failed("Unexpected network interface names. Optimization mode can't start.")); return@post
            }
            val r = RootShell.run(Qos.setupScript(), 20)
            if (!r.ok) {
                onStatus(OptStatus.Failed(if (r.code == -1) "No root access. Grant SocksTether root, or turn Optimization mode off." else "Couldn't set up traffic rules: ${r.output.lines().lastOrNull().orEmpty()}"))
                return@post
            }
            TetherState.log("Optimization on: watching $clientIface, upstream $outIface")
            onStatus(OptStatus.On("Optimization on · balanced"))
            handler.post(tick)
        }
    }

    private fun step() {
        val out = RootShell.run(Qos.readScript(clientIface, outIface), 15)
        if (!out.ok) {
            if (++failures >= 3) { failures = 0; onStatus(OptStatus.Failed("Lost root access while optimizing: ${out.output.lines().lastOrNull().orEmpty()}")) }
            return
        }
        failures = 0
        val reading = Qos.parseReading(out.output)
        val fresh = reading.clients.filter { it !in known }
        if (fresh.isNotEmpty()) {
            RootShell.run(Qos.ensureAccountingScript(fresh), 10)
            known.addAll(fresh)
        }
        val now = System.currentTimeMillis()
        val seconds = (now - prevAt) / 1000.0
        val rates = if (prevAt == 0L) emptyMap() else reading.counters.mapNotNull { (ip, c) ->
            prev[ip]?.let { ip to Qos.rates(it, c, seconds) }
        }.toMap()
        prev = reading.counters; prevAt = now

        val d = tracker.update(now, rates, reading.rttMs)
        if (d.caps != lastCaps) {
            RootShell.run(Qos.capScript(clientIface, d.caps), 10)
            lastCaps = d.caps
            TetherState.log(if (d.caps.isEmpty()) "Optimization: limits removed" else "Optimization: holding back ${d.caps.size} device(s) so a game keeps low ping")
        }
        onStatus(OptStatus.On(d.summary))
    }

    /** Removes every rule we added. Blocks briefly so the rules are gone before the service is. */
    fun stop() {
        stopped = true
        handler.removeCallbacksAndMessages(null)
        val done = CountDownLatch(1)
        handler.post { RootShell.run(Qos.teardownScript(), 10); done.countDown() }
        done.await(12, TimeUnit.SECONDS)
        thread.quitSafely()
    }

    private companion object { const val INTERVAL_MS = 3_000L }
}
