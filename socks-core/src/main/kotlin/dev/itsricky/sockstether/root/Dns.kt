package dev.itsricky.sockstether.root

/** Just enough DNS to read what a device asks for, answer "no such name", and sort names into rough categories. */
object Dns {
    data class Question(val id: Int, val name: String, val type: Int, val end: Int)

    /** Reads the first question of a DNS query. Null if the packet is not a plain query. */
    fun parseQuestion(p: ByteArray, len: Int = p.size): Question? {
        if (len < 17) return null
        val flags = ((p[2].toInt() and 0xff) shl 8) or (p[3].toInt() and 0xff)
        if (flags and 0x8000 != 0) return null // a response, not a query
        val qd = ((p[4].toInt() and 0xff) shl 8) or (p[5].toInt() and 0xff)
        if (qd < 1) return null
        var i = 12
        val sb = StringBuilder()
        while (true) {
            if (i >= len) return null
            val l = p[i].toInt() and 0xff
            if (l == 0) { i++; break }
            if (l and 0xC0 != 0 || i + 1 + l > len) return null
            if (sb.isNotEmpty()) sb.append('.')
            for (k in 0 until l) sb.append((p[i + 1 + k].toInt() and 0xff).toChar())
            i += 1 + l
        }
        if (i + 4 > len) return null
        val type = ((p[i].toInt() and 0xff) shl 8) or (p[i + 1].toInt() and 0xff)
        return Question(((p[0].toInt() and 0xff) shl 8) or (p[1].toInt() and 0xff), sb.toString().lowercase(), type, i + 4)
    }

    /** A reply saying the name does not exist, built from the query. */
    fun nxdomain(query: ByteArray, q: Question): ByteArray {
        val r = query.copyOf(q.end)
        r[2] = (0x81).toByte()  // QR, recursion desired
        r[3] = (0x83).toByte()  // recursion available, RCODE 3 (NXDOMAIN)
        r[6] = 0; r[7] = 0; r[8] = 0; r[9] = 0; r[10] = 0; r[11] = 0 // no answers, no authority, no extra
        return r
    }

    enum class Category { GAMES, SOCIAL, VIDEO, ADS, SYSTEM, OTHER }

    private val ADS = setOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com", "google-analytics.com",
        "googletagmanager.com", "app-measurement.com", "adnxs.com", "taboola.com", "outbrain.com", "scorecardresearch.com",
        "moatads.com", "adsrvr.org", "criteo.com", "criteo.net", "pubmatic.com", "rubiconproject.com", "openx.net",
        "amazon-adsystem.com", "applovin.com", "ironsrc.com", "supersonicads.com", "adcolony.com", "vungle.com",
        "chartboost.com", "inmobi.com", "mopub.com", "flurry.com", "appsflyer.com", "adjust.com", "unityads.unity3d.com",
        "analytics.tiktok.com", "ads.tiktok.com", "ads.youtube.com", "ads.yahoo.com", "advertising.com", "adform.net",
    )
    private val GAMES = setOf(
        "roblox.com", "rbxcdn.com", "epicgames.com", "steampowered.com", "steamcontent.com", "steamstatic.com",
        "riotgames.com", "leagueoflegends.com", "activision.com", "callofduty.com", "supercell.net", "supercell.com",
        "nintendo.net", "playstation.net", "xboxlive.com", "ea.com", "ubisoft.com", "minecraft.net", "mojang.com",
        "blizzard.com", "battle.net", "garena.com", "mihoyo.com", "hoyoverse.com", "fortnite.com", "pubgmobile.com",
    )
    private val SOCIAL = setOf(
        "facebook.com", "fbcdn.net", "instagram.com", "whatsapp.net", "whatsapp.com", "messenger.com", "discord.com",
        "discord.gg", "discordapp.com", "discordapp.net", "twitter.com", "x.com", "twimg.com", "tiktok.com", "tiktokcdn.com",
        "snapchat.com", "reddit.com", "redd.it", "telegram.org", "t.me", "linkedin.com", "pinterest.com", "signal.org",
    )
    private val VIDEO = setOf(
        "youtube.com", "googlevideo.com", "ytimg.com", "netflix.com", "nflxvideo.net", "nflximg.net", "twitch.tv", "ttvnw.net",
        "hulu.com", "disneyplus.com", "primevideo.com", "spotify.com", "scdn.co", "vimeo.com", "hbomax.com", "max.com",
    )
    private val SYSTEM = setOf(
        "apple.com", "icloud.com", "mzstatic.com", "microsoft.com", "windowsupdate.com", "msftconnecttest.com", "live.com",
        "googleapis.com", "gstatic.com", "gvt1.com", "gvt2.com", "android.com", "samsung.com", "samsungcloud.com",
        "samsungapps.com", "ubuntu.com", "mozilla.org", "mozilla.com", "cloudflare.com", "cloudflare-dns.com",
    )

    /** True if [domain] or any parent of it is in [set], e.g. ads.x.doubleclick.net matches doubleclick.net. */
    private fun matches(domain: String, set: Set<String>): Boolean {
        var d = domain.trimEnd('.').lowercase()
        while (true) {
            if (d in set) return true
            val dot = d.indexOf('.')
            if (dot < 0) return false
            d = d.substring(dot + 1)
        }
    }

    fun isAd(domain: String) = matches(domain, ADS)

    fun categorize(domain: String): Category = when {
        matches(domain, ADS) -> Category.ADS
        matches(domain, GAMES) -> Category.GAMES
        matches(domain, SOCIAL) -> Category.SOCIAL
        matches(domain, VIDEO) -> Category.VIDEO
        matches(domain, SYSTEM) -> Category.SYSTEM
        else -> Category.OTHER
    }
}

/** What each device has looked up. In memory only; the newest entries win when it gets long. */
class RequestLog(private val clock: () -> Long = System::currentTimeMillis, private val maxDomains: Int = 300) {
    data class Entry(val domain: String, val category: Dns.Category, val count: Int, val lastAt: Long, val blocked: Boolean)

    private class Slot(var count: Int, var lastAt: Long, var blocked: Boolean)
    private val perDevice = HashMap<String, LinkedHashMap<String, Slot>>()
    private val hours = HashMap<String, LongArray>() // 24 hourly buckets of "epoch hour -> count": index = epochHour % 24, plus the hour it belongs to
    private val hourStamp = HashMap<String, LongArray>()

    @Synchronized
    fun record(device: String, domain: String, blocked: Boolean) {
        val now = clock()
        val m = perDevice.getOrPut(device) { LinkedHashMap() }
        val s = m.getOrPut(domain) { Slot(0, now, blocked) }
        // A and AAAA lookups for the same name arrive together: count them once.
        if (s.count > 0 && now - s.lastAt < 1_000 && s.blocked == blocked) { s.lastAt = now; return }
        s.count++; s.lastAt = now; s.blocked = blocked
        m.remove(domain); m[domain] = s // most recent last
        while (m.size > maxDomains) m.remove(m.keys.first())
        val h = now / 3_600_000
        val idx = Math.floorMod(h, 24L).toInt()
        val counts = hours.getOrPut(device) { LongArray(24) }
        val stamps = hourStamp.getOrPut(device) { LongArray(24) { -1 } }
        if (stamps[idx] != h) { stamps[idx] = h; counts[idx] = 0 }
        counts[idx]++
    }

    /** Newest first. */
    @Synchronized
    fun entries(device: String): List<Entry> =
        perDevice[device]?.entries?.reversed()?.map { (d, s) -> Entry(d, Dns.categorize(d), s.count, s.lastAt, s.blocked) } ?: emptyList()

    /** Requests per hour for the last 24 hours, oldest first (the last item is the current hour). */
    @Synchronized
    fun hourly(device: String): IntArray {
        val now = clock() / 3_600_000
        val counts = hours[device]; val stamps = hourStamp[device]
        return IntArray(24) { i ->
            val h = now - 23 + i
            val idx = Math.floorMod(h, 24L).toInt()
            if (counts != null && stamps != null && stamps[idx] == h) counts[idx].toInt() else 0
        }
    }

    @Synchronized fun total(device: String) = perDevice[device]?.values?.sumOf { it.count } ?: 0
    @Synchronized fun blocked(device: String) = perDevice[device]?.values?.filter { it.blocked }?.sumOf { it.count } ?: 0
    @Synchronized fun clear(device: String) { perDevice.remove(device); hours.remove(device); hourStamp.remove(device) }
    @Synchronized fun clearAll() { perDevice.clear(); hours.clear(); hourStamp.clear() }
}
