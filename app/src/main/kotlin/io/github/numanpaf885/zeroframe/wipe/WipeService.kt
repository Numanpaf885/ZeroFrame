package io.github.numanpaf885.zeroframe.wipe

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.text.format.Formatter
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.numanpaf885.zeroframe.MainActivity
import io.github.numanpaf885.zeroframe.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service (type dataSync) running one free-space wipe with a progress notification, a
 * Cancel action and a partial wake lock. Stops cleanly on cancel, low storage and the Android 15+
 * dataSync time limit; fill files are always deleted.
 */
class WipeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    @Volatile private var stopReason: StopReason? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private val lowStorage = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            stopReason = StopReason.LowStorage
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            stopReason = StopReason.Cancelled
            job?.cancel()
            return START_NOT_STICKY
        }
        if (job != null) return START_NOT_STICKY
        val engine = WipeEngine(this)
        val volume = engine.volumes().firstOrNull { it.id == intent?.getStringExtra(EXTRA_VOLUME) }
        if (volume == null || !batteryOk(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification(volume.label, 0, 0),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ZeroFrame:wipe")
            .apply { acquire(WAKE_LOCK_TIMEOUT_MS) }
        ContextCompat.registerReceiver(this, lowStorage, IntentFilter(Intent.ACTION_DEVICE_STORAGE_LOW), ContextCompat.RECEIVER_NOT_EXPORTED)

        WipeState.set(WipeStatus.Running(volume.label, 0, 0))
        val manager = getSystemService(NotificationManager::class.java)
        var lastNotified = 0L
        job = scope.launch {
            try {
                val written = engine.run(volume, shouldStop = { stopReason != null }) { written, target ->
                    WipeState.set(WipeStatus.Running(volume.label, written, target))
                    if (written - lastNotified >= NOTIFY_EVERY) {
                        lastNotified = written
                        manager.notify(NOTIFICATION_ID, notification(volume.label, written, target))
                    }
                }
                WipeState.set(WipeStatus.Finished(written, stopReason ?: StopReason.Done))
            } catch (e: CancellationException) {
                WipeState.set(WipeStatus.Finished(0, stopReason ?: StopReason.Cancelled))
            } catch (e: Exception) {
                WipeState.set(WipeStatus.Finished(0, StopReason.Failed))
            }
            stopSelf()
        }
        return START_NOT_STICKY
    }

    /** Android 15+: dataSync services get about 6 hours a day; stop (and clean up) when told to. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopReason = StopReason.TimeLimit
        job?.cancel()
        stopSelf()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(lowStorage) }
        wakeLock?.takeIf { it.isHeld }?.release()
        scope.cancel()
        // The engine deletes its fill files in a finally block; this is a last safety net.
        runCatching { WipeEngine(this).cleanupAll() }
        if (WipeState.status.value is WipeStatus.Running) WipeState.set(WipeStatus.Finished(0, stopReason ?: StopReason.Cancelled))
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.wipe_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
    }

    private fun notification(label: String, written: Long, target: Long): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val cancel = PendingIntent.getService(
            this, 1, Intent(this, WipeService::class.java).setAction(ACTION_CANCEL), PendingIntent.FLAG_IMMUTABLE,
        )
        val progress = if (target > 0) (written * 100 / target).toInt() else 0
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.wipe_notification_title, label))
            .setContentText(getString(R.string.wipe_notification_text, Formatter.formatShortFileSize(this, written), Formatter.formatShortFileSize(this, target)))
            .setProgress(100, progress, target <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, getString(R.string.action_cancel), cancel)
            .build()
    }

    companion object {
        const val EXTRA_VOLUME = "volume"
        private const val ACTION_CANCEL = "io.github.numanpaf885.zeroframe.wipe.CANCEL"
        private const val CHANNEL = "wipe"
        private const val NOTIFICATION_ID = 42
        private const val NOTIFY_EVERY = 64L shl 20
        private const val WAKE_LOCK_TIMEOUT_MS = 6 * 60 * 60 * 1000L

        fun start(context: Context, volumeId: String) {
            ContextCompat.startForegroundService(context, Intent(context, WipeService::class.java).putExtra(EXTRA_VOLUME, volumeId))
        }

        fun cancel(context: Context) {
            context.startService(Intent(context, WipeService::class.java).setAction(ACTION_CANCEL))
        }

        /** The wipe only starts while charging or with at least 30% battery. */
        fun batteryOk(context: Context): Boolean {
            val bm = context.getSystemService(BatteryManager::class.java)
            val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            val charging = bm?.isCharging == true
            return charging || level >= 30 || level < 0
        }
    }
}
