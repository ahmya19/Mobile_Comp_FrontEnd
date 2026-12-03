package com.example.pinpoint.data.model

data class ReportNotification(val id: String, val reportId: String, val message: String, val read: Boolean, val createdAt: String = "")

data class NotificationPage(val items: List<ReportNotification>, val next: ReportCursor?)
