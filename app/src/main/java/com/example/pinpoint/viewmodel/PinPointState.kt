package com.example.pinpoint.viewmodel

import androidx.compose.ui.graphics.ImageBitmap
import com.example.pinpoint.data.local.QueuedReport
import com.example.pinpoint.data.local.SavedFormDraft
import com.example.pinpoint.data.model.Citizen
import com.example.pinpoint.data.model.Report
import com.example.pinpoint.data.model.ReportFilter
import com.example.pinpoint.data.model.ReportNotification
import com.example.pinpoint.data.model.StatusChange
import com.example.pinpoint.data.remote.PendingEmailConfirmation
import com.example.pinpoint.data.repository.ReportFeedState

data class PinPointState(
    val configured: Boolean = false,
    val user: Citizen? = null,
    val confirmation: PendingEmailConfirmation? = null,
    val busy: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val reports: List<Report> = emptyList(),
    val community: List<Report> = emptyList(),
    val notifications: List<ReportNotification> = emptyList(),
    val notificationsHasMore: Boolean = false,
    val notificationsLoadingMore: Boolean = false,
    val selectedReport: Report? = null,
    val detailLoading: Boolean = false,
    val detailError: String? = null,
    val photo: ImageBitmap? = null,
    val statusHistory: List<StatusChange> = emptyList(),
    val submittedReportId: String? = null,
    val submissionPending: Boolean = false,
    val hasVoted: Boolean = false,
    val mineFeed: ReportFeedState = ReportFeedState(ReportFilter(mine=true)),
    val communityFeed: ReportFeedState = ReportFeedState(ReportFilter()),
    val pendingUploads: Int = 0,
    val queuedReports: List<QueuedReport> = emptyList(),
    val savedDraft: SavedFormDraft? = null
)
