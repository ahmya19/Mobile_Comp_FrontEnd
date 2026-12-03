package com.example.pinpoint

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import com.example.pinpoint.data.model.Report
import com.example.pinpoint.data.model.ReportDraft
import com.example.pinpoint.ui.details.ReportDetailsScreen

/** CP-60: the owner's "Your report" card on Report Details. No network. */
@RunWith(AndroidJUnit4::class)
class OwnerEditUiTest {
    @get:Rule val compose = createComposeRule()

    private fun show(canModify: Boolean, edits: MutableList<ReportDraft>, withdrawals: MutableList<Unit>) {
        compose.setContent {
            ReportDetailsScreen(
                onBackClick = {}, report = Report(id = "r1", ownerId = "me", category = "Flooding", description = "Water in the street",
                    location = "Main St", barangay = "Alangilan", status = "Pending", createdAt = "2026-11-29T00:00:00Z", latitude = 13.78, longitude = 121.07),
                loading = false, error = null, photo = null, official = false, busy = false, onUpdateStatus = { _, _ -> },
                hasVoted = false, onVote = {}, canReadOriginal = false, onShowOriginal = {}, history = emptyList(),
                canModify = canModify, onEdit = { edits += it }, onWithdraw = { withdrawals += Unit }
            )
        }
    }

    @Test fun lockedReportsShowNoOwnerCard() {
        show(false, mutableListOf(), mutableListOf())
        compose.onNodeWithText("Your report").assertDoesNotExist()
        compose.onNodeWithText("Edit report").assertDoesNotExist()
    }

    @Test fun editSendsTheCorrectedFieldsAndKeepsTheCoordinates() {
        val edits = mutableListOf<ReportDraft>()
        show(true, edits, mutableListOf())
        compose.onNodeWithText("Edit report").performScrollTo().performClick()
        compose.onNodeWithText("Description").performTextReplacement("Corrected: water is flooding the street.")
        compose.onNodeWithText("Save changes").performClick()
        assertEquals(1, edits.size)
        assertEquals("Corrected: water is flooding the street.", edits[0].description)
        assertEquals("Flooding", edits[0].category)
        assertEquals(13.78, edits[0].latitude!!, 0.0)
    }

    @Test fun editRejectsATooShortDescriptionLocally() {
        val edits = mutableListOf<ReportDraft>()
        show(true, edits, mutableListOf())
        compose.onNodeWithText("Edit report").performScrollTo().performClick()
        compose.onNodeWithText("Description").performTextReplacement("short")
        compose.onNodeWithText("Save changes").performClick()
        compose.onNodeWithText("Description must contain 10 to 2000 characters.").assertExists()
        assertEquals(0, edits.size)
    }

    @Test fun withdrawNeedsConfirmation() {
        val withdrawals = mutableListOf<Unit>()
        show(true, mutableListOf(), withdrawals)
        compose.onNodeWithText("Withdraw report").performScrollTo().performClick()
        compose.onNodeWithText("Keep report").performClick()
        assertEquals(0, withdrawals.size)
        compose.onNodeWithText("Withdraw report").performScrollTo().performClick()
        compose.onAllNodesWithText("Withdraw report").filterToOne(hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        assertEquals(1, withdrawals.size)
    }
}
