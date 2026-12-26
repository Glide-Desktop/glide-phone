package org.mindenit.glidephone

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import androidx.core.content.ContextCompat

/**
 * Glide-only: every new screenshot goes straight to the connected computers, so a capture
 * on the phone is ready to paste or attach on the desktop.
 */
internal object ScreenshotSync {
    private var observer: ContentObserver? = null
    private var worker: HandlerThread? = null
    @Volatile private var newestSeen = 0L
    private val sent = java.util.Collections.synchronizedSet(mutableSetOf<Long>())

    val permission: String
        get() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE

    fun hasPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Starts or stops watching to match the setting. */
    @Synchronized
    fun apply(context: Context) {
        val app = context.applicationContext
        val wanted = SetupPreferences(app).sendScreenshots && hasPermission(app)
        if (wanted && observer == null) {
            newestSeen = System.currentTimeMillis() / 1000 // only screenshots taken from now on
            val thread = HandlerThread("GlideScreenshots").apply { start() }
            val handler = Handler(thread.looper)
            val watcher = object : ContentObserver(handler) {
                private var waiting = false
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    // One picture is several changes, a saved batch many more: look once for all.
                    if (waiting) return
                    waiting = true
                    handler.postDelayed({ waiting = false; check(app) }, CHECK_DELAY_MS)
                }
            }
            runCatching {
                app.contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, watcher)
                observer = watcher
                worker = thread
            }.onFailure { thread.quit() }
        } else if (!wanted) {
            observer?.let { runCatching { app.contentResolver.unregisterContentObserver(it) } }
            observer = null
            worker?.quitSafely()
            worker = null
        }
    }

    private const val CHECK_DELAY_MS = 500L
    /** A picture can show up in the store a while after its time stamp. */
    private const val LATE_SECONDS = 60L

    /** Whether a MediaStore path names a screenshot folder. */
    fun isScreenshotPath(path: String?): Boolean =
        path != null && path.split('/').any { it.equals("Screenshots", ignoreCase = true) || it.equals("Знімки екрана", ignoreCase = true) }

    private fun check(context: Context) {
        val pathColumn = if (Build.VERSION.SDK_INT >= 29) MediaStore.Images.Media.RELATIVE_PATH else @Suppress("DEPRECATION") MediaStore.Images.Media.DATA
        val projection = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_ADDED, pathColumn)
        val found = mutableListOf<Long>()
        var newest = 0L
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, projection,
                "${MediaStore.Images.Media.DATE_ADDED} >= ?", arrayOf(newestSeen.toString()),
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { c ->
                while (c.moveToNext() && found.size < 5) {
                    newest = maxOf(newest, c.getLong(1))
                    if (isScreenshotPath(c.getString(2))) found += c.getLong(0)
                }
            }
        }
        newestSeen = maxOf(newestSeen, minOf(newest, System.currentTimeMillis() / 1000) - LATE_SECONDS)
        val fresh = found.filter { sent.add(it) }
        if (fresh.isEmpty()) return
        // Let the screenshot app finish writing the file.
        Thread.sleep(1500)
        val uris = fresh.map { ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, it) }
        val connector = GlideHub.connectorIfCreated() ?: return
        GlideHub.connectedDevices.forEach { device -> connector.sendFiles(uris, device.id) }
    }
}
