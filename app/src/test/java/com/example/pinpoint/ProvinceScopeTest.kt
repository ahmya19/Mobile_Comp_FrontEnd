package com.example.pinpoint

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.pinpoint.data.model.BATANGAS_CITIES
import com.example.pinpoint.data.model.Citizen
import com.example.pinpoint.data.model.DEFAULT_CITY
import com.example.pinpoint.data.model.PROVINCE
import com.example.pinpoint.data.model.ReportDraft
import com.example.pinpoint.util.SmsFormatHelper

/** CP-57: the app covers the whole province of Batangas; every report carries a city or municipality. */
class ProvinceScopeTest {
    private fun draft(city: String?) = ReportDraft("Road Damage", "A large pothole near the school.", "Main Road", "Poblacion", city = city)

    @Test fun provinceListHasThe34LocalGovernmentsWithoutDuplicates() {
        assertEquals(34, BATANGAS_CITIES.size)
        assertEquals(34, BATANGAS_CITIES.toSet().size)
        assertTrue(DEFAULT_CITY in BATANGAS_CITIES)
        assertEquals(4, BATANGAS_CITIES.count { it.endsWith(" City") })
    }

    @Test fun aDraftWithoutACityBelongsToBatangasCity() {
        // Drafts queued before CP-57 were saved as JSON without a city, and Gson leaves such a field null.
        val old = Gson().fromJson("""{"category":"Road Damage","description":"A large pothole near the school.","location":"Main Road","barangay":"Alangilan"}""", ReportDraft::class.java)
        assertEquals(DEFAULT_CITY, old.resolvedCity)
        old.validate()
        assertEquals(DEFAULT_CITY, draft("  ").resolvedCity)
    }

    @Test fun aCityOutsideBatangasIsRejected() {
        draft("Lipa City").validate()
        assertEquals("Lipa City", draft("Lipa City").resolvedCity)
        val failure = runCatching { draft("Manila").validate() }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure?.message.orEmpty().contains("Batangas"))
    }

    @Test fun theCityRoundTripsThroughTheQueueJson() {
        val json = Gson().toJson(draft("Tanauan City"))
        assertEquals("Tanauan City", Gson().fromJson(json, ReportDraft::class.java).resolvedCity)
    }

    @Test fun areaLabelsFollowTheRole() {
        assertEquals(PROVINCE, Citizen("1", "a@b.c", "Ana").areaLabel)
        assertEquals("Alangilan, Batangas City", Citizen("2", "a@b.c", "Off", official = true, barangay = "Alangilan", city = "Batangas City").areaLabel)
        assertEquals("Lipa City", Citizen("3", "a@b.c", "Off", official = true, barangay = null, city = "Lipa City").areaLabel)
        assertEquals(DEFAULT_CITY, Citizen("4", "a@b.c", "Off", official = true).areaLabel)
    }

    @Test fun smsFormatUsesTheChosenAreaAndFallsBackToTheCity() {
        assertEquals("PIN ROAD;Lipa City;Large pothole near the plaza", SmsFormatHelper.buildMessage("road", "Lipa City", "Large pothole near the plaza"))
        assertTrue(SmsFormatHelper.buildMessage("road", " ", "Large pothole near the plaza").startsWith("PIN ROAD;$DEFAULT_CITY;"))
        assertFalse(SmsFormatHelper.buildMessage("road", "Lipa City", "x").contains("Alangilan"))
    }
}
