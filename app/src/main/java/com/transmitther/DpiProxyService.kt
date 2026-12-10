package com.transmitther

import com.transmitter.NativeEngine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.Process

class DpiProxyService : Service() {
    private var proxyThread: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, I18n.text(R.string.ui_network_proxy), NotificationManager.IMPORTANCE_LOW))
        }
        val notice = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_transfer)
            .setContentTitle("Transmitther")
            .setContentText(I18n.text(R.string.ui_built_in_dpi_bypass_is_running_locally))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        startForeground(ID, notice)
        if (proxyThread?.isAlive != true) {
            proxyThread = Thread({
                val profile = intent?.getStringExtra(EXTRA_PROFILE)
                    ?: getSharedPreferences("settings", MODE_PRIVATE).getString("byedpi_strategy", DEFAULT_PROFILE)
                    ?: DEFAULT_PROFILE
                val args = arrayOf("ciadpi", "-i127.0.0.1", "-p19080", "-Kth") + profile.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                val code = NativeEngine.runByedpiProxy(args)
                if (code != 0) android.os.Handler(mainLooper).post { stopSelf() }
            }, "Transmitter-ByeDPI").apply { isDaemon = true; start() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        try { NativeEngine.stopByedpiProxy() } catch (_: Throwable) {}
        try { proxyThread?.join(1800) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
        super.onDestroy()
        // The native proxy has process-global state; its isolated process must be fresh on next start.
        Process.killProcess(Process.myPid())
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL = "embedded_dpi_proxy"
        private const val ID = 9
        private const val EXTRA_PROFILE = "profile"
        const val PORT = 19080
        const val DEFAULT_PROFILE = "-o1 -e97 -a1 -At,r,s,c"
        fun intent(context: android.content.Context, profile: String) = Intent(context, DpiProxyService::class.java).putExtra(EXTRA_PROFILE, profile)
    }
}
