package org.mindenit.glidephone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

/** Answers contact sync requests from a connected computer (kdeconnect.contacts.*). */
internal object ContactsProvider {
    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Sharing the address book also needs the user's explicit consent (ContactsPlugin). */
    private fun mayShare(context: Context) = hasPermission(context) && SetupPreferences(context).contactsAccepted

    /** uid -> last-updated timestamp (ms). */
    fun uidTimestamps(context: Context): Map<String, Long> {
        if (!mayShare(context)) return emptyMap()
        val out = LinkedHashMap<String, Long>()
        runCatching {
            context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP),
                null, null, null
            )?.use { c ->
                val idIdx = c.getColumnIndex(ContactsContract.Contacts._ID)
                val tsIdx = c.getColumnIndex(ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP)
                while (c.moveToNext() && out.size < 2000) {
                    val id = c.getString(idIdx) ?: continue
                    val ts = if (tsIdx >= 0) c.getLong(tsIdx) else 0L
                    out[id] = ts
                }
            }
        }
        return out
    }

    /** The cards of [uids], in batches that each fit one packet. */
    fun vcardBatches(context: Context, uids: List<String>, deviceId: String): Sequence<Map<String, String>> {
        if (!mayShare(context)) return emptySequence()
        val timestamps = uidTimestamps(context)
        return batches(uids.asSequence().filter(timestamps::containsKey).mapNotNull { uid ->
            runCatching {
                val lookupKey = lookupKeyFor(context, uid) ?: return@runCatching null
                val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, lookupKey)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    uid to withMetadata(input.readBytes().toString(Charsets.UTF_8), deviceId, uid, timestamps[uid] ?: 0L)
                }
            }.getOrNull()
        })
    }

    /** Groups cards up to [limit] characters; one that is longer by itself is left out. */
    internal fun batches(cards: Sequence<Pair<String, String>>, limit: Int = MAX_BATCH_CHARS): Sequence<Map<String, String>> = sequence {
        var batch = LinkedHashMap<String, String>()
        var size = 0
        for ((uid, card) in cards) {
            if (card.length > limit) continue
            if (size + card.length > limit) {
                yield(batch)
                batch = LinkedHashMap()
                size = 0
            }
            batch[uid] = card
            size += card.length
        }
        if (batch.isNotEmpty()) yield(batch)
    }

    /** The computer hangs up on a packet over 4 MiB; a character takes up to 3 bytes. */
    private const val MAX_BATCH_CHARS = 1024 * 1024

    /** KDE Connect tags every vCard with the source device/uid and a REV timestamp. */
    internal fun withMetadata(vcard: String, deviceId: String, uid: String, timestamp: Long): String {
        val end = vcard.lastIndexOf("END:VCARD")
        if (end < 0) return vcard
        return vcard.substring(0, end) + "X-KDECONNECT-ID-DEV-$deviceId:$uid\r\nREV:$timestamp\r\n" + vcard.substring(end)
    }

    private fun lookupKeyFor(context: Context, contactId: String): String? {
        context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts.LOOKUP_KEY),
            "${ContactsContract.Contacts._ID} = ?", arrayOf(contactId), null
        )?.use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return null
    }

    /** Base64 contact photo for telephony's phoneThumbnail (ContactsHelper.photoId64Encoded). */
    fun photoForNumber(context: Context, number: String): String? {
        if (number.isBlank() || !hasPermission(context)) return null
        return runCatching {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            val photo = context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.PHOTO_URI), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: return null
            context.contentResolver.openInputStream(Uri.parse(photo))?.use { input ->
                android.util.Base64.encodeToString(input.readBytes(), android.util.Base64.DEFAULT)
            }
        }.getOrNull()
    }

    fun nameForNumber(context: Context, number: String): String {
        if (number.isBlank() || !hasPermission(context)) return ""
        return runCatching {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull().orEmpty()
    }
}
