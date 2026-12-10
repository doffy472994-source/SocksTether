package dev.itsricky.sockstether

import android.os.Handler
import android.os.HandlerThread
import dev.itsricky.sockstether.root.Qos
import dev.itsricky.sockstether.root.RootNat
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Watches the hotspot's devices every few seconds: who is connected, how much each one moves, and (if
 * [autoPriority], i.e. Performance mode) who is gaming or downloading so downloads can be held back to keep
 * ping low (see [Qos]). It also applies the user's per-device speed limits and blocks.
 * Runs only while root mode is up, on the hotspot's own interfaces.
 */
class QosEngine(
    val clientIface: String,
    val outIface: String,
    private val autoPriority: Boolean,
    private val onStatus: (OptStatus) -> Unit,
    private val onConnected: (Device) -> Unit,
) {
    private class Track(var usedBytes: Long = 0, val history: ArrayDeque<Float> = ArrayDeque(), val since: Long = System.currentTimeMillis())

    private val thread = HandlerThread("qos").also { it.start() }
    private val handler = Handler(thread.looper)
    private val tracker = Qos.Tracker()
    private val known = HashSet<String>()
    private val tracks = HashMap<String, Track>() // by MAC
    private var prev: Map<String, Qos.Counters> = emptyMap()
    private var prevAt = 0L
    private var lastCaps: Map<String, Qos.Cap> = emptyMap()
    @Volatile private var stopped = false
    private var failures = 0
    private var firstTick = true

    private val tick = object : Runnable {
        override fun run() {
            if (stopped) return
            try { step() } catch (e: Exception) { TetherState.log("Devices: ${e.message}") }
            if (!stopped) handler.postDelayed(this, INTERVAL_MS)
        }
    }

    fun start() {
        onStatus(OptStatus.Starting)
        handler.post {
            if (!RootNat.validIface(clientIface) || !RootNat.validIface(outIface)) {
                onStatus(OptStatus.Failed("Unexpected network interface names. The device monitor can't start.")); return@post
            }
            val r = RootShell.run(Qos.setupScript(), 20)
            if (!r.ok) {
                onStatus(OptStatus.Failed(if (r.code == -1) "No root access. Grant SocksTether root, or turn Root mode off." else "Couldn't set up traffic rules: ${r.output.lines().lastOrNull().orEmpty()}"))
                return@post
            }
            TetherState.log("Device monitor on: $clientIface, upstream $outIface" + if (autoPriority) ", Performance mode on" else "")
            onStatus(OptStatus.On(if (autoPriority) "Performance on · balanced" else ""))
            handler.post(tick)
        }
    }

    private fun step() {
        val out = RootShell.run(Qos.readScript(clientIface, outIface), 15)
        if (!out.ok) {
            if (++failures >= 3) { failures = 0; onStatus(OptStatus.Failed("Lost root access: ${out.output.lines().lastOrNull().orEmpty()}")) }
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
        val deltaBytes = reading.counters.mapValues { (ip, c) -> prev[ip]?.let { p -> maxOf(0L, c.upBytes - p.upBytes) + maxOf(0L, c.downBytes - p.downBytes) } ?: 0L }
        prev = reading.counters; prevAt = now

        // the user's choices per device
        val byIp = reading.clients.mapNotNull { ip -> reading.macs[ip]?.let { ip to it } }.toMap()
        val forced = HashMap<String, Qos.Kind>()
        val userCaps = HashMap<String, Qos.Cap>()
        for ((ip, mac) in byIp) {
            when (Devices.priority(mac)) {
                Priority.GAMING -> forced[ip] = Qos.Kind.GAME
                Priority.DOWNLOAD -> forced[ip] = Qos.Kind.BULK
                Priority.AUTO -> {}
            }
            val lim = Devices.limit(mac)
            val blocked = Devices.blocked(mac)
            if (blocked || lim != null) userCaps[ip] = Qos.Cap(lim, lim, blocked)
        }

        val d = tracker.update(now, rates, reading.rttMs, if (autoPriority) forced else emptyMap())
        val caps = Qos.mergeCaps(if (autoPriority) d.caps else emptyMap(), userCaps)
        if (caps != lastCaps) {
            RootShell.run(Qos.capScript(clientIface, caps), 10)
            lastCaps = caps
            TetherState.log(if (caps.isEmpty()) "Limits removed" else "Limiting ${caps.size} device(s)")
        }

        val list = byIp.map { (ip, mac) ->
            val tr = tracks.getOrPut(mac) { Track() }
            tr.usedBytes += deltaBytes[ip] ?: 0L
            val r = rates[ip]
            tr.history.addLast(((r?.downBps ?: 0.0) / 1_000_000.0).toFloat())
            while (tr.history.size > 12) tr.history.removeFirst()
            Device(
                mac = mac, ip = ip, name = Devices.name(mac) ?: Devices.defaultName(ip),
                kind = if (autoPriority || forced[ip] != null) tracker.kindOf(ip).takeIf { autoPriority } ?: Qos.Kind.NORMAL else Qos.Kind.NORMAL,
                priority = Devices.priority(mac), downBps = r?.downBps ?: 0.0, upBps = r?.upBps ?: 0.0, pingMs = reading.rttMs,
                usedBytes = tr.usedBytes, history = tr.history.toList(), limitBps = Devices.limit(mac), blocked = Devices.blocked(mac),
                notify = Devices.notify(mac), connectedAt = tr.since,
            )
        }.sortedBy { it.ip }
        val before = Devices.list.value.map { it.mac }.toSet()
        Devices.list.value = list
        Devices.blockedIps = list.filter { it.blocked }.map { it.ip }.toSet()
        if (!firstTick) list.filter { it.mac !in before && it.notify }.forEach(onConnected)
        firstTick = false

        onStatus(OptStatus.On(if (autoPriority) d.summary else ""))
    }

    /** Removes every rule we added. Blocks briefly so the rules are gone before the service is. */
    fun stop() {
        stopped = true
        handler.removeCallbacksAndMessages(null)
        val done = CountDownLatch(1)
        handler.post { RootShell.run(Qos.teardownScript(), 10); done.countDown() }
        done.await(12, TimeUnit.SECONDS)
        thread.quitSafely()
        Devices.list.value = emptyList()
    }

    private companion object { const val INTERVAL_MS = 3_000L }
}
