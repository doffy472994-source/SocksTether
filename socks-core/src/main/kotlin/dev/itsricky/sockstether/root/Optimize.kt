package dev.itsricky.sockstether.root

/**
 * Pure logic for "optimization mode": while the hotspot is up, a rooted phone stops everything that
 * is not needed to keep the hotspot running. It only uses switches that are fully reversible and
 * survive no reboot surprises:
 *  - Data Saver on (apps can't use mobile data in the background; tethered traffic is unaffected),
 *  - Battery Saver on,
 *  - Bluetooth off,
 *  - every user-installed app is force-stopped, except this app, the keyboard, the dialer, SMS and the launcher.
 * Before anything is changed the previous values are captured, so [restoreScript] puts them back exactly.
 * It never touches SystemUI, the radios the hotspot needs, or system apps.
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

    /** Force-stops user apps except the ones that must keep working. Safe to repeat. */
    fun sweepScript(ownPackage: String): String {
        require(PKG.matches(ownPackage)) { "bad package" }
        return """
KEEP=" $ownPackage "
IME=${'$'}(settings get secure default_input_method 2>/dev/null | cut -d/ -f1)
KEEP="${'$'}KEEP${'$'}IME "
for R in DIALER SMS HOME; do
  H=${'$'}(cmd role get-role-holders --user 0 android.app.role.${'$'}R 2>/dev/null | tr ',\r\n' '   ')
  KEEP="${'$'}KEEP${'$'}H "
done
for P in ${'$'}(pm list packages -3 2>/dev/null | sed 's/^package://'); do
  case "${'$'}KEEP" in
    *" ${'$'}P "*) ;;
    *) am force-stop "${'$'}P" >/dev/null 2>&1 ;;
  esac
done
echo SWEPT
""".trimStart()
    }

    /** Captures the current settings (prints `SNAP_*=`), then applies the optimizations. */
    fun applyScript(ownPackage: String): String = """
echo "SNAP_BT=${'$'}(settings get global bluetooth_on 2>/dev/null)"
echo "SNAP_LP=${'$'}(settings get global low_power 2>/dev/null)"
echo "SNAP_RB=${'$'}(cmd netpolicy get restrict-background 2>/dev/null | grep -qi enabled && echo 1 || echo 0)"
cmd netpolicy set restrict-background true >/dev/null 2>&1
settings put global low_power 1 >/dev/null 2>&1
svc bluetooth disable >/dev/null 2>&1
""".trimStart() + sweepScript(ownPackage)

    fun restoreScript(s: Snapshot): String = buildString {
        if (s.dataSaver == "0") appendLine("cmd netpolicy set restrict-background false >/dev/null 2>&1")
        if (s.batterySaver == "0") appendLine("settings put global low_power 0 >/dev/null 2>&1")
        if (s.bluetooth == "1") appendLine("svc bluetooth enable >/dev/null 2>&1")
        appendLine("echo RESTORED")
    }
}
