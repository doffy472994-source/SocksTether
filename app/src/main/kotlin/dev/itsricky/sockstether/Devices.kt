package dev.itsricky.sockstether

import android.content.Context
import dev.itsricky.sockstether.root.Qos
import dev.itsricky.sockstether.root.RequestLog
import kotlinx.coroutines.flow.MutableStateFlow

enum class Priority { AUTO, GAMING, DOWNLOAD }

/** One device on our hotspot, as shown on the Devices screens. */
data class Device(
    val mac: String,
    val ip: String,
    val name: String,
    val kind: Qos.Kind,
    val priority: Priority,
    val downBps: Double,
    val upBps: Double,
    val pingMs: Int?,
    val usedBytes: Long,
    val history: List<Float>,
    val limitBps: Long?,
    val blocked: Boolean,
    val notify: Boolean,
    val connectedAt: Long,
)

/**
 * Process-wide device state: the live list (written by [QosEngine]), what each device has asked for
 * ([log], written by [DnsProxy]) and the user's per-device choices, which are saved on the phone.
 */
object Devices {
    val list = MutableStateFlow<List<Device>>(emptyList())
    val log = RequestLog()
    @Volatile var adblock = false
    @Volatile var blockedIps: Set<String> = emptySet()
    private var prefs: android.content.SharedPreferences? = null

    fun init(ctx: Context) {
        if (prefs == null) prefs = ctx.applicationContext.getSharedPreferences("devices", Context.MODE_PRIVATE)
    }

    fun name(mac: String): String? = prefs?.getString("n.$mac", null)
    fun priority(mac: String): Priority = runCatching { Priority.valueOf(prefs?.getString("p.$mac", null) ?: "AUTO") }.getOrDefault(Priority.AUTO)
    fun limit(mac: String): Long? = prefs?.getLong("l.$mac", 0L)?.takeIf { it > 0 }
    fun blocked(mac: String) = prefs?.getBoolean("b.$mac", false) ?: false
    fun notify(mac: String) = prefs?.getBoolean("y.$mac", false) ?: false

    private fun patch(mac: String, f: (Device) -> Device) {
        list.value = list.value.map { if (it.mac == mac) f(it) else it }
        blockedIps = list.value.filter { it.blocked }.map { it.ip }.toSet()
    }

    fun setName(mac: String, v: String) { prefs?.edit()?.putString("n.$mac", v.trim().take(24))?.apply(); patch(mac) { it.copy(name = v.trim().take(24).ifBlank { it.name }) } }
    fun setPriority(mac: String, v: Priority) { prefs?.edit()?.putString("p.$mac", v.name)?.apply(); patch(mac) { it.copy(priority = v) } }
    fun setLimit(mac: String, bps: Long?) { prefs?.edit()?.putLong("l.$mac", bps ?: 0L)?.apply(); patch(mac) { it.copy(limitBps = bps) } }
    fun setBlocked(mac: String, v: Boolean) { prefs?.edit()?.putBoolean("b.$mac", v)?.apply(); patch(mac) { it.copy(blocked = v) } }
    fun setNotify(mac: String, v: Boolean) { prefs?.edit()?.putBoolean("y.$mac", v)?.apply(); patch(mac) { it.copy(notify = v) } }

    /** Forgets everything saved about a device (name, priority, limit, block, alert) and its request history. */
    fun forget(mac: String) {
        val d = list.value.firstOrNull { it.mac == mac }
        prefs?.edit()?.remove("n.$mac")?.remove("p.$mac")?.remove("l.$mac")?.remove("b.$mac")?.remove("y.$mac")?.apply()
        d?.let { log.clear(it.ip) }
        patch(mac) { it.copy(name = defaultName(it.ip), priority = Priority.AUTO, limitBps = null, blocked = false, notify = false) }
    }

    fun defaultName(ip: String) = "Device ${ip.substringAfterLast('.')}"

    fun requestsCsv(ip: String): String = buildString {
        appendLine("domain,category,count,blocked,last_seen")
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
        for (e in log.entries(ip)) appendLine("${e.domain},${e.category.name.lowercase()},${e.count},${e.blocked},${fmt.format(java.util.Date(e.lastAt))}")
    }
}
