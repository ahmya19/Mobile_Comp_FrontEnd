package com.example.pinpoint.data.model

data class ReportFilter(val mine: Boolean=false,val barangay: String?=null,val category: String?=null,
    val status: String?=null,val after: String?=null,val before: String?=null,val city: String?=null)

data class ReportCursor(val createdAt: String,val id: String)

data class ReportPage(val reports: List<Report>,val next: ReportCursor?)
