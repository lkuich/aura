package net.prototux.aare.ui.car

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.text.format.DateFormat
import android.text.format.DateUtils
import net.prototux.aare.car.VoipApp
import net.prototux.aare.car.VoipCalls
import net.prototux.aare.car.VoipTarget
import java.util.Date

internal fun Context.phoneAccess(permission: String) =
    checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

internal val phonePermissions = arrayOf(
    Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG, Manifest.permission.CALL_PHONE,
    Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS,
)

// Preserve the intended destination. Never turn a service code, extension or URI into a different call.
internal fun dialNumber(input: String): String? {
    if (input.trimStart().startsWith("-")) return null
    val number = input.filterNot { it in " ()-.\u00a0" }
    val digits = number.removePrefix("+")
    return number.takeIf { digits.length in 1..20 && digits.all { it in '0'..'9' } }
}

/** One number to call: a recent call or a contact, or a contact through a calling app ([voip]). */
internal data class Callee(val name: String, val number: String, val detail: String, val type: Int = 0, val voip: VoipTarget? = null, val photoId: Long = 0, val phoneType: Int = 0)

internal fun phoneList(context: Context, tab: PhoneTab): List<Callee>? = when (tab) {
    PhoneTab.CONTACTS -> if (context.phoneAccess(Manifest.permission.READ_CONTACTS)) contacts(context, allNumbers = true) else null
    PhoneTab.RECENTS -> if (context.phoneAccess(Manifest.permission.READ_CALL_LOG)) recents(context, history = true) else null
    PhoneTab.KEYPAD -> null
}

// Aura, 2026-12-16. Stock keeps the most recent call per number. Aura shows the actual history.
internal fun recents(context: Context, history: Boolean = false): List<Callee>? = runCatching {
    val out = ArrayList<Callee>()
    val seen = HashSet<String>()
    context.contentResolver.query(CallLog.Calls.CONTENT_URI,
        arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.NUMBER_PRESENTATION, CallLog.Calls.CACHED_PHOTO_ID),
        null, null, "${CallLog.Calls.DATE} DESC")?.use { c ->
        val showContacts = !history || context.phoneAccess(Manifest.permission.READ_CONTACTS)
        val now = System.currentTimeMillis()
        val clock = DateFormat.getTimeFormat(context)
        val limit = if (history) 100 else 30
        while (c.moveToNext() && out.size < limit) {
            val visible = c.getInt(4) == CallLog.Calls.PRESENTATION_ALLOWED
            val number = if (visible) c.getString(0).orEmpty() else ""
            if (!history && (number.isBlank() || !seen.add(number))) continue
            val name = when {
                !visible || number.isBlank() -> "Private number"
                showContacts -> c.getString(1).orEmpty()
                else -> ""
            }
            val time = c.getLong(3)
            val whenCalled = if (history && DateUtils.isToday(time)) clock.format(Date(time))
                else DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS).toString()
            out += Callee(name, number, whenCalled, c.getInt(2), photoId = if (showContacts && number.isNotBlank()) c.getLong(5) else 0)
        }
    } ?: return@runCatching null
    if (history && context.phoneAccess(Manifest.permission.READ_CONTACTS) &&
        out.any { it.name.isBlank() && it.number.isNotBlank() }) {
        // Callers can have no cached name until the system dialer has opened the log.
        return@runCatching matchNames(out, contacts(context, allNumbers = true).orEmpty())
    }
    out
}.getOrNull()

internal fun matchNames(calls: List<Callee>, directory: List<Callee>): List<Callee> {
    val names = directory.associateBy { dialNumber(it.number) }
    return calls.map { row ->
        val contact = if (row.name.isBlank()) dialNumber(row.number)?.let(names::get) else null
        if (contact == null) row else row.copy(name = contact.name, photoId = contact.photoId)
    }
}

/**
 * Stock prefers favourites and includes supported VoIP apps. Aura lists all cellular numbers.
 */
internal fun contacts(context: Context, allNumbers: Boolean = false): List<Callee>? = runCatching {
    val apps = if (allNumbers) emptyMap() else VoipCalls.available(context)
    val mimeTypes = listOf(Phone.CONTENT_ITEM_TYPE) + VoipCalls.CALL_MIME_TYPES.filterValues { it in apps }.keys
    val inMimeTypes = "${ContactsContract.Data.MIMETYPE} IN (${mimeTypes.joinToString { "?" }})"
    fun query(starred: Boolean): List<Callee>? {
        val rows = ArrayList<ContactRow>()
        context.contentResolver.query(ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.DISPLAY_NAME, ContactsContract.Data.MIMETYPE, ContactsContract.Data._ID,
                ContactsContract.Data.RAW_CONTACT_ID, Phone.NUMBER, Phone.TYPE, Phone.LABEL, Phone.PHOTO_ID),
            if (starred) "$inMimeTypes AND ${ContactsContract.Data.STARRED} = 1" else inMimeTypes, mimeTypes.toTypedArray(),
            "${ContactsContract.Data.DISPLAY_NAME} COLLATE NOCASE ASC")?.use { c ->
            while (c.moveToNext()) {
                val mime = c.getString(1) ?: continue
                val type = if (mime == Phone.CONTENT_ITEM_TYPE) Phone.getTypeLabel(context.resources, c.getInt(5), c.getString(6)).toString() else ""
                rows += ContactRow(c.getString(0).orEmpty(), mime, c.getLong(2), c.getLong(3), c.getString(4), type, c.getLong(7), c.getInt(5))
            }
        } ?: return null
        return contactCallees(rows, apps, if (allNumbers) Int.MAX_VALUE else 200)
    }
    if (allNumbers) query(false) else query(true)?.takeIf { it.isNotEmpty() } ?: query(false)
}.getOrNull()

/** A contact data row: a phone number ([typeLabel] its type), or a calling app's row for the contact. */
internal data class ContactRow(val name: String, val mimeType: String, val dataId: Long, val rawContactId: Long, val data1: String?, val typeLabel: String = "", val photoId: Long = 0, val phoneType: Int = 0)

/**
 * The car's contact list from the contacts' [rows] (sorted by name): their phone numbers, and
 * their calls through [apps] (by package; other apps' rows are left out). A calling app keeps its own
 * copy of the contact, with the phone number it calls: that number is shown with the app's name.
 * Duplicates (same name and digits, and app) go, and the list stops at [limit].
 */
internal fun contactCallees(rows: List<ContactRow>, apps: Map<String, VoipApp>, limit: Int = 200): List<Callee> {
    val phoneOfRawContact = rows.filter { it.mimeType == Phone.CONTENT_ITEM_TYPE && !it.data1.isNullOrBlank() }
        .associate { it.rawContactId to it.data1!! }
    val out = ArrayList<Callee>()
    val seen = HashSet<String>()
    for (r in rows) {
        if (out.size >= limit) break
        if (r.mimeType == Phone.CONTENT_ITEM_TYPE) {
            val number = r.data1?.takeIf { it.isNotBlank() } ?: continue
            if (!seen.add(r.name + number.filter(Char::isDigit))) continue
            out += Callee(r.name, number, "${r.typeLabel} · $number", photoId = r.photoId, phoneType = r.phoneType)
        } else {
            val app = VoipCalls.CALL_MIME_TYPES[r.mimeType]?.let(apps::get) ?: continue
            // the app's own row holds an id of its own ("123@s.example.net"), not something to show
            val number = phoneOfRawContact[r.rawContactId] ?: r.data1?.substringBefore('@')?.takeIf { it.isNotBlank() } ?: continue
            if (!seen.add(app.packageName + r.name + number.filter(Char::isDigit))) continue
            out += Callee(r.name, number, "${app.label} · $number", voip = VoipTarget(r.dataId, r.mimeType, app))
        }
    }
    return out
}

internal fun callDirection(type: Int) = when (type) {
    CallLog.Calls.INCOMING_TYPE -> "Incoming"
    CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
    CallLog.Calls.MISSED_TYPE -> "Missed"
    CallLog.Calls.REJECTED_TYPE -> "Declined"
    CallLog.Calls.BLOCKED_TYPE -> "Blocked"
    CallLog.Calls.ANSWERED_EXTERNALLY_TYPE -> "Answered elsewhere"
    else -> "Call"
}

internal fun initials(name: String): String {
    val words = name.split(' ').filter(String::isNotBlank)
    return listOfNotNull(words.firstOrNull(), words.lastOrNull()?.takeIf { words.size > 1 })
        .joinToString("") { it.substring(0, it.offsetByCodePoints(0, 1)) }.uppercase()
}
