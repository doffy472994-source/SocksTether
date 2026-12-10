package dev.itsricky.sockstether

import android.content.Context
import dev.itsricky.sockstether.root.Optimize

/**
 * Cleanup for the first version of optimization mode, which force-stopped apps and changed Data Saver,
 * Battery Saver and Bluetooth. If a phone ran that version and never restored (a crash or reboot), the old
 * settings come back the next time the app opens. Nothing here is used by the current mode ([QosEngine]).
 */
object Optimizer {
    private const val KEY = "snapshot"
    private fun prefs(c: Context) = c.getSharedPreferences("optimize", Context.MODE_PRIVATE)

    fun hasLeftover(c: Context) = prefs(c).getString(KEY, null) != null

    fun restoreLeftover(c: Context) {
        val snap = Optimize.Snapshot.decode(prefs(c).getString(KEY, null)) ?: return
        val r = RootShell.run(Optimize.restoreScript(snap), 30)
        if (r.ok) prefs(c).edit().remove(KEY).apply()
        TetherState.log(if (r.ok) "Old optimization settings restored" else "Couldn't restore old settings: ${r.output}")
    }
}
