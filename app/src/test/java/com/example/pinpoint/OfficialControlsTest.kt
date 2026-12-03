package com.example.pinpoint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.pinpoint.data.model.Citizen
import com.example.pinpoint.data.model.Report
import com.example.pinpoint.data.model.allowedStatuses

/** Official controls: visible only inside the official's authority, and only legal status moves are offered. */
class OfficialControlsTest {
    private fun official(barangay: String?, city: String?) = Citizen("o", "o@x.ph", "Official", true, barangay, city = city)
    private fun report(barangay: String, city: String) = Report(id = "r", barangay = barangay, city = city)

    @Test fun barangayOfficialManagesOwnBarangayAndCityOnly() {
        val o = official("Alangilan", "Batangas City")
        assertTrue(o.canManage(report("Alangilan", "Batangas City")))
        assertTrue(o.canManage(report(" alangilan ", "batangas city")))
        assertFalse(o.canManage(report("Alangilan", "Lipa City")))
        assertFalse(o.canManage(report("Kayumanggi", "Batangas City")))
    }

    @Test fun cityWideOfficialManagesEveryBarangayInTheirCity() {
        val o = official(null, "Lipa City")
        assertTrue(o.canManage(report("Kayumanggi", "Lipa City")))
        assertFalse(o.canManage(report("Kayumanggi", "Batangas City")))
    }

    @Test fun citizensAndMissingReportsNeverManage() {
        assertFalse(Citizen("c", "c@x.ph", "Citizen").canManage(report("Alangilan", "Batangas City")))
        assertFalse(official("Alangilan", "Batangas City").canManage(null))
    }

    @Test fun menuOffersOnlyServerLegalMoves() {
        assertEquals(listOf("Pending", "Under Review", "Rejected"), allowedStatuses("Pending"))
        assertEquals(listOf("Under Review", "In Progress", "Resolved", "Rejected"), allowedStatuses("Under Review"))
        assertEquals(listOf("In Progress", "Under Review", "Resolved"), allowedStatuses("In Progress"))
        assertEquals(listOf("Resolved", "Under Review"), allowedStatuses("Resolved"))
    }
}


/** CP-60: the owner may edit or withdraw only an untouched, submitted report. */
class OwnerEditRuleTest {
    private fun report(status: String = "Pending", votes: Int = 0, priority: String = "Low", owner: String = "me", pending: Boolean = false) =
        Report(id = "r", ownerId = owner, status = status, voteCount = votes, priority = priority, pendingSync = pending)

    @Test fun untouchedOwnReportCanBeChanged() = assertTrue(report().canBeChangedBy("me"))
    @Test fun anotherAccountOrSignedOutCannot() { assertFalse(report().canBeChangedBy("you")); assertFalse(report().canBeChangedBy(null)) }
    @Test fun reviewedVotedOrPrioritisedReportsAreLocked() {
        assertFalse(report(status = "Under Review").canBeChangedBy("me"))
        assertFalse(report(votes = 1).canBeChangedBy("me"))
        assertFalse(report(priority = "Medium").canBeChangedBy("me"))
    }
    @Test fun unsentReportsUseTheLocalEditPathInstead() = assertFalse(report(pending = true).canBeChangedBy("me"))
}
