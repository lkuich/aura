package net.prototux.aare.host

import android.provider.CallLog.Calls
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import net.prototux.aare.ui.car.Callee
import net.prototux.aare.ui.car.PhoneTab
import net.prototux.aare.ui.car.callDirection
import net.prototux.aare.ui.car.dialNumber
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** One consented session. Only the latest lookup can be used to prepare a call. */
internal class VoicePhone(
    private val now: () -> Long,
    private val read: suspend (PhoneTab) -> List<Callee>?,
) {
    class Review(val name: String, val number: String, val tab: PhoneTab, val expires: Long)

    private val choices = mutableMapOf<String, Review>()
    var pending by mutableStateOf<Review?>(null)
        private set

    fun cancel() { pending = null }

    suspend fun lookup(tab: PhoneTab, query: String): JSONObject {
        cancel()
        choices.clear()
        val history = tab == PhoneTab.RECENTS
        val term = query.trim()
        if (!history && (term.length !in 2..64 || !term.any(Char::isLetter))) {
            return error("Ask for a more specific name")
        }
        val rows = read(tab) ?: return error("Phone list unavailable. Check permissions in Aura on the phone.")
        val matches = if (history) rows.asSequence().filter {
            when (term) {
                "all" -> true
                "missed" -> it.type == Calls.MISSED_TYPE
                "incoming" -> it.type == Calls.INCOMING_TYPE
                "outgoing" -> it.type == Calls.OUTGOING_TYPE
                else -> false
            }
        } else rows.asSequence().filter { it.name.contains(term, ignoreCase = true) }
            .sortedByDescending { it.name.equals(term, ignoreCase = true) }

        val results = JSONArray()
        for (row in matches.take(3)) {
            val number = dialNumber(row.number)
            // Android may use the phone number itself as the display name.
            val name = row.name.filter { it.isLetter() || it in " '-." }.trim().take(60)
                .takeIf { it.any(Char::isLetter) } ?: "Unknown caller"
            val item = JSONObject().put("name", name)
            if (history) {
                item.put("direction", callDirection(row.type)).put("when", row.detail)
            } else {
                val kind = when (row.phoneType) {
                    Phone.TYPE_MOBILE -> "mobile"
                    Phone.TYPE_WORK_MOBILE -> "work mobile"
                    Phone.TYPE_HOME -> "home"
                    Phone.TYPE_WORK -> "work"
                    Phone.TYPE_MAIN -> "main"
                    else -> null
                }
                if (kind != null) item.put("kind", kind)
            }
            if (number != null && row.voip == null) {
                val id = UUID.randomUUID().toString()
                choices[id] = Review(row.name, number, tab, now() + 30_000)
                item.put("id", id)
            }
            results.put(item)
        }
        return JSONObject().put("matches", results)
    }

    fun messageContact(id: String) = choices[id]?.takeIf {
        it.tab == PhoneTab.CONTACTS && now() < it.expires
    }

    suspend fun stillSaved(contact: Review): Boolean {
        val rows = read(contact.tab) ?: return false
        return now() < contact.expires && rows.any {
            it.voip == null && it.name == contact.name && dialNumber(it.number) == contact.number
        }
    }

    fun review(id: String): JSONObject {
        pending = choices[id]?.takeIf { now() < it.expires }
        choices.clear()
        if (pending == null) return error("Look up the caller again")
        return JSONObject().put("status", "Waiting for the user to press Call on screen. No call started.")
    }

    // Consume before suspending. A stale button or a second tap cannot authorize another number.
    suspend fun confirm(review: Review): String? {
        if (pending !== review) return null
        cancel()
        if (now() >= review.expires) return null
        return review.number.takeIf { stillSaved(review) }
    }

    private fun error(message: String) = JSONObject().put("error", message)
}
