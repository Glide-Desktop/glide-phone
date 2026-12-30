package org.mindenit.glidephone

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import androidx.core.content.ContextCompat

/** Glide only: a computer asks this phone to call a number (glide.telephony.dial). */
internal object PhoneDialer {
    private const val MIN_GAP_MS = 3_000L
    private val NUMBER = Regex("[0-9 +().*#,-]{1,64}")
    private var lastRequest: Long? = null

    /** The computer checks what it sends by the same rule. */
    fun isNumber(text: String): Boolean = NUMBER.matches(text) && text.any { it in '0'..'9' }

    /** Calling a USSD or service code runs it, so those only ever open the dialler. */
    fun isCode(number: String): Boolean = '*' in number || '#' in number

    fun isTooSoon(last: Long?, now: Long): Boolean = last != null && now - last < MIN_GAP_MS

    fun hasTelephony(context: Context): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED

    /** The user lets computers start calls; otherwise a request only offers the dialler. */
    fun startsCalls(context: Context): Boolean = SetupPreferences(context).callsFromComputer && hasPermission(context)

    /** Whether a request would get anywhere: into a call or a notification that opens the dialler. */
    fun isAvailable(context: Context): Boolean =
        hasTelephony(context) && (startsCalls(context) || RemoteNotifications.hasPermission(context))

    /** Call on the main thread. */
    fun dial(context: Context, computer: String, number: String) {
        val now = SystemClock.elapsedRealtime()
        if (!isNumber(number) || isTooSoon(lastRequest, now)) return
        lastRequest = now
        val uri = Uri.fromParts("tel", PhoneNumberUtils.stripSeparators(number), null)
        if (!isCode(number) && startsCalls(context) && call(context, uri)) return
        val dialler = Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (GlideHub.inForeground && runCatching { context.startActivity(dialler) }.isSuccess) return
        RemoteNotifications.post(context, "dial", "", "Подзвонити $number", "Запит із комп’ютера «$computer»", open = dialler)
    }

    /** TelecomManager also starts calls while the app is in the background, which an activity could not. */
    @Suppress("MissingPermission") // startsCalls checked it
    private fun call(context: Context, uri: Uri): Boolean = runCatching {
        context.getSystemService(TelecomManager::class.java)!!.placeCall(uri, Bundle())
    }.isSuccess
}
