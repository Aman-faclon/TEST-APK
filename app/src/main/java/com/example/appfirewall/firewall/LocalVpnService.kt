package com.example.appfirewall.firewall

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import com.example.appfirewall.MainActivity
import com.example.appfirewall.data.AppRepository
import kotlinx.coroutines.*
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * User-consented local VPN. Only packages added with addAllowedApplication()
 * are routed into this tunnel. Unselected apps bypass the VPN; they are not blocked.
 *
 * This starter observes IP packet metadata (IP version, protocol, destination IP).
 * It does not decrypt TLS/HTTPS or attribute individual packets to app UIDs.
 */
class LocalVpnService : VpnService() {
    companion object {
        const val ACTION_START = "com.example.appfirewall.START"
        const val ACTION_STOP = "com.example.appfirewall.STOP"
        private const val CHANNEL_ID = "local_firewall"
        private const val NOTIFICATION_ID = 42
    }

    private var tun: ParcelFileDescriptor? = null
    private var worker: Job? = null
    private val running = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopTunnel()
            ACTION_START -> startTunnel()
        }
        return START_STICKY
    }

    private fun startTunnel() {
        if (running.get()) return
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, notification("Starting local protection…"))

        try {
            val repo = AppRepository(this)
            val builder = Builder()
                .setSession("App Firewall AI")
                .addAddress("10.77.0.1", 32)
                .addRoute("0.0.0.0", 0)
                .setMtu(1500)
                .setBlocking(true)

            val selected = repo.protectedPackages()
            if (selected.isEmpty()) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return
            }

            selected.forEach { pkg ->
                try { builder.addAllowedApplication(pkg) } catch (_: Exception) { }
            }

            tun = builder.establish()
            if (tun == null) {
                stopSelf()
                return
            }
            running.set(true)
            worker = scope.launch { readPackets(tun!!) }
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, notification("Monitoring ${selected.size} selected app(s)"))
        } catch (e: Exception) {
            stopTunnel()
        }
    }

    private suspend fun readPackets(fd: ParcelFileDescriptor) = withContext(Dispatchers.IO) {
        val input = FileInputStream(fd.fileDescriptor)
        val buffer = ByteArray(32767)
        while (isActive && running.get()) {
            try {
                val length = input.read(buffer)
                if (length <= 0) continue
                val summary = PacketSummary.describe(buffer, length)
                // The MVP records only aggregate packet metadata in memory/log output.
                android.util.Log.i("AppFirewallAI", summary)
            } catch (_: Exception) {
                if (running.get()) delay(100)
            }
        }
    }

    private fun stopTunnel() {
        running.set(false)
        worker?.cancel()
        worker = null
        try { tun?.close() } catch (_: Exception) { }
        tun = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopTunnel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Local firewall", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("App Firewall AI")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentIntent(open)
                .setOngoing(true)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("App Firewall AI").setContentText(text)
                .setSmallIcon(android.R.drawable.ic_lock_lock).setOngoing(true).build()
        }
    }
}

object PacketSummary {
    fun describe(packet: ByteArray, length: Int): String {
        if (length < 20) return "Observed short packet ($length bytes)"
        val version = (packet[0].toInt() ushr 4) and 0xF
        return if (version == 4) {
            val protocol = packet[9].toInt() and 0xFF
            val dst = (packet[16].toInt() and 255).toString() + "." +
                (packet[17].toInt() and 255) + "." +
                (packet[18].toInt() and 255) + "." +
                (packet[19].toInt() and 255)
            "IPv4 packet protocol=$protocol destination=$dst bytes=$length"
        } else if (version == 6 && length >= 40) {
            "IPv6 packet nextHeader=${packet[6].toInt() and 255} bytes=$length"
        } else "Unknown packet version=$version bytes=$length"
    }
}
