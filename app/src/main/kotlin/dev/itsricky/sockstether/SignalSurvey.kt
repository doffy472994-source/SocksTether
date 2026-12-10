package dev.itsricky.sockstether

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.telephony.CellSignalStrength
import android.telephony.CellSignalStrengthGsm
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.CellSignalStrengthTdscdma
import android.telephony.CellSignalStrengthWcdma
import android.telephony.TelephonyManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class SignalReading(val dbm: Int, val level: Int, val tech: String)

data class Spot(val id: Int, val name: String, val dbm: Int, val tech: String, val mbps: Double? = null)

/** Signal finder: walk around, save spots, see which one has the best mobile signal. */
object SignalSurvey {
    val live = MutableStateFlow<SignalReading?>(null)
    val spots = MutableStateFlow<List<Spot>>(emptyList())
    val error = MutableStateFlow<String?>(null)

    private val recent = ArrayDeque<Triple<Long, Int, String>>() // time, dbm, tech
    private var nextId = 1

    fun quality(dbm: Int) = when {
        dbm >= -85 -> "Excellent"
        dbm >= -95 -> "Good"
        dbm >= -105 -> "Fair"
        else -> "Poor"
    }

    fun read(ctx: Context): SignalReading? {
        if (Build.VERSION.SDK_INT < 29) { error.value = "The signal finder needs Android 10 or newer."; return null }
        val tm = ctx.getSystemService(TelephonyManager::class.java) ?: run { error.value = "No mobile radio found."; return null }
        val ss = try { tm.signalStrength } catch (e: SecurityException) {
            error.value = "Allow the Phone permission so the app can read signal strength."; return null
        }
        val best = ss?.cellSignalStrengths?.filter { it.dbm in -140..-30 }?.maxByOrNull { it.dbm }
        if (best == null) { error.value = "No mobile signal reading. Is there a SIM with service?"; return null }
        error.value = null
        return SignalReading(best.dbm, best.level, tech(best))
    }

    private fun tech(s: CellSignalStrength) = when (s) {
        is CellSignalStrengthNr -> "5G"
        is CellSignalStrengthLte -> "4G"
        is CellSignalStrengthWcdma, is CellSignalStrengthTdscdma -> "3G"
        is CellSignalStrengthGsm -> "2G"
        else -> "?"
    }

    /** Take one reading now (call about once a second while the finder is on). */
    fun sample(ctx: Context) {
        val r = read(ctx)
        live.value = r
        if (r != null) synchronized(recent) {
            val now = System.currentTimeMillis()
            recent.addLast(Triple(now, r.dbm, r.tech))
            while (recent.isNotEmpty() && now - recent.first().first > 30_000) recent.removeFirst()
        }
    }

    /** Saves the average of the last [windowMs] of readings as a named spot, or returns null if there were none. */
    fun saveSpot(name: String, windowMs: Long = 8_000): Spot? {
        val now = System.currentTimeMillis()
        val pts = synchronized(recent) { recent.filter { now - it.first <= windowMs } }
        if (pts.isEmpty()) return null
        val avg = pts.map { it.second }.average().toInt()
        val tech = pts.groupingBy { it.third }.eachCount().maxByOrNull { it.value }?.key ?: "?"
        val spot = Spot(nextId++, name, avg, tech)
        spots.value = spots.value + spot
        return spot
    }

    fun rename(id: Int, name: String) {
        spots.value = spots.value.map { if (it.id == id) it.copy(name = name) else it }
    }

    /** +1 if the last few seconds are clearly stronger than the few before, -1 if weaker, 0 if about the same, null if too little data. */
    fun trend(): Int? {
        val now = System.currentTimeMillis()
        val pts = synchronized(recent) { recent.toList() }
        val newer = pts.filter { now - it.first <= 4_000 }.map { it.second }
        val older = pts.filter { now - it.first in 4_001..8_000 }.map { it.second }
        if (newer.size < 2 || older.size < 2) return null
        val d = newer.average() - older.average()
        return when { d >= 2 -> 1; d <= -2 -> -1; else -> 0 }
    }

    fun setSpeed(id: Int, mbps: Double?) {
        spots.value = spots.value.map { if (it.id == id) it.copy(mbps = mbps) else it }
    }

    fun clear() { spots.value = emptyList(); synchronized(recent) { recent.clear() } }

    /**
     * Downloads ~10 MB over mobile data (not Wi-Fi) and returns the speed in Mbit/s, or null if
     * there's no mobile data or the test failed.
     */
    suspend fun speedTest(ctx: Context): Double? = withContext(Dispatchers.IO) {
        val cm = ctx.applicationContext.getSystemService(ConnectivityManager::class.java)
        val got = CompletableDeferred<Network?>()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { got.complete(network) }
            override fun onUnavailable() { got.complete(null) }
        }
        try {
            cm.requestNetwork(
                NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                    .build(),
                cb, 8000,
            )
            val net = got.await() ?: return@withContext null
            val conn = net.openConnection(URL("https://speed.cloudflare.com/__down?bytes=10000000")) as HttpURLConnection
            conn.connectTimeout = 6000; conn.readTimeout = 8000
            conn.inputStream.use { input ->
                val buf = ByteArray(64 * 1024)
                var total = 0L
                var first = input.read(buf)
                if (first <= 0) return@withContext null
                val start = System.nanoTime()
                total += first
                val deadline = start + 10_000_000_000L
                while (System.nanoTime() < deadline) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                }
                val secs = (System.nanoTime() - start) / 1e9
                if (secs < 0.2) null else total * 8 / secs / 1e6
            }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { cm.unregisterNetworkCallback(cb) }
        }
    }
}
