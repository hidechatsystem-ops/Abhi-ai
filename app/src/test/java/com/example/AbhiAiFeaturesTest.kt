package com.example

import com.example.core.ABHIDateTime
import com.example.data.AbhiAiRepository
import com.example.data.AssistantItemKind
import com.example.data.AssistantMode
import com.example.data.AssistantTaskItem
import com.example.data.ConversationThread
import com.example.data.CountryHolidayFetchResult
import com.example.data.DEFAULT_VERIFIED_OWNER_PROFILE
import com.example.data.HolidayDataService
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.OfficialHolidayRecord
import com.example.data.ResponseStyle
import com.example.data.SavedTurn
import com.example.data.VERIFIED_OWNER_EMAIL
import com.example.data.isVerifiedOwnerUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AbhiAiFeaturesTest {

    @Test
    fun `live timezone resolution supports India Bihar Mithilanchal and global cities`() {
        assertEquals("Asia/Kolkata", ABHIDateTime.resolveZoneId("India"))
        assertEquals("Asia/Kolkata", ABHIDateTime.resolveZoneId("Bihar"))
        assertEquals("Asia/Kolkata", ABHIDateTime.resolveZoneId("Mithilanchal"))
        assertEquals("Asia/Kathmandu", ABHIDateTime.resolveZoneId("Nepal"))
        assertEquals("Asia/Tokyo", ABHIDateTime.resolveZoneId("Tokyo"))
        assertEquals("Europe/London", ABHIDateTime.resolveZoneId("London"))
        assertEquals("America/New_York", ABHIDateTime.resolveZoneId("USA"))
        assertEquals("UTC", ABHIDateTime.resolveZoneId("UTC"))
    }

    @Test
    fun `live datetime context includes verified current time and requested regions`() {
        val ist = ABHIDateTime.getCurrentDateTime("Asia/Kolkata")
        assertTrue(ist.contains("Date:"))
        assertTrue(ist.contains("Time:"))
        assertTrue(ist.contains("Timezone: Asia/Kolkata"))

        val promptContext = ABHIDateTime.buildLiveTimeContextForPrompt("What time is it in Tokyo and Bihar?")
        assertTrue(promptContext.contains("LIVE VERIFIED SYSTEM DATE & TIME"))
        assertTrue(promptContext.contains("Asia/Kolkata"))
        assertTrue(promptContext.contains("Asia/Tokyo"))
    }

    @Test
    fun `holiday query detection handles regional festivals and formats prompt context`() {
        val service = HolidayDataService()

        val chhath = service.detectHolidayQuery("When is Chhath festival in Bihar 2026?", defaultYear = 2025)
        assertNotNull(chhath)
        assertEquals("IN", chhath?.first)
        assertTrue(chhath?.second?.contains("Bihar") == true)
        assertEquals(2026, chhath?.third)

        val japan = service.detectHolidayQuery("Show public holidays in Japan", defaultYear = 2026)
        assertNotNull(japan)
        assertEquals("JP", japan?.first)
        assertEquals(2026, japan?.third)

        val nonHoliday = service.detectHolidayQuery("Explain Newton's second law", defaultYear = 2026)
        assertNull(nonHoliday)

        val formatted = service.formatAsPromptContext(
            CountryHolidayFetchResult(
                countryName = "India (Bihar)",
                countryCode = "IN",
                year = 2026,
                sourceUrl = "https://date.nager.at/PublicHolidays/IN/2026",
                holidays = listOf(
                    OfficialHolidayRecord(
                        date = "2026-01-26",
                        localName = "गणतंत्र दिवस",
                        name = "Republic Day",
                        global = true,
                        types = listOf("Public")
                    )
                )
            )
        )
        assertTrue(formatted.contains("India (Bihar)"))
        assertTrue(formatted.contains("Republic Day"))
        assertTrue(formatted.contains("tentative"))
    }

    @Test
    fun `multilingual language detection covers Hindi Maithili Hinglish and English`() {
        assertEquals("hi", AbhiAiRepository.detectLanguageCode("आज बिहार का मौसम कैसा है?"))
        assertEquals("mai", AbhiAiRepository.detectLanguageCode("अहाँ कोना छी? मैथिली मे उत्तर दिअ।"))
        assertEquals("hinglish", AbhiAiRepository.detectLanguageCode("Aaj Bihar ka samay aur mausam kya hai batao"))
        assertEquals("en", AbhiAiRepository.detectLanguageCode("Explain Kotlin coroutines and Flows"))
    }

    @Test
    fun `photo marker stripping extracts visual query cleanly`() {
        val raw = "Patna is the capital of Bihar on the Ganges.\n[[PHOTO_QUERY: Patna Bihar Gandhi Setu]]"
        val (cleanText, query) = AbhiAiRepository.stripPhotoMarker(raw)
        assertEquals("Patna is the capital of Bihar on the Ganges.", cleanText)
        assertEquals("Patna Bihar Gandhi Setu", query)
    }

    @Test
    fun `verified owner profile defaults match exact specification`() {
        val profile = DEFAULT_VERIFIED_OWNER_PROFILE
        assertEquals("Abhishek Kumar", profile.ownerName)
        assertEquals("ABHI AI", profile.appName)
        assertEquals("@smart__abhishek", profile.creatorHandle)
        assertEquals("Bihar", profile.state)
        assertEquals("India", profile.country)
        assertTrue(profile.projects.containsAll(listOf("ABHI AI", "chatingtyping", "GPT Master", "MASTI WORLD", "Bharat Pay / IndiaPay AI")))
        assertEquals("cmind8256@gmail.com", VERIFIED_OWNER_EMAIL)
        assertFalse(isVerifiedOwnerUser(null))
    }

    @Test
    fun `workspace enums and models resolve safely with fallbacks`() {
        assertEquals(AssistantMode.TEACHER, AssistantMode.fromId("teacher"))
        assertEquals(AssistantMode.CODER, AssistantMode.fromId("CODER"))
        assertEquals(AssistantMode.CREATOR, AssistantMode.fromId("CREATOR"))
        assertEquals(AssistantMode.TRANSLATOR, AssistantMode.fromId("TRANSLATOR"))
        assertEquals(AssistantMode.GENERAL, AssistantMode.fromId("unknown_mode"))

        assertEquals(ResponseStyle.CONCISE, ResponseStyle.fromId("concise"))
        assertEquals(ResponseStyle.DETAILED, ResponseStyle.fromId("DETAILED"))
        assertEquals(ResponseStyle.BALANCED, ResponseStyle.fromId(null))

        assertEquals(MemoryCategory.STUDY, MemoryCategory.fromId("study"))
        assertEquals(MemoryCategory.FACT, MemoryCategory.fromId("unknown"))

        assertEquals(AssistantItemKind.REMINDER, AssistantItemKind.fromId("reminder"))
        assertEquals(AssistantItemKind.TASK, AssistantItemKind.fromId(null))

        val thread = ConversationThread(
            id = "t1",
            userId = "u1",
            title = "Kotlin Help",
            pinned = true,
            mode = AssistantMode.CODER.id,
            messages = listOf(SavedTurn(role = "user", text = "Hi", lang = "en"))
        )
        assertTrue(thread.pinned)
        assertEquals(1, thread.messages.size)

        val mem = MemoryItem(id = "m1", userId = "u1", content = "Prefers Hindi explanations", category = MemoryCategory.PREFERENCE.id)
        assertEquals("Prefers Hindi explanations", mem.content)

        val task = AssistantTaskItem(id = "a1", userId = "u1", kind = AssistantItemKind.TASK.id, title = "Revise Physics", completed = false)
        assertFalse(task.completed)
    }
}
