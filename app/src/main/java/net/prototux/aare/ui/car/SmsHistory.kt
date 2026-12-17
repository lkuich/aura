package net.prototux.aare.ui.car

import android.Manifest
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.PhoneLookup
import android.provider.Telephony.Sms
import android.text.format.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

// Aura, 2026-12-16. Read only the newest sent and received texts. Never create a notification reply target.
internal data class SmsRow(val thread: Long, val address: String, val line: InboxLine)

internal fun smsThreads(newestFirst: List<SmsRow>, name: (String) -> String? = { null }) =
    newestFirst.take(RECENT_MESSAGES).groupBy { it.thread }.map { (id, rows) ->
        val address = rows.first().address
        InboxThread("sms:$id", name(address)?.takeIf { it.isNotBlank() } ?: address, ChatApp.Sms,
            rows.asReversed().map { it.line }, unread = false, canReply = false, address = address)
    }

// Android matches local and international number formats. Don't guess between different contacts.
internal fun Context.contactName(address: String): String? {
    if (!phoneAccess(Manifest.permission.READ_CONTACTS) || dialNumber(address) == null) return null
    return runCatching {
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address))
        contentResolver.query(uri, arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null)?.use { cursor ->
            buildSet { while (cursor.moveToNext()) cursor.getString(0)?.let(::add) }.singleOrNull()
        }
    }.getOrNull()
}

internal fun Context.smsHistory() = callbackFlow {
    val observer = object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) { trySend(Unit) }
    }
    contentResolver.registerContentObserver(Sms.CONTENT_URI, true, observer)
    if (phoneAccess(Manifest.permission.READ_CONTACTS)) runCatching {
        contentResolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer)
    }
    trySend(Unit)
    awaitClose { contentResolver.unregisterContentObserver(observer) }
}.conflate().map {
    if (!phoneAccess(Manifest.permission.READ_SMS)) null else {
        val columns = arrayOf(Sms.THREAD_ID, Sms.ADDRESS, Sms.BODY, Sms.DATE, Sms.TYPE)
        contentResolver.query(Sms.CONTENT_URI, columns,
            "${Sms.TYPE} IN (${Sms.MESSAGE_TYPE_INBOX}, ${Sms.MESSAGE_TYPE_SENT})", null,
            "${Sms.DATE} DESC, ${Sms._ID} DESC")?.use { cursor ->
            val rows = mutableListOf<SmsRow>()
            while (rows.size < RECENT_MESSAGES) {
                if (!cursor.moveToNext()) break
                val address = cursor.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                val text = cursor.getString(2)?.takeIf { it.isNotBlank() } ?: continue
                val date = cursor.getLong(3)
                val flags = DateUtils.FORMAT_SHOW_TIME or
                    if (DateUtils.isToday(date)) 0 else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
                val time = DateUtils.formatDateTime(this, date, flags)
                rows += SmsRow(cursor.getLong(0), address, InboxLine(text, time, cursor.getInt(4) == Sms.MESSAGE_TYPE_SENT, timeMs = date))
            }
            smsThreads(rows, ::contactName)
        }
    }
}.catch { error ->
    if (error !is RuntimeException) throw error
    emit(null)
}.flowOn(Dispatchers.IO)
