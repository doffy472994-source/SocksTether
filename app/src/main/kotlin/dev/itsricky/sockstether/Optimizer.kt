package dev.itsricky.sockstether

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import dev.itsricky.sockstether.root.Optimize

/**
 * Optimization mode: while sharing, a rooted phone gets everything else out of the way (see [Optimize]).
 * The previous settings are saved to disk first, so they come back when sharing stops, when the mode is
 * turned off, or the next time the app opens if the phone rebooted or the app died in between.
 */
class Optimizer(private val ctx: Context) {
    private val thread = HandlerThread("optimizer").also { it.start() }
    private val handler = Handler(thread.looper)
    private val sweep = object : Runnable {
        override fun run() {
            RootShell.run(Optimize.sweepScript(ctx.packageName), 60)
            handler.postDelayed(this, SWEEP_MS)
        }
    }

    fun start(onStatus: (OptStatus) -> Unit) {
        onStatus(OptStatus.Starting)
        handler.post {
            restoreLeftover(ctx) // never stack a second change on top of an unrestored one
            val r = RootShell.run(Optimize.applyScript(ctx.packageName), 90)
            val snap = Optimize.Snapshot.parse(r.output)
            if (!r.ok || snap == null) {
                onStatus(OptStatus.Failed(if (r.code == -1) "No root access. Grant SocksTether root, or turn Optimization mode off." else "Couldn't apply: ${r.output.lines().lastOrNull().orEmpty()}"))
                return@post
            }
            prefs(ctx).edit().putString(KEY, snap.encode()).apply()
            TetherState.log("Optimization on: other apps stopped, Data Saver and Battery Saver on")
            onStatus(OptStatus.On)
            handler.postDelayed(sweep, SWEEP_MS)
        }
    }

    /** Blocks briefly so the settings are back before the service goes away. */
    fun stop() {
        handler.removeCallbacksAndMessages(null)
        val done = java.util.concurrent.CountDownLatch(1)
        handler.post { restoreLeftover(ctx); done.countDown() }
        done.await(15, java.util.concurrent.TimeUnit.SECONDS)
        thread.quitSafely()
    }

    companion object {
        private const val KEY = "snapshot"
        private const val SWEEP_MS = 5 * 60_000L
        private fun prefs(c: Context) = c.getSharedPreferences("optimize", Context.MODE_PRIVATE)

        /** Puts back whatever a previous optimization changed. Does nothing if nothing is pending. */
        fun restoreLeftover(c: Context) {
            val snap = Optimize.Snapshot.decode(prefs(c).getString(KEY, null)) ?: return
            val r = RootShell.run(Optimize.restoreScript(snap), 30)
            if (r.ok) prefs(c).edit().remove(KEY).apply()
            TetherState.log(if (r.ok) "Optimization off: phone settings restored" else "Couldn't restore settings: ${r.output}")
        }

        fun hasLeftover(c: Context) = prefs(c).getString(KEY, null) != null
    }
}
