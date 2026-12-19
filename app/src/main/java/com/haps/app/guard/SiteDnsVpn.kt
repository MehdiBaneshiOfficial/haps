package com.haps.app.guard

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.VpnService
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.Settings
import android.text.format.DateFormat
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import androidx.core.app.NotificationCompat
import com.haps.app.util.Alarms
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** The only VPN route is the virtual DNS server. HTTPS connections use the underlying network. */
class SiteDnsVpn : VpnService() {
    private var tunnel: ParcelFileDescriptor? = null
    private var reader: Thread? = null
    private val workers = ThreadPoolExecutor(4, 4, 0, TimeUnit.MILLISECONDS, ArrayBlockingQueue(32),
        ThreadPoolExecutor.DiscardPolicy())

    private val handler = Handler(Looper.getMainLooper())
    private val warning by lazy { SiteFilterWarning(this, handler) }
    private val finishShutdown = Runnable { completeShutdown(this) }
    private val scheduleChanged = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == DEADLINE && tunnel != null) updateShutdownNotice()
    }

    override fun onCreate() {
        super.onCreate()
        prefs(this).registerOnSharedPreferenceChangeListener(scheduleChanged)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "فیلتر سایت‌ها", NotificationManager.IMPORTANCE_LOW),
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val remaining = remainingShutdown(this)
        if (remaining == 0L) {
            completeShutdown(this)
            return START_NOT_STICKY
        }
        if (tunnel != null) {
            updateShutdownNotice()
            return START_STICKY
        }
        startForeground(NOTICE, notification(remaining?.let { System.currentTimeMillis() + it } ?: 0L))

        val device = runCatching {
            Builder().setSession("فیلتر سایت‌های هاپس")
                .addAddress("192.0.2.1", 32)
                .addDnsServer("192.0.2.2")
                .addRoute("192.0.2.2", 32)
                .allowFamily(OsConstants.AF_INET6)
                .addDisallowedApplication(packageName)
                .setMtu(1500)
                .establish()
        }.getOrNull()
        if (device == null) {
            clearActivation(this)
            status.value = State.ERROR
            stopSelf()
            return START_NOT_STICKY
        }
        tunnel = device
        prefs(this).edit().putBoolean(ENABLED, true).apply()
        status.value = State.ON
        updateShutdownNotice()
        reader = Thread({ readQueries(device) }, "Haps DNS").apply { start() }
        return START_STICKY
    }

    private fun notification(deadline: Long): android.app.Notification {
        val screen = Intent(this, GuardActivity::class.java).putExtra("section", "sites")
        val open = PendingIntent.getActivity(this, 79, screen,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(com.haps.app.R.drawable.ic_stat_haps)
            .setContentTitle("فیلتر سایت‌های هاپس فعال است")
            .setContentText(if (deadline > 0) {
                "خاموشی برنامه‌ریزی‌شده در ساعت " + DateFormat.getTimeFormat(this).format(deadline)
            } else "برای مدیریت فیلتر، این اعلان را باز کن.")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun updateShutdownNotice() {
        val remaining = remainingShutdown(this)
        val deadline = remaining?.let { System.currentTimeMillis() + it } ?: 0L
        shutdown.value = deadline
        handler.removeCallbacks(finishShutdown)
        if (remaining != null) {
            Alarms.schedule(this, deadline, shutdownAlarm(this))
            handler.postDelayed(finishShutdown, remaining)
        }
        getSystemService(NotificationManager::class.java).notify(NOTICE, notification(deadline))
    }

    private fun readQueries(device: ParcelFileDescriptor) {
        try {
            val fd = device.fileDescriptor
            val poll = StructPollfd().apply {
                this.fd = fd
                events = OsConstants.POLLIN.toShort()
            }
            val watches = arrayOf(poll)
            val packet = ByteArray(1500)
            while (!Thread.currentThread().isInterrupted) {
                if (Os.poll(watches, 500) == 0) continue
                val count = Os.read(fd, packet, 0, packet.size)
                if (count <= 0) break
                val query = DnsPacket.parse(packet, count) ?: continue
                workers.execute {
                    val response = if (BlockedSites.blocked(this, query.host)) {
                        if (shutdown.value > 0L) handler.post {
                            if (tunnel != null && remainingShutdown(this)?.let { it > 0L } == true) {
                                runCatching { warning.show() }
                            }
                        }
                        query.error(3)
                    } else {
                        resolve(query.dns) ?: query.error(2)
                    }
                    runCatching {
                        val reply = query.reply(response)
                        Os.write(fd, reply, 0, reply.size)
                    }
                }
            }
        } catch (_: Exception) {
            // Closing the descriptor also wakes the reader.
        } finally {
            if (!Thread.currentThread().isInterrupted) stopSelf()
        }
    }

    private fun resolve(query: ByteArray): ByteArray? = runCatching {
        val connection = URL("https://family.cloudflare-dns.com/dns-query").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 3500
            connection.readTimeout = 3500
            connection.instanceFollowRedirects = false
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/dns-message")
            connection.setRequestProperty("Accept", "application/dns-message")
            connection.setFixedLengthStreamingMode(query.size)
            connection.outputStream.use { it.write(query) }
            if (connection.responseCode != 200) return null
            connection.inputStream.use { input ->
                val response = ByteArray(1473)
                var size = 0
                while (size < response.size) {
                    val read = input.read(response, size, response.size - size)
                    if (read < 0) break
                    size += read
                }
                if (size in 12..1472 && response[0] == query[0] && response[1] == query[1]) {
                    response.copyOf(size)
                } else null
            }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    override fun onRevoke() {
        handler.post { clearActivation(this); stopSelf() }
        super.onRevoke()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        warning.close()
        prefs(this).unregisterOnSharedPreferenceChangeListener(scheduleChanged)
        reader?.interrupt()
        runCatching { tunnel?.close() }
        tunnel = null
        workers.shutdownNow()
        if (status.value == State.ON) status.value = State.OFF
        super.onDestroy()
    }

    enum class State { OFF, ON, ERROR }

    companion object {
        private const val CHANNEL = "site_dns_filter"
        private const val NOTICE = 78
        private const val ENABLED = "enabled"
        private const val DEADLINE = "shutdown_at"
        private const val ELAPSED_DEADLINE = "elapsed_shutdown_at"
        private const val SHUTDOWN_BOOT = "shutdown_boot"
        private const val HOUR_MS = 60 * 60_000L
        private val status = MutableStateFlow(State.OFF)
        private val shutdown = MutableStateFlow(0L)
        val state = status.asStateFlow()
        val shutdownAt = shutdown.asStateFlow()

        private fun prefs(context: Context) = context.getSharedPreferences("site_dns_filter", Context.MODE_PRIVATE)

        private fun shutdownAlarm(context: Context) = PendingIntent.getBroadcast(
            context, NOTICE, Intent(context, SiteFilterShutdownReceiver::class.java), PendingIntent.FLAG_IMMUTABLE,
        )

        private fun bootCount(context: Context) =
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

        private fun remainingShutdown(context: Context): Long? {
            val prefs = prefs(context)
            val deadline = prefs.getLong(DEADLINE, 0)
            if (deadline == 0L) return null
            val elapsedDeadline = prefs.getLong(ELAPSED_DEADLINE, 0)
            val boot = bootCount(context)
            val remaining = if (boot >= 0 && prefs.getInt(SHUTDOWN_BOOT, -1) == boot && elapsedDeadline > 0) {
                elapsedDeadline - SystemClock.elapsedRealtime()
            } else {
                deadline - System.currentTimeMillis()
            }
            return remaining.coerceIn(0, HOUR_MS)
        }

        fun requestShutdown(context: Context): Boolean {
            val prefs = prefs(context)
            if (status.value != State.ON || prefs.getLong(DEADLINE, 0) != 0L) return false
            val deadline = System.currentTimeMillis() + HOUR_MS
            prefs.edit()
                .putLong(DEADLINE, deadline)
                .putLong(ELAPSED_DEADLINE, SystemClock.elapsedRealtime() + HOUR_MS)
                .putInt(SHUTDOWN_BOOT, bootCount(context))
                .apply()
            return true
        }

        fun completeShutdown(context: Context) {
            val remaining = remainingShutdown(context) ?: return
            if (remaining > 0L) {
                Alarms.schedule(context, System.currentTimeMillis() + remaining, shutdownAlarm(context))
                return
            }
            clearActivation(context)
            context.stopService(Intent(context, SiteDnsVpn::class.java))
        }

        private fun clearActivation(context: Context) {
            prefs(context).edit().remove(DEADLINE).remove(ELAPSED_DEADLINE).remove(SHUTDOWN_BOOT).remove(ENABLED).apply()
            shutdown.value = 0L
            Alarms.cancel(context, shutdownAlarm(context))
        }

        fun restore(context: Context) {
            if (!prefs(context).getBoolean(ENABLED, false)) return
            completeShutdown(context)
            if (!prefs(context).getBoolean(ENABLED, false)) return
            if (VpnService.prepare(context) != null) {
                clearActivation(context)
                return
            }
            runCatching { context.startForegroundService(Intent(context, SiteDnsVpn::class.java)) }
        }
    }
}

class SiteFilterShutdownReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SiteDnsVpn.completeShutdown(context)
    }
}

private class DnsPacket(
    private val ipAndPorts: ByteArray,
    val dns: ByteArray,
    val host: String,
    private val questionEnd: Int,
) {
    fun error(code: Int): ByteArray = dns.copyOf(questionEnd).apply {
        this[2] = (0x80 or (this[2].toInt() and 1)).toByte()
        this[3] = (0x80 or code).toByte()
        fill(0, 6, 12)
    }

    fun reply(payload: ByteArray): ByteArray {
        val packet = ByteArray(28 + payload.size)
        packet[0] = 0x45
        packet[8] = 64
        packet[9] = 17
        packet.put16(2, packet.size)
        ipAndPorts.copyInto(packet, 12, 4, 8)
        ipAndPorts.copyInto(packet, 16, 0, 4)
        ipAndPorts.copyInto(packet, 20, 10, 12)
        ipAndPorts.copyInto(packet, 22, 8, 10)
        packet.put16(24, 8 + payload.size)
        var checksum = 0
        for (i in 0 until 20 step 2) checksum += packet.u16(i)
        while (checksum > 0xffff) checksum = (checksum and 0xffff) + (checksum ushr 16)
        packet.put16(10, checksum.inv())
        payload.copyInto(packet, 28)
        return packet
    }

    companion object {
        fun parse(packet: ByteArray, count: Int): DnsPacket? {
            if (count < 40 || packet.u8(0) != 0x45 || packet.u8(9) != 17 ||
                (packet.u16(6) and 0x3fff) != 0 || packet.u16(22) != 53) return null
            val udpLength = packet.u16(24)
            if (udpLength < 20 || 20 + udpLength > count) return null
            val dns = packet.copyOfRange(28, 20 + udpLength)
            if (dns.u16(4) != 1 || (dns.u8(2) and 0xf8) != 0) return null
            val labels = mutableListOf<String>()
            var offset = 12
            while (offset < dns.size) {
                val length = dns.u8(offset++)
                if (length == 0) {
                    if (offset + 4 > dns.size) return null
                    val host = labels.joinToString(".").lowercase(Locale.ROOT)
                    return DnsPacket(packet.copyOfRange(12, 24), dns, host, offset + 4)
                }
                if (length > 63 || offset + length > dns.size || offset + length > 266) return null
                labels.add(String(dns, offset, length, Charsets.US_ASCII))
                offset += length
            }
            return null
        }
    }
}

private fun ByteArray.u8(offset: Int) = this[offset].toInt() and 0xff
private fun ByteArray.u16(offset: Int) = (u8(offset) shl 8) or u8(offset + 1)
private fun ByteArray.put16(offset: Int, value: Int) {
    this[offset] = (value ushr 8).toByte()
    this[offset + 1] = value.toByte()
}