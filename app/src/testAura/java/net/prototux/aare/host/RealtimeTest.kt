package net.prototux.aare.host

import kotlinx.coroutines.runBlocking
import java.io.File
import net.prototux.aare.audio.MicRouter
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class RealtimeTest {
    @Test fun personalAccessSurvivesConnectionsButTemporarySecretsExpireAndAreConsumed() {
        val file = File.createTempFile("voice", ".json")
        try {
            file.writeText("""{"personal_key":"sk-test"}""")
            repeat(12) { assertEquals("sk-test", file.voiceKey(consume = true)) }
            file.writeText("""{"personal_key":"ek_wrong"}""")
            assertNull(file.voiceKey(consume = true))
            file.writeText("""{"keys":[{"value":"ek_test","expires_at":4102444800}]}""")
            assertEquals("ek_test", file.voiceKey(consume = false))
            assertEquals("ek_test", file.voiceKey(consume = true))
            assertNull(file.voiceKey(consume = true))
            file.writeText("""{"value":"ek_old","expires_at":1}""")
            assertNull(file.voiceKey(consume = false))
        } finally {
            file.delete()
        }
    }

    private var protocol = Realtime()
    private val actions = mutableListOf<String>()

    private fun finish(name: String, args: String, status: String = "completed"): List<JSONObject> {
        val call = JSONObject().put("type", "function_call").put("call_id", "c1")
            .put("name", name).put("arguments", args)
        val result = JSONObject().put("id", "r1").put("status", status).put("output", JSONArray().put(call))
        return runBlocking {
            protocol.complete(result, { JSONObject().put("range_km", 87) }, { tool, arg ->
                actions.add("$tool $arg")
                JSONObject()
            }) {
                actions.add(it)
                JSONObject().put("requested", it)
            }
        }
    }

    @Test fun dashboardAndHangupRespectSessionScope() {
        for (driving in listOf(true, false)) {
            protocol = Realtime(driving)
            protocol.begin("r1")
            finish("dashboard", """{"action":"send","value":""}""")
            assertEquals(if (driving) emptyList() else listOf("send "), actions)
            actions.clear()
            protocol = Realtime(driving)
            protocol.begin("r1")
            assertTrue(finish("end_session", "{}").isEmpty())
            assertEquals(listOf("end_session "), actions)
            actions.clear()
        }
    }

    @Test fun exposesParkedToolsAndReturnsCorrelatedReadings() {
        val session = protocol.configure().getJSONObject("session")
        val tools = session.getJSONArray("tools")
        assertEquals(listOf("vehicle_status", "car_media", "phone_open", "phone_contacts", "phone_recents", "phone_review", "dashboard", "end_session"),
            (0 until tools.length()).map { tools.getJSONObject(it).getString("name") })
        protocol.begin("r1")
        val messages = finish("vehicle_status", "{}")
        assertEquals("response.create", messages.last().getString("type"))
        val item = messages.first().getJSONObject("item")
        assertEquals("c1", item.getString("call_id"))
        assertEquals(87, JSONObject(item.getString("output")).getInt("range_km"))
        assertTrue(actions.isEmpty())
    }

    @Test fun interruptedCancelledLateAndRepeatedCallsCannotSkipTwice() {
        val args = """{"action":"next"}"""
        protocol.begin("r1")
        protocol.interrupt()
        assertFalse(protocol.accepts("r1"))
        assertTrue(finish("car_media", args).isEmpty())
        protocol.begin("r2")
        assertTrue(finish("car_media", args).isEmpty())
        assertTrue(protocol.accepts("r2"))
        protocol.begin("r1")
        assertTrue(finish("car_media", args, "cancelled").isEmpty())
        assertTrue(actions.isEmpty())
        repeat(2) {
            protocol.begin("r1")
            finish("car_media", args)
        }
        assertEquals(listOf("next"), actions)
    }

    @Test fun unknownToolsAndInvalidArgumentsFailClosed() {
        for ((tool, args) in listOf("car_reply" to "{}", "phone_open" to """{"tab":"hidden"}""",
            "phone_review" to """{"id":"x","confirmed":true}""", "phone_contacts" to """{"name":2}""",
            "phone_recents" to """{"filter":"everything"}""", "phone_call" to """{"number":"555"}""", "car_media" to "bad",
            "car_media" to """{"action":"dial"}""", "car_media" to """{"action":"play","other":true}""")) {
            val test = RealtimeTest()
            test.protocol.begin("r1")
            val output = test.finish(tool, args).first().getJSONObject("item").getString("output")
            assertTrue(JSONObject(output).has("error"))
            assertTrue(test.actions.isEmpty())
        }
    }

    @Test fun focusedChatRequestsOnlyReplyActionsAndRejectsUnrelatedTools() {
        for ((name, args) in listOf("dashboard" to """{"action":"conversation","value":"Someone"}""",
            "dashboard" to """{"action":"dictate","value":""}""", "phone_contacts" to """{"name":"Jo"}""",
            "car_media" to """{"action":"play"}""", "end_session" to "{}")) {
            protocol = Realtime()
            val session = protocol.configure("specific chat", replyOnly = true).getJSONObject("session")
            assertTrue(session.getString("instructions").contains("specific chat"))
            assertEquals(1, session.getJSONArray("tools").length())
            assertEquals("dashboard", protocol.userResponse().getJSONObject("response")
                .getJSONObject("tool_choice").getString("name"))
            protocol.begin("r1")
            finish(name, args)
            assertTrue(actions.isEmpty())
        }
        protocol = Realtime()
        protocol.configure(replyOnly = true)
        protocol.begin("r1")
        val next = finish("dashboard", """{"action":"draft","value":"See you soon"}""").last()
        assertEquals(listOf("draft See you soon"), actions)
        assertFalse(next.has("response"))
        protocol.configure()
        assertFalse(protocol.userResponse().has("response"))
        val driving = Realtime(mediaOnly = true)
        assertFalse(driving.configure("private", replyOnly = true).toString().contains("private"))
    }

    @Test fun phoneToolsOnlyDispatchParkedWithExactArguments() {
        for ((name, args) in listOf("phone_open" to """{"tab":"contacts"}""", "phone_recents" to """{"filter":"missed"}""",
            "phone_contacts" to """{"name":"Jo"}""", "phone_review" to """{"id":"x"}""")) {
            for (driving in listOf(true, false)) {
                actions.clear()
                protocol = Realtime(mediaOnly = driving)
                protocol.begin("r1")
                finish(name, args)
                assertEquals(if (driving) 0 else 1, actions.size)
            }
        }
    }

    @Test fun drivingOnlyExposesMediaAndRejectsVehicleRequestsLocally() {
        protocol = Realtime(mediaOnly = true)
        val tools = protocol.configure().getJSONObject("session").getJSONArray("tools")
        assertEquals(2, tools.length())
        assertEquals("end_session", tools.getJSONObject(1).getString("name"))
        assertEquals("car_media", tools.getJSONObject(0).getString("name"))
        protocol.begin("r1")
        val output = finish("vehicle_status", "{}").first().getJSONObject("item").getString("output")
        assertTrue(JSONObject(output).has("error"))
        assertTrue(actions.isEmpty())
    }

    @Test fun drivingSearchIsBoundToSpotifyAndNeverGrantsDashboardTools() {
        val spotify = Realtime(mediaOnly = true, drivingSpotify = true)
        val tools = spotify.configure().getJSONObject("session").getJSONArray("tools")
        assertEquals(listOf("car_media", "spotify_search", "spotify_play", "end_session"),
            (0 until tools.length()).map { tools.getJSONObject(it).getString("name") })
        for ((name, args) in listOf("spotify_search" to """{"query":" Africa Toto "}""",
            "spotify_play" to """{"number":2}""")) {
            for (enabled in listOf(true, false)) {
                actions.clear()
                protocol = Realtime(mediaOnly = true, drivingSpotify = enabled)
                protocol.begin("r1")
                finish(name, args)
                assertEquals(if (enabled) listOf(if (name == "spotify_search") "spotify_search Africa Toto" else "spotify_play 2")
                    else emptyList(), actions)
            }
        }
        for ((name, args) in listOf("dashboard" to """{"action":"music_search","value":"Africa"}""",
            "spotify_search" to """{"query":" "}""", "spotify_search" to """{"query":"${"a".repeat(121)}"}""",
            "spotify_play" to """{"uri":"spotify:track:abc"}""", "spotify_play" to """{"number":0}""",
            "spotify_play" to """{"number":4}""", "spotify_play" to """{"number":1,"extra":true}""")) {
            protocol = Realtime(mediaOnly = true, drivingSpotify = true)
            protocol.begin("r1")
            finish(name, args)
            assertTrue(actions.isEmpty())
        }
    }

    @Test fun drivingAcceptsOnlySupportedPlaybackCommandsOnce() {
        for (command in listOf("play", "pause", "back_10", "forward_30")) {
            protocol = Realtime(mediaOnly = true)
            actions.clear()
            repeat(2) {
                protocol.begin("r1")
                finish("car_media", JSONObject().put("action", command).toString())
            }
            assertEquals(listOf(command), actions)
        }
    }

    @Test fun consentDoesNotCrossParkingTransitionsOrUnknownStatus() {
        assertTrue(voiceStatusMatches(0, false))
        assertTrue(voiceStatusMatches(1, true))
        assertFalse(voiceStatusMatches(1, false))
        assertFalse(voiceStatusMatches(0, true))
        for (mediaOnly in listOf(true, false)) assertFalse(voiceStatusMatches(null, mediaOnly))
    }

    @Test fun phonePreviewHasMessagingAndContactsWithoutVehicleReadings() {
        val session = Realtime(preview = true).configure().getJSONObject("session")
        val tools = session.getJSONArray("tools")
        val names = (0 until tools.length()).map { tools.getJSONObject(it).getString("name") }
        assertTrue("phone_contacts" in names)
        assertTrue("dashboard" in names)
        assertFalse("vehicle_status" in names)
        assertTrue(session.getString("instructions").contains("phone preview"))
    }

    @Test fun personalNotesAreQuotedAndOnlySharedInParkedVoiceSessions() {
        val note = "My wife is Maya Chen.\nShe uses \"Maya C\" in Messages."
        val parked = Realtime(aboutMe = note).configure("Search").getJSONObject("session")
        assertTrue(parked.getString("instructions").contains(JSONObject.quote(note)))
        assertTrue(parked.getString("instructions").contains("Search"))
        assertFalse(Realtime(true, note).configure().toString().contains("Maya"))
        assertFalse(Realtime().configure().toString().contains("Personal notes"))
    }

    @Test fun automaticTurnsWaitForPlaybackAndCabinEcho() {
        for (driving in listOf(true, false)) {
            val vad = Realtime(driving).configure().getJSONObject("session").getJSONObject("audio")
                .getJSONObject("input").getJSONObject("turn_detection")
            assertFalse(vad.getBoolean("interrupt_response"))
            assertFalse(vad.getBoolean("create_response"))
        }
        val turn = VoiceTurn()
        assertTrue(turn.listening)
        turn.stopListening()
        assertFalse(turn.resume(5000))
        turn.playbackEnded(5500)
        assertFalse(turn.resume(5949))
        assertFalse(turn.listening)
        assertTrue(turn.resume(5950))
        assertTrue(turn.listening)
        assertFalse(turn.resume(6000))
        turn.stopListening()
        assertFalse(turn.resume(7000))
    }

    @Test fun micPcmIsConvertedTo24kMonoFromTheRequestedSlice() {
        val pcm = byteArrayOf(99, 99, 0, 0, 30, 0, 99, 99)
        assertArrayEquals(byteArrayOf(0, 0, 20, 0, 30, 0), MicRouter.downmixResample(pcm, 2, 4, 16000, 1, 24000))
    }
}
