package com.example.wifilimiter

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor

/**
 * VPN محلي "ثقب أسود": يوجّه كل الترافيك إلى واجهة وهمية ولا يمرّره لأي مكان،
 * فيبقى الموبايل متصل بالواي فاي لكن بدون إنترنت فعلي.
 * (أندرويد 10+ لا يسمح للتطبيقات بقطع الواي فاي مباشرة.)
 */
class BlockVpnService : VpnService() {

    private var pfd: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> closeTunnel()
            else -> openTunnel()
        }
        return START_NOT_STICKY
    }

    private fun openTunnel() {
        if (pfd != null) return
        try {
            pfd = Builder()
                .setSession("Wifi Limiter")
                .addAddress("10.255.0.2", 32)
                .addAddress("fd00:255::2", 128)
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
                .addDisallowedApplication(packageName) // التطبيق نفسه يفضل شغال
                .setBlocking(true)
                .establish()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun closeTunnel() {
        try { pfd?.close() } catch (_: Exception) {}
        pfd = null
    }

    override fun onDestroy() {
        closeTunnel()
        super.onDestroy()
    }

    override fun onRevoke() {
        closeTunnel()
        super.onRevoke()
    }

    companion object {
        const val ACTION_STOP = "com.example.wifilimiter.STOP"
    }
}
