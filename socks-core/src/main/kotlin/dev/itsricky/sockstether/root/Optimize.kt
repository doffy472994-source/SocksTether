package dev.itsricky.sockstether.root

/**
 * Only used to clean up after the first version of optimization mode (which force-stopped apps and turned on
 * Data Saver, Battery Saver and Bluetooth-off). A phone that ran that version and then crashed or rebooted gets
 * its old settings back the next time the app opens. The mode itself is now [Qos].
 */
object Optimize {
    private val PKG = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

    /** What the phone looked like before we changed it: Bluetooth, Battery Saver and Data Saver, each "0" or "1". */
    data class Snapshot(val bluetooth: String, val batterySaver: String, val dataSaver: String) {
        init {
            require(listOf(bluetooth, batterySaver, dataSaver).all { it == "0" || it == "1" }) { "bad snapshot" }
        }

        fun encode() = "$bluetooth$batterySaver$dataSaver"

        companion object {
            fun decode(s: String?): Snapshot? =
                if (s != null && s.length == 3 && s.all { it == '0' || it == '1' }) Snapshot(s.substring(0, 1), s.substring(1, 2), s.substring(2, 3)) else null

            /** Reads the `SNAP_*=` lines the apply script prints. Missing or odd values count as "off". */
            fun parse(output: String): Snapshot? {
                fun v(key: String) = Regex("^SNAP_$key=(.*)$", RegexOption.MULTILINE).find(output)?.groupValues?.get(1)?.trim()
                val bt = v("BT") ?: return null
                val lp = v("LP") ?: return null
                val rb = v("RB") ?: return null
                fun bit(x: String) = if (x == "1") "1" else "0"
                return Snapshot(bit(bt), bit(lp), bit(rb))
            }
        }
    }

    fun restoreScript(s: Snapshot): String = buildString {
        if (s.dataSaver == "0") appendLine("cmd netpolicy set restrict-background false >/dev/null 2>&1")
        if (s.batterySaver == "0") appendLine("settings put global low_power 0 >/dev/null 2>&1")
        if (s.bluetooth == "1") appendLine("svc bluetooth enable >/dev/null 2>&1")
        appendLine("echo RESTORED")
    }
}
