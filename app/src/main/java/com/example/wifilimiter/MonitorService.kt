package com.example.wifilimiter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.net.TrafficStats
import android.net.VpnService
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper

class MonitorService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var prefs: Prefs
    private var lastTotal = -1L
    private var tick = 0
    private var onTarget = false
    private var vpnOn = false

    private val loop = object : Runnable {
        override fun run() {
            step()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "مراقبة الواي فاي", NotificationManager.IMPORTANCE_LOW)
        )
        startForeground(1, buildNotification("جاري المراقبة..."))
        handler.post(loop)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    private fun step() {
        prefs.rollDay()

        // 1) هل متصلين بالشبكة المطلوبة؟ (كل 5 ثواني)
        if (tick % 5 == 0) onTarget = prefs.ssid.isNotEmpty() && currentSsid() == prefs.ssid

        // 2) حساب الاستهلاك على الواي فاي = الإجمالي - بيانات الموبايل
        val total = wifiBytes()
        if (total >= 0) {
            if (lastTotal in 0..total && onTarget && !prefs.reached) {
                prefs.used += total - lastTotal
            }
            lastTotal = total
        }

        // 3) وصلنا للحد؟
        val limitBytes = prefs.limitMb * 1024 * 1024
        if (limitBytes > 0 && prefs.used >= limitBytes) prefs.reached = true

        // 4) القطع / التقليل
        val shouldLimit = onTarget && prefs.reached
        val wantVpn = when {
            !shouldLimit -> false
            prefs.mode == 0 -> true
            else -> tick % 10 >= 2   // تقليل: ثانيتين إنترنت / 8 ثواني قطع
        }
        setVpn(wantVpn)

        if (tick % 5 == 0) {
            val text = when {
                !onTarget -> "غير متصل بالشبكة المحددة"
                prefs.reached -> "تم الوصول للحد اليومي"
                else -> "الاستهلاك: ${fmt(prefs.used)} / ${prefs.limitMb} MB"
            }
            getSystemService(NotificationManager::class.java).notify(1, buildNotification(text))
        }
        tick++
    }

    private fun setVpn(on: Boolean) {
        if (on == vpnOn) return
        if (on && VpnService.prepare(this) != null) return // لسه ما اتاخدتش الصلاحية
        vpnOn = on
        val i = Intent(this, BlockVpnService::class.java)
        if (!on) i.action = BlockVpnService.ACTION_STOP
        startService(i)
    }

    private fun wifiBytes(): Long {
        val all = TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes()
        val mobile = TrafficStats.getMobileRxBytes() + TrafficStats.getMobileTxBytes()
        if (TrafficStats.getTotalRxBytes() == TrafficStats.UNSUPPORTED.toLong()) return -1
        return (all - mobile).coerceAtLeast(0)
    }

    @Suppress("DEPRECATION")
    private fun currentSsid(): String? {
        val wm = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
        val s = wm.connectionInfo?.ssid ?: return null
        if (s == WifiManager.UNKNOWN_SSID || s == "<unknown ssid>") return null
        return s.trim('"')
    }

    private fun buildNotification(text: String): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Wifi Limiter")
            .setContentText(text)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        handler.removeCallbacks(loop)
        setVpn(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL = "monitor"
        fun fmt(b: Long): String =
            if (b >= 1L shl 30) "%.2f GB".format(b / 1073741824.0) else "%.1f MB".format(b / 1048576.0)
    }
}
