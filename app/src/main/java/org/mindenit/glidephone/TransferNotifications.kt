package org.mindenit.glidephone

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.concurrent.atomic.AtomicInteger

/** Progress / result notifications for file transfers, like KDE Connect's Upload/ReceiveNotification. */
internal object TransferNotifications {
    private const val CHANNEL_ID = "glide_transfers"
    /** Finished/failed transfers alert (FILETRANSFER_COMPLETE / _ERROR are IMPORTANCE_HIGH). */
    private const val DONE_CHANNEL_ID = "glide_transfers_done"
    private val ids = AtomicInteger(5000)

    fun newId(): Int = ids.incrementAndGet()

    /** A transfer as the app shows it; [percent] is -1 while the size is unknown. */
    data class Transfer(
        val id: Int, val outgoing: Boolean, val device: String, val fileName: String,
        val fileIndex: Int, val fileCount: Int, val percent: Int, val bytes: Long, val totalBytes: Long,
        val finished: Boolean = false, val failed: Int = 0, val cancelled: Boolean = false, val open: Uri? = null
    )

    /** Running and recently finished transfers, newest first (observed by the Files tab). */
    var transfers by androidx.compose.runtime.mutableStateOf<List<Transfer>>(emptyList())
        private set

    private const val SHOWN = 5
    private const val POST_INTERVAL_MS = 350L
    @Volatile private var lastPost = 0L

    @Synchronized private fun track(transfer: Transfer) {
        transfers = (listOf(transfer) + transfers.filterNot { it.id == transfer.id }).take(SHOWN)
    }

    /** Drops finished transfers from the list. */
    @Synchronized fun clearFinished() { transfers = transfers.filterNot { it.finished } }

    private val cancelled: MutableSet<Int> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** ShareBroadcastReceiver.cancelShare: stop the transfer shown as [id]. */
    fun cancel(id: Int) { cancelled += id }
    fun isCancelled(id: Int) = id in cancelled
    fun forget(id: Int) { cancelled -= id }

    /** Thrown from progress callbacks to abort a cancelled transfer. */
    class Cancelled : java.io.IOException("cancelled")

    fun throwIfCancelled(id: Int) { if (isCancelled(id)) throw Cancelled() }

    private fun ensureChannel(context: Context) {
        if (android.os.Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Передавання файлів", NotificationManager.IMPORTANCE_LOW)
            )
        }
        if (manager.getNotificationChannel(DONE_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(DONE_CHANNEL_ID, "Завершені передавання", NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }

    private fun post(context: Context, id: Int, builder: NotificationCompat.Builder) {
        if (!RemoteNotifications.hasPermission(context)) return
        ensureChannel(context)
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (_: SecurityException) {
        }
    }

    private fun base(context: Context, title: String) = NotificationCompat.Builder(context, CHANNEL_ID)
        .setContentTitle(title)
        .setOnlyAlertOnce(true)
        .setShowWhen(false)

    /** [fileIndex] is 1-based; [bytes] of [totalBytes] are known only when the sizes are. */
    fun progress(context: Context, id: Int, outgoing: Boolean, device: String, fileName: String, fileIndex: Int, fileCount: Int, percent: Int,
                 bytes: Long = -1, totalBytes: Long = -1) {
        // Progress fires per chunk: only a new percent or file reaches the UI.
        val shown = transfers.firstOrNull { it.id == id }
        if (shown != null && shown.percent == percent && shown.fileIndex == fileIndex && !shown.finished) return
        track(Transfer(id, outgoing, device, fileName, fileIndex, fileCount, percent, bytes, totalBytes))
        // Android drops updates above about 5 a second per app, and then maybe the final one too.
        val now = android.os.SystemClock.elapsedRealtime()
        if (shown != null && now - lastPost < POST_INTERVAL_MS) return
        lastPost = now
        val title = if (outgoing) "Надсилання на «$device»" else "Отримання з «$device»"
        val text = if (fileCount > 1) "$fileName ($fileIndex з $fileCount)" else fileName
        post(context, id, base(context, title)
            .setSmallIcon(if (outgoing) android.R.drawable.stat_sys_upload else android.R.drawable.stat_sys_download)
            .setContentText(text)
            .setOngoing(true)
            .setProgress(100, percent.coerceIn(0, 100), percent < 0)
            .addAction(0, "Скасувати", PendingIntent.getBroadcast(context, id,
                Intent(context, CancelTransferReceiver::class.java).putExtra(CancelTransferReceiver.EXTRA_ID, id)
                    .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)))
    }

    fun finished(context: Context, id: Int, outgoing: Boolean, device: String, count: Int, failed: Int, open: Uri? = null) {
        val wasCancelled = isCancelled(id)
        forget(id)
        val shown = transfers.firstOrNull { it.id == id }
        track((shown ?: Transfer(id, outgoing, device, "", count, count, 100, -1, -1))
            .copy(finished = true, failed = failed, cancelled = wasCancelled, open = open, fileCount = count))
        val title = when {
            wasCancelled -> if (outgoing) "Надсилання на «$device» скасовано" else "Отримання з «$device» скасовано"
            failed > 0 -> if (outgoing) "Не вдалося надіслати $failed з $count" else "Не вдалося отримати $failed з $count"
            outgoing -> if (count == 1) "Файл надіслано на «$device»" else "Надіслано $count файлів на «$device»"
            else -> if (count == 1) "Файл отримано з «$device»" else "Отримано $count файлів з «$device»"
        }
        val alert = SetupPreferences(context).shareAlert
        val builder = NotificationCompat.Builder(context, DONE_CHANNEL_ID)
            .setContentTitle(title)
            .setShowWhen(false)
            .setSmallIcon(if (failed > 0) android.R.drawable.stat_notify_error
                else if (outgoing) android.R.drawable.stat_sys_upload_done else android.R.drawable.stat_sys_download_done)
            .setAutoCancel(true)
            .setSilent(!alert)
            .setContentText(if (!outgoing && failed == 0) {
                if (SetupPreferences(context).shareDestination != null) "Збережено у вибрану папку" else "Збережено в «Завантаження»"
            } else "")
        if (alert) builder.setDefaults(NotificationCompat.DEFAULT_ALL)
        if (open != null) {
            val view = Intent(Intent.ACTION_VIEW).setDataAndType(open, context.contentResolver.getType(open))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            builder.setContentIntent(PendingIntent.getActivity(context, id, view, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        post(context, id, builder)
    }
}


/** "Cancel" on a transfer notification (CancelShare / ShareBroadcastReceiver). */
class CancelTransferReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_ID, -1)
        if (id >= 0) TransferNotifications.cancel(id)
    }

    companion object {
        const val EXTRA_ID = "transfer"
    }
}
