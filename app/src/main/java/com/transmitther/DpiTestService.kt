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

class DpiTestService : Service() {
    private var proxyThread: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, I18n.text(R.string.ui_network_check), NotificationManager.IMPORTANCE_LOW))
        }
        startForeground(ID, Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_transfer)
            .setContentTitle("Transmitther")
            .setContentText(I18n.text(R.string.ui_testing_byedpi_profile))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build())
        if (proxyThread?.isAlive != true) {
            val profile = intent?.getStringExtra(EXTRA_PROFILE).orEmpty()
            proxyThread = Thread({
                val args = arrayOf("ciadpi", "-i127.0.0.1", "-p$PORT", "-Kth") + profile.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                val code = NativeEngine.runByedpiProxy(args)
                if (code != 0) android.os.Handler(mainLooper).post { stopSelf() }
            }, "Transmitter-ByeDPI-test").apply { isDaemon = true; start() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        try { NativeEngine.stopByedpiProxy() } catch (_: Throwable) {}
        try { proxyThread?.join(1800) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
        super.onDestroy()
        Process.killProcess(Process.myPid())
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL = "dpi_test_proxy"
        private const val ID = 10
        private const val EXTRA_PROFILE = "profile"
        const val PORT = 19081
        fun intent(context: android.content.Context, profile: String) = Intent(context, DpiTestService::class.java).putExtra(EXTRA_PROFILE, profile)
    }
}
