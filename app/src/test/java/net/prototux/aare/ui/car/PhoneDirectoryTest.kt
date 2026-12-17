package net.prototux.aare.ui.car

import android.provider.CallLog
import org.junit.Assert.*
import org.junit.Test

class PhoneDirectoryTest {
    @Test fun onlyCompleteTelephoneNumbersCanBeSubmitted() {
        assertEquals("+16045550123", dialNumber("+1 (604) 555-0123"))
        assertEquals("01234", dialNumber("01 234"))
        for (input in listOf("", " ", "+", "-1", "*123#", "+1+23", "123,4", "3;4", "604 ext 23", "tel:555", "0".repeat(21)))
            assertNull(input, dialNumber(input))
    }

    @Test fun matchingPreservesRepeatedCallsAndNeverGuessesPrivateNumbers() {
        val call = Callee("", "+16045550123", "12:30", CallLog.Calls.MISSED_TYPE)
        val named = call.copy(name = "Original")
        val hidden = call.copy(number = "")
        val directory = listOf(Callee("Alex", "+1 (604) 555-0123", "Mobile", photoId = 7), Callee("Other", "", ""))
        val resolved = call.copy(name = "Alex", photoId = 7)
        assertEquals(listOf(resolved, named, resolved, hidden), matchNames(listOf(call, named, call, hidden), directory))
    }

    @Test fun labelAndInitialsFitTheDirectory() {
        assertEquals("AR", initials("  Alex  M Rivera "))
        assertEquals("É", initials("Émile"))
        assertEquals("Missed", callDirection(CallLog.Calls.MISSED_TYPE))
        assertEquals("Declined", callDirection(CallLog.Calls.REJECTED_TYPE))
        assertEquals("Answered elsewhere", callDirection(CallLog.Calls.ANSWERED_EXTERNALLY_TYPE))
    }
}
