package com.bynge.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.bynge.MainActivity
import java.util.WeakHashMap
import java.util.zip.CRC32

internal object DownloadIdAllocator {
    private const val PREFS_NAME = "download_id_allocator"
    private const val MAX_INITIAL_SLOTS = 0x8000 // 32768
    private const val SERVICE_KEY_PREFIX = "svc:"
    private const val JOB_KEY_PREFIX = "job:"

    private class SlotTable(
        val keyToSlot: MutableMap<String, Int> = HashMap(),
        val usedSlots: MutableSet<Int> = HashSet(),
        var loaded: Boolean = false
    )

    private val lock = Any()
    private val serviceTables = WeakHashMap<Context, SlotTable>()
    private val jobTables = WeakHashMap<Context, SlotTable>()

    fun serviceSlot(context: Context, downloadId: String): Int {
        return allocateSlot(
            context = context,
            tables = serviceTables,
            keyPrefix = SERVICE_KEY_PREFIX,
            downloadId = downloadId,
            preferredSlot = crc32Slot(downloadId)
        )
    }

    /**
     * Persisted collision-free slot allocator for UIDT JobScheduler IDs.
     * Uses the legacy 15-bit hash bucket only as an initial probe hint so existing
     * pre-upgrade OS jobs stay aligned when uncollided while colliding IDs (e.g. "Aa" / "BB")
     * always receive distinct persisted slots.
     */
    fun jobSlot(context: Context, downloadId: String): Int {
        return allocateSlot(
            context = context,
            tables = jobTables,
            keyPrefix = JOB_KEY_PREFIX,
            downloadId = downloadId,
            preferredSlot = downloadId.hashCode() and 0x7FFF
        )
    }

    fun lookupJobSlot(context: Context, downloadId: String): Int? {
        val appContext = context.applicationContext ?: context
        synchronized(lock) {
            val table = getLoadedTableLocked(appContext, jobTables, JOB_KEY_PREFIX)
            return table.keyToSlot[downloadId]
        }
    }

    internal fun clearCacheForTest() {
        synchronized(lock) {
            serviceTables.clear()
            jobTables.clear()
        }
    }

    private fun crc32Slot(value: String): Int {
        val crc = CRC32()
        crc.update(value.toByteArray(Charsets.UTF_8))
        return (crc.value % MAX_INITIAL_SLOTS.toLong()).toInt()
    }

    private fun getLoadedTableLocked(
        appContext: Context,
        tables: WeakHashMap<Context, SlotTable>,
        keyPrefix: String
    ): SlotTable {
        val table = tables.getOrPut(appContext) { SlotTable() }
        if (!table.loaded) {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            for ((k, v) in prefs.all) {
                if (k.startsWith(keyPrefix) && v is Int && v >= 0) {
                    val id = k.removePrefix(keyPrefix)
                    if (table.usedSlots.add(v)) {
                        table.keyToSlot[id] = v
                    }
                }
            }
            table.loaded = true
        }
        return table
    }

    private fun allocateSlot(
        context: Context,
        tables: WeakHashMap<Context, SlotTable>,
        keyPrefix: String,
        downloadId: String,
        preferredSlot: Int
    ): Int {
        val appContext = context.applicationContext ?: context
        synchronized(lock) {
            val table = getLoadedTableLocked(appContext, tables, keyPrefix)
            table.keyToSlot[downloadId]?.let { return it }

            var chosen = -1
            val start = preferredSlot.coerceIn(0, MAX_INITIAL_SLOTS - 1)
            for (offset in 0 until MAX_INITIAL_SLOTS) {
                val candidate = (start + offset) % MAX_INITIAL_SLOTS
                if (candidate !in table.usedSlots) {
                    chosen = candidate
                    break
                }
            }
            if (chosen < 0) {
                chosen = MAX_INITIAL_SLOTS
                while (chosen in table.usedSlots) {
                    chosen++
                }
            }

            table.usedSlots.add(chosen)
            table.keyToSlot[downloadId] = chosen
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putInt("$keyPrefix$downloadId", chosen).apply()
            return chosen
        }
    }
}

class EuthopiarDownloadService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel(this)
    }

    override fun onTimeout(startId: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            super.onTimeout(startId)
        }
        try {
            DownloadRepository.getInstance(this).pauseAllDownloadsForTimeout()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
        } catch (_: Exception) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val downloadId = intent?.getStringExtra(EXTRA_DOWNLOAD_ID)

        val repository = DownloadRepository.getInstance(this)

        when (action) {
            ACTION_START -> {
                val notification = buildNotification(this, "Preparing download...", "", 0, true)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceCompat.startForeground(
                        this,
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
            }
            ACTION_PAUSE -> {
                if (!downloadId.isNullOrBlank()) {
                    repository.pauseDownload(downloadId)
                }
            }
            ACTION_RESUME -> {
                if (!downloadId.isNullOrBlank()) {
                    repository.resumeDownload(downloadId)
                }
            }
            ACTION_CANCEL -> {
                if (!downloadId.isNullOrBlank()) {
                    repository.removeDownload(downloadId)
                }
            }
            ACTION_STOP_SERVICE -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            super.onTimeout(startId, fgsType)
        }
        android.util.Log.w("DownloadService", "Foreground service timed out for startId=$startId, fgsType=$fgsType. Pausing active downloads for timeout.")
        try {
            DownloadRepository.getInstance(this).pauseAllDownloadsForTimeout()
        } catch (_: Exception) {}
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    companion object {
        const val CHANNEL_ID = "euthopiar_downloads"
        const val NOTIFICATION_ID = 1001
        internal const val PAUSE_CANCEL_REQUEST_BASE = 20_000
        internal const val COMPLETE_NOTIFICATION_BASE = 100_000

        internal fun pauseRequestCode(context: Context, downloadId: String): Int {
            return PAUSE_CANCEL_REQUEST_BASE + DownloadIdAllocator.serviceSlot(context, downloadId) * 2
        }

        internal fun cancelRequestCode(context: Context, downloadId: String): Int {
            return PAUSE_CANCEL_REQUEST_BASE + DownloadIdAllocator.serviceSlot(context, downloadId) * 2 + 1
        }

        internal fun completeNotificationId(context: Context, downloadId: String): Int {
            return COMPLETE_NOTIFICATION_BASE + DownloadIdAllocator.serviceSlot(context, downloadId)
        }

        fun createNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val name = "Downloads"
                val descriptionText = "Active download notifications and progress"
                val importance = NotificationManager.IMPORTANCE_LOW
                val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                    description = descriptionText
                    setShowBadge(false)
                }
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.createNotificationChannel(channel)
            }
        }

        fun buildNotification(
            context: Context,
            title: String,
            content: String,
            progress: Int,
            indeterminate: Boolean
        ): Notification {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(content)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(100, progress, indeterminate)
                .setContentIntent(pendingIntent)
                .build()
        }

        const val ACTION_START = "com.bynge.download.START"
        const val ACTION_PAUSE = "com.bynge.download.PAUSE"
        const val ACTION_RESUME = "com.bynge.download.RESUME"
        const val ACTION_CANCEL = "com.bynge.download.CANCEL"
        const val ACTION_STOP_SERVICE = "com.bynge.download.STOP_SERVICE"

        const val EXTRA_DOWNLOAD_ID = "extra_download_id"

        fun start(context: Context) {
            val intent = Intent(context, EuthopiarDownloadService::class.java).apply {
                action = ACTION_START
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                // Ignore service start exception
            }
        }

        fun updateProgress(
            context: Context,
            title: String,
            subtitle: String,
            progress: Int,
            downloadId: String
        ) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

            val pauseIntent = Intent(context, EuthopiarDownloadService::class.java).apply {
                action = ACTION_PAUSE
                putExtra(EXTRA_DOWNLOAD_ID, downloadId)
            }
            val pausePendingIntent = PendingIntent.getService(
                context,
                pauseRequestCode(context, downloadId),
                pauseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val cancelIntent = Intent(context, EuthopiarDownloadService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_DOWNLOAD_ID, downloadId)
            }
            val cancelPendingIntent = PendingIntent.getService(
                context,
                cancelRequestCode(context, downloadId),
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(100, progress, false)
                .setContentIntent(contentPendingIntent)
                .addAction(android.R.drawable.ic_media_pause, "Pause", pausePendingIntent)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelPendingIntent)
                .build()

            manager.notify(NOTIFICATION_ID, notification)
        }

        fun notifyComplete(context: Context, title: String, downloadId: String? = null) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle(title)
                .setContentText("Download complete • Ready to play offline")
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(contentPendingIntent)
                .build()

            val notifId = completeNotificationId(context, downloadId ?: title)
            manager.notify(notifId, notification)
        }

        fun stop(context: Context) {
            val intent = Intent(context, EuthopiarDownloadService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                // Ignore
            }
        }
    }
}
