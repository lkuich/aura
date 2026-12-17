package net.prototux.aare.host

import android.provider.CallLog.Calls
import android.provider.ContactsContract.CommonDataKinds.Phone
import kotlinx.coroutines.runBlocking
import net.prototux.aare.ui.car.Callee
import net.prototux.aare.ui.car.PhoneTab
import org.junit.Assert.*
import org.junit.Test

class VoicePhoneTest {
    private val jo = Callee("Jo", "+1 (604) 555-0111", "Mobile · +16045550111", photoId = 987654321, phoneType = Phone.TYPE_MOBILE)
    private val home = jo.copy(number = "6045550112", detail = "Home · 6045550112", phoneType = Phone.TYPE_HOME)
    private var rows: List<Callee>? = listOf(jo, home)
    private var time = 0L
    private val phone = VoicePhone({ time }) { rows }

    private suspend fun search() = phone.lookup(PhoneTab.CONTACTS, "jo").getJSONArray("matches")
    private suspend fun stage(): VoicePhone.Review {
        phone.review(search().getJSONObject(0).getString("id"))
        return requireNotNull(phone.pending)
    }

    @Test fun limitedLabelsWithSeparateIdsAndNoRawRecords() = runBlocking {
        rows = listOf(jo.copy(name = "Jodie"), jo, home, jo.copy(name = "Joseph"))
        val hits = search()
        assertEquals(3, hits.length())
        assertEquals("Jo", hits.getJSONObject(0).getString("name"))
        assertEquals("mobile", hits.getJSONObject(0).getString("kind"))
        assertEquals("home", hits.getJSONObject(1).getString("kind"))
        assertFalse(hits.toString().contains("555011"))
        assertFalse(hits.toString().contains("987654321"))
        val second = hits.getJSONObject(1).getString("id")
        assertNotEquals(hits.getJSONObject(0).getString("id"), second)
        assertFalse(phone.review(second).toString().contains(home.number))
        val approval = requireNotNull(phone.pending)
        assertEquals(home.number, phone.confirm(approval))
        assertNull(phone.confirm(approval))
        assertTrue(phone.review(second).has("error"))
    }

    @Test fun recentsRespectFiltersPrivateNumbersAndNumericDisplayNames() = runBlocking {
        rows = listOf(jo.copy(type = Calls.OUTGOING_TYPE), Callee("Private number", "", "Today", Calls.MISSED_TYPE),
            Callee(home.number, home.number, "Yesterday", Calls.MISSED_TYPE))
        val hits = phone.lookup(PhoneTab.RECENTS, "missed").getJSONArray("matches")
        assertEquals(2, hits.length())
        assertFalse(hits.getJSONObject(0).has("id"))
        assertEquals("Missed", hits.getJSONObject(1).getString("direction"))
        assertFalse(hits.toString().contains(home.number))
        phone.review(hits.getJSONObject(1).getString("id"))
        assertEquals(home.number, phone.confirm(requireNotNull(phone.pending)))
    }

    @Test fun onlyLatestResultAndUninterruptedReviewCanBeUsed() = runBlocking {
        assertTrue(phone.lookup(PhoneTab.CONTACTS, " ").has("error"))
        val old = search().getJSONObject(0).getString("id")
        search()
        assertTrue(phone.review(old).has("error"))
        val interrupted = stage()
        phone.cancel()
        assertNull(phone.confirm(interrupted))
        val first = stage()
        val second = stage()
        assertNull(phone.confirm(first))
        assertEquals("+16045550111", phone.confirm(second))
        val expired = stage()
        time += 30_000
        assertNull(phone.confirm(expired))
    }

    @Test fun changedOrRevokedDirectoryCannotAuthorizeOriginalCall() = runBlocking {
        val changed = stage()
        rows = listOf(jo.copy(name = "Someone else"), home)
        assertNull(phone.confirm(changed))
        val revoked = stage()
        rows = null
        assertNull(phone.confirm(revoked))
        assertTrue(phone.lookup(PhoneTab.CONTACTS, "Jo").has("error"))
    }
}
