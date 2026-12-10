package dev.itsricky.sockstether

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import dev.itsricky.sockstether.socks.Credentials
import dev.itsricky.sockstether.socks.DefaultOutbound
import dev.itsricky.sockstether.socks.Outbound
import dev.itsricky.sockstether.socks.Socks5Server
import java.io.IOException

class TetherService : Service() {
    private var server: Socks5Server? = null
    private var cellular: CellularOutbound? = null
    private var hotspot: HotspotController? = null
    private var root: RootTether? = null
    private var qos: QosEngine? = null
    private var wake: PowerManager.WakeLock? = null
    private var cfg = Config()
    private val handler = Handler(Looper.getMainLooper())
    private val clientPoll = object : Runnable {
        override fun run() {
            hotspot?.requestClientCount { TetherState.clients.value = it }
            handler.postDelayed(this, 3000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> if (!TetherState.running.value) startAll() else Unit
            else -> shutdown() // ACTION_STOP, or a null restart intent
        }
        return START_NOT_STICKY
    }

    private fun startAll() {
        createChannel()
        ServiceCompat.startForeground(
            this, NOTIF_ID, notification("Starting…"),
            if (android.os.Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0,
        )
        cfg = ConfigStore(this).load()
        Devices.init(this)
        Devices.adblock = cfg.adblock
        Devices.log.clearAll()
        if (cfg.hotspot && !(ConfigStore.validHotspotName(cfg.hotspotName) && ConfigStore.validHotspotPass(cfg.hotspotPass))) {
            TetherState.log("Refusing to start: invalid hotspot name or password")
            shutdown(); return
        }
        if (cfg.proxy && !cfg.hotspot && cfg.auth && (cfg.user.isEmpty() || cfg.pass.isEmpty())) {
            TetherState.log("Refusing to start: authentication is on but username or password is empty")
            shutdown(); return
        }

        if (cfg.proxy) {
            val outbound: Outbound = if (cfg.cellular) CellularOutbound(this).also { it.start(); cellular = it } else DefaultOutbound()
            val srv = Socks5Server(
                port = cfg.port,
                outbound = outbound,
                credentials = cfg.proxyCredentials()?.let { (u, p) -> Credentials(u, p) },
                clientAllowed = NetInfo::isLocalClient,
                log = TetherState::log,
            )
            try {
                srv.start()
            } catch (e: IOException) {
                TetherState.log("Couldn't listen on port ${cfg.port}: ${e.message}")
                shutdown(); return
            }
            server = srv
            TetherState.server = srv
            TetherState.log("SOCKS5 proxy listening on port ${cfg.port}")
        } else if (cfg.cellular) {
            cellular = CellularOutbound(this).also { it.start() } // keeps mobile data up for the hotspot
        }
        TetherState.running.value = true
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sockstether:proxy").apply { acquire() }
        refreshNotification()

        if (cfg.hotspot) {
            hotspot = HotspotController(this).also {
                it.start(cfg.hotspotName, cfg.hotspotPass) { st ->
                    TetherState.hotspot.value = st
                    when (st) {
                        is HotspotStatus.On -> {
                            TetherState.log("Hotspot up: ${st.ssid}")
                            handler.removeCallbacks(clientPoll)
                            handler.post(clientPoll)
                            if (cfg.optimize && !cfg.root) {
                                TetherState.optimize.value = OptStatus.Failed("Performance mode works on top of Root mode. Turn Root mode on, or turn Performance off.")
                            }
                            if (cfg.root && root == null) {
                                root = RootTether(this, cfg.cellular) { rs ->
                                    TetherState.root.value = rs
                                    if (rs is RootStatus.On) startQos(st.iface, rs.upstream)
                                    refreshNotification()
                                }
                                    .also { r -> r.start(st.iface) }
                            }
                        }
                        is HotspotStatus.Failed -> TetherState.log("Hotspot failed: ${st.reason}")
                        else -> {}
                    }
                    refreshNotification()
                }
            }
        } else {
            TetherState.hotspot.value = HotspotStatus.Off
        }
    }

    /** (Re)starts optimization when root mode comes up, or when the upstream interface changes. */
    private fun startQos(clientIface: String?, outIface: String) {
        if (clientIface == null) return
        val cur = qos
        if (cur != null && cur.clientIface == clientIface && cur.outIface == outIface) return
        runCatching { cur?.stop() }
        qos = QosEngine(clientIface, outIface, cfg.optimize, { os -> TetherState.optimize.value = os; refreshNotification() }, ::notifyConnected).also { it.start() }
    }

    private fun refreshNotification() {
        val ip = NetInfo.localAddresses().firstOrNull { it.clientFacing }?.ip
        val rootOn = TetherState.root.value is RootStatus.On
        val opt = if (TetherState.optimize.value is OptStatus.On) " · performance" else ""
        val base = if (rootOn) "Root tethering on" else if (!cfg.proxy) "Hotspot on" else if (ip != null) "SOCKS5 on $ip:${cfg.port}" else "SOCKS5 on port ${cfg.port}"
        val text = base + opt
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(text))
    }

    private fun shutdown() {
        handler.removeCallbacks(clientPoll)
        TetherState.clients.value = 0
        runCatching { server?.stop() }
        runCatching { root?.stop() }
        runCatching { qos?.stop() }
        runCatching { hotspot?.stop() }
        runCatching { cellular?.close() }
        runCatching { wake?.takeIf { it.isHeld }?.release() }
        server = null; hotspot = null; root = null; qos = null; cellular = null; wake = null
        TetherState.server = null
        TetherState.running.value = false
        TetherState.hotspot.value = HotspotStatus.Off
        TetherState.root.value = RootStatus.Off
        TetherState.optimize.value = OptStatus.Off
        TetherState.log("Stopped")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (TetherState.running.value) shutdown()
        super.onDestroy()
    }

    private fun notifyConnected(d: Device) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(DEVICE_CHANNEL, "Device alerts", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(1000 + (d.mac.hashCode() and 0xfff), Notification.Builder(this, DEVICE_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_tether).setContentTitle("${d.name} connected")
            .setContentText("${d.ip} joined your hotspot").setContentIntent(open).setAutoCancel(true).build())
    }

    private fun createChannel() {
        val ch = NotificationChannel(CHANNEL, "Proxy status", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, TetherService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_tether)
            .setContentTitle("SocksTether")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_stat_tether), "Stop", stop).build())
            .build()
    }

    companion object {
        const val DEVICE_CHANNEL = "devices"
        const val ACTION_START = "dev.itsricky.sockstether.START"
        const val ACTION_STOP = "dev.itsricky.sockstether.STOP"
        private const val CHANNEL = "proxy"
        private const val NOTIF_ID = 1
    }
}
