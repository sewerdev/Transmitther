package com.transmitther

import com.transmitter.NativeEngine

import android.app.*
import android.content.*
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.*
import org.json.JSONObject
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors

class TransferService : Service() {
    companion object {
        const val CHANNEL = "transfers"
        const val ID = 7
        @Volatile var snapshot = "[]"
        @Volatile var fileSelections = "[]"
        @Volatile var selectionFailed = false
        @Volatile var status = I18n.text(R.string.ui_transfers_stopped)
        @Volatile var running = false
        @Volatile var searchingPeers = false
        private val worker = Executors.newSingleThreadExecutor()
        fun output(c: Context): File = File(c.getExternalFilesDir(null) ?: c.filesDir, "Transmitter")
        fun command(c: Context, action: String, value: String? = null, id: Int = -1) {
            c.startForegroundService(Intent(c, TransferService::class.java).setAction(action).putExtra("value", value).putExtra("id", id))
        }
        fun check(raw: String): JSONObject {
            val result = JSONObject(raw)
            if (!result.optBoolean("ok")) throw IllegalStateException(result.optString("error", I18n.text(R.string.ui_engine_error)))
            return result
        }
    }
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var manager: NotificationManager
    private var lock: PowerManager.WakeLock? = null
    @Volatile private var closing = false
    private var initialized = false // accessed only on worker
    private var ticks = false
    private val finishedHashes = mutableSetOf<String>()
    private val poll = object : Runnable {
        override fun run() {
            if (closing) return
            worker.execute {
                try { if (initialized) refresh() } catch (e: Exception) { status = e.message ?: I18n.text(R.string.ui_error) }
                handler.post { if (!closing) { updateNotice(); handler.postDelayed(this, 2000) } }
            }
        }
    }
    override fun onCreate() {
        super.onCreate()
        manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, I18n.text(R.string.ui_transmitther_downloads), NotificationManager.IMPORTANCE_LOW))
        lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Transmitter:transfer").apply { setReferenceCounted(false) }
        status = I18n.text(R.string.ui_starting_transfers)
        startForeground(ID, notice())
        running = true
    }
    private fun notice(): Notification {
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 2, Intent(this, TransferService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_transfer).setContentTitle("Transmitther").setContentText(I18n.message(status)).setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).addAction(Notification.Action.Builder(null, I18n.text(R.string.ui_stop_110), stop).build()).build()
    }
    private fun updateNotice() { if (!closing) manager.notify(ID, notice()) }
    private fun ensureEngine() {
        if (initialized) return
        val settings = getSharedPreferences("settings", MODE_PRIVATE)
        val embeddedDpi = settings.getBoolean("byedpi_enabled", false)
        if (embeddedDpi) ensureDpiProxy() else stopService(Intent(this, DpiProxyService::class.java))
        check(NativeEngine.init(
            output(this).absolutePath,
            File(filesDir, "session").absolutePath,
            settings.getLong("download_limit_kib", 0),
            settings.getLong("upload_limit_kib", 0),
            if (embeddedDpi) "socks5://127.0.0.1:${DpiProxyService.PORT}" else settings.getString("socks_proxy_url", "") ?: "",
        ))
        initialized = true
    }
    private fun ensureDpiProxy() {
        val profile = getSharedPreferences("settings", MODE_PRIVATE).getString("byedpi_strategy", DpiProxyService.DEFAULT_PROFILE) ?: DpiProxyService.DEFAULT_PROFILE
        val intent = DpiProxyService.intent(this, profile)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        for (attempt in 0 until 60) {
            try {
                Socket().use { socket -> socket.connect(InetSocketAddress("127.0.0.1", DpiProxyService.PORT), 100); return }
            } catch (_: Exception) {
                try { Thread.sleep(100) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); break }
            }
        }
        stopService(intent)
        throw IllegalStateException(I18n.text(R.string.ui_built_in_proxy_could_not_start))
    }
    private fun refresh() {
        var data = check(NativeEngine.snapshot()).getJSONObject("data")
        var list = data.getJSONArray("torrents")
        if (getSharedPreferences("settings", MODE_PRIVATE).getBoolean("stop_seeding", false)) {
            var pausedAny = false
            for (i in 0 until list.length()) {
                val item = list.getJSONObject(i)
                val stats = item.optJSONObject("stats") ?: continue
                if (stats.optBoolean("finished") && stats.optString("state").lowercase() != "paused") {
                    val id = item.optInt("id", -1)
                    if (id >= 0) { check(NativeEngine.action(id, "pause")); pausedAny = true }
                }
            }
            if (pausedAny) {
                data = check(NativeEngine.snapshot()).getJSONObject("data")
                list = data.getJSONArray("torrents")
            }
        }
        val magnetPending = data.optInt("magnet_pending")
        searchingPeers = magnetPending > 0
        val magnetError = data.optString("magnet_error").takeIf { it.isNotBlank() && it != "null" }
        snapshot = list.toString()
        fileSelections = data.optJSONArray("file_selections")?.toString() ?: "[]"
        val newlyFinished = mutableListOf<String>()
        for (i in 0 until list.length()) {
            val item = list.getJSONObject(i)
            val stats = item.optJSONObject("stats") ?: continue
            val hash = item.optString("info_hash", item.optString("id", ""))
            if (hash.isNotBlank() && stats.optBoolean("finished")) {
                if (finishedHashes.add(hash)) newlyFinished += item.optString("name", I18n.text(R.string.ui_downloading))
            } else if (hash.isNotBlank()) finishedHashes.remove(hash)
        }
        if (newlyFinished.isNotEmpty()) handler.post { playCompletionSound() }
        var active = 0
        for (i in 0 until list.length()) {
            val state = list.getJSONObject(i).optJSONObject("stats")?.optString("state")?.lowercase() ?: "initializing"
            if (state !in listOf("paused", "error")) active++
        }
        val hold = (active > 0 || magnetPending > 0) && getSharedPreferences("settings", MODE_PRIVATE).getBoolean("awake", true)
        if (hold && !closing) lock?.acquire(120_000L)
        if (!hold && lock?.isHeld == true) lock?.release()
        status = when {
            magnetPending > 0 -> I18n.text(R.string.ui_finding_peers_magnetpending, magnetPending)
            magnetError != null -> magnetError
            fileSelections != "[]" -> I18n.text(R.string.waiting_file_selection)
            else -> I18n.text(R.string.ui_active_active_list_length_total, active, list.length())
        }
    }
    private fun playCompletionSound() {
        try {
            val ringtone = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)) ?: return
            if (Build.VERSION.SDK_INT >= 28) ringtone.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            ringtone.play()
        } catch (_: Exception) { }
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (closing) return START_NOT_STICKY
        val op = intent?.action ?: "start"
        getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("resume_engine", op != "stop").apply()
        if (op == "stop") {
            closing = true
            fileSelections = "[]"
            status = I18n.text(R.string.ui_stopping_transfers)
            handler.removeCallbacks(poll)
            worker.execute {
                try { if (initialized) check(NativeEngine.shutdown()) } catch (_: Throwable) {} finally {
                    initialized = false
                    stopService(Intent(this, DpiProxyService::class.java))
                    handler.post { if (lock?.isHeld == true) lock?.release(); running = false; status = I18n.text(R.string.ui_transfers_stopped); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
                }
            }
            return START_NOT_STICKY
        }
        if (op == "restart") {
            worker.execute {
                try {
                    if (initialized) check(NativeEngine.shutdown())
                    initialized = false
                    if (getSharedPreferences("settings", MODE_PRIVATE).getBoolean("byedpi_enabled", false)) {
                        stopService(Intent(this, DpiProxyService::class.java))
                        try { Thread.sleep(2100) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
                    }
                    ensureEngine()
                    refresh()
                } catch (e: Throwable) {
                    status = e.message ?: I18n.text(R.string.ui_could_not_apply_settings)
                }
                handler.post { updateNotice() }
            }
            return START_STICKY
        }
        val value = intent?.getStringExtra("value")
        val id = intent?.getIntExtra("id", -1) ?: -1
        worker.execute {
            try {
                if (closing) return@execute
                ensureEngine()
                when (op) {
                    "magnet" -> { searchingPeers = true; status = I18n.text(R.string.ui_finding_peers_116); handler.post { updateNotice() }; if (!closing && lock?.isHeld == false && getSharedPreferences("settings", MODE_PRIVATE).getBoolean("awake", true)) lock?.acquire(120_000L); check(NativeEngine.addMagnet(requireNotNull(value))) }
                    "select_files" -> {
                        val request = JSONObject(requireNotNull(value))
                        check(NativeEngine.selectFiles(request.getString("token"), request.getJSONArray("indices").toString()))
                    }
                    "cancel_selection" -> check(NativeEngine.cancelSelection(requireNotNull(value)))
                    "file" -> { val file = File(cacheDir, requireNotNull(value)); try { check(NativeEngine.addFile(file.readBytes())) } finally { file.delete() } }
                    "pause", "resume", "forget", "delete" -> check(NativeEngine.action(id, op))
                }
                refresh()
            } catch (e: Throwable) {
                if (op == "select_files" || op == "cancel_selection") selectionFailed = true
                status = e.message ?: I18n.text(R.string.ui_service_error)
                if (lock?.isHeld == true) lock?.release()
                val message = I18n.message(status)
                handler.post { android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show() }
            }
            handler.post { updateNotice(); if (!ticks && !closing) { ticks = true; handler.postDelayed(poll, 2000) } }
        }
        return START_STICKY
    }
    override fun onDestroy() {
        closing = true
        fileSelections = "[]"
        handler.removeCallbacks(poll)
        if (lock?.isHeld == true) lock?.release()
        running = false
        status = I18n.text(R.string.ui_transfers_stopped)
        worker.execute { try { if (initialized) check(NativeEngine.shutdown()) } catch (_: Throwable) {}; initialized = false }
        stopService(Intent(this, DpiProxyService::class.java))
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
