package com.example.pinpoint

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import com.example.pinpoint.data.model.Report
import com.example.pinpoint.ui.details.ReportDetailsScreen

/** Official controls card on Report Details: scope, legal choices and what Save sends. No network. */
@RunWith(AndroidJUnit4::class)
class OfficialControlsUiTest {
    @get:Rule val compose = createComposeRule()

    /** A choice in the open dropdown (clickable), not the same word in the page's progress timeline. */
    private fun choice(label: String) = compose.onNode(hasText(label) and hasClickAction())

    private fun show(status: String, official: Boolean, saved: MutableList<Pair<String, String>>, priority: String = "Low") {
        compose.setContent {
            ReportDetailsScreen(
                onBackClick = {}, report = Report(id = "r1", ownerId = "citizen", category = "Flooding", description = "Water in the street",
                    location = "Main St", barangay = "Alangilan", status = status, priority = priority, createdAt = "2026-11-29T00:00:00Z"),
                loading = false, error = null, photo = null, official = official, busy = false,
                onUpdateStatus = { s, p -> saved += s to p }, hasVoted = false, onVote = {}, canReadOriginal = false,
                onShowOriginal = {}, history = emptyList()
            )
        }
    }

    @Test fun controlsAreHiddenWhenTheViewerCannotManageTheReport() {
        show("Pending", official = false, saved = mutableListOf())
        compose.onNodeWithText("Official controls").assertDoesNotExist()
    }

    @Test fun pendingOffersOnlyLegalMovesAndSavesTheChoice() {
        val saved = mutableListOf<Pair<String, String>>()
        show("Pending", official = true, saved = saved)
        compose.onNodeWithText("Official controls").performScrollTo().assertExists()
        compose.onNodeWithText("Status: Pending").performScrollTo().performClick()
        choice("Under Review").assertExists()
        choice("Rejected").assertExists()
        choice("Resolved").assertDoesNotExist()
        choice("In Progress").assertDoesNotExist()
        choice("Under Review").performClick()
        compose.onNodeWithText("Save status").performScrollTo().performClick()
        assertEquals(listOf("Under Review" to "Low"), saved)
    }

    @Test fun underReviewReachesInProgressResolvedAndRejected() {
        show("Under Review", official = true, saved = mutableListOf())
        compose.onNodeWithText("Status: Under Review").performScrollTo().performClick()
        listOf("In Progress", "Resolved", "Rejected").forEach { choice(it).assertExists() }
        choice("Pending").assertDoesNotExist()
    }

    @Test fun priorityOnlyChangeKeepsTheCurrentStatus() {
        val saved = mutableListOf<Pair<String, String>>()
        show("Under Review", official = true, saved = saved)
        compose.onNodeWithText("Priority: Low").performScrollTo().performClick()
        choice("High").performClick()
        compose.onNodeWithText("Save status").performScrollTo().performClick()
        assertEquals(listOf("Under Review" to "High"), saved)
    }
}
