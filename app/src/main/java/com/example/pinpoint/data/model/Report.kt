package com.example.pinpoint.data.model

data class Report(
    val id: String = "",
    val ownerId: String = "",
    val category: String = "",
    val description: String = "",
    val location: String = "",
    val barangay: String = "",
    val status: String = "Pending",
    val priority: String = "Low",
    val createdAt: String = "",
    val photoPath: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val pendingSync: Boolean = false,
    val voteCount: Int = 0,
    val originalPath: String? = null,
    val originalUploadStatus: String? = null,
    val city: String = DEFAULT_CITY
) {
    val title: String get() = description.lineSequence().firstOrNull().orEmpty().take(80)

    /** Mirrors the server rule (private.report_is_untouched): Pending, no votes, no official priority (priority stays Low). */
    fun canBeChangedBy(userId: String?): Boolean =
        userId != null && ownerId == userId && !pendingSync && status == "Pending" && voteCount == 0 && priority == "Low"
}

data class ReportDraft(
    val category: String,
    val description: String,
    val location: String,
    val barangay: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    /** Null in older drafts; those belong to Batangas City. */
    val city: String? = null
) {
    val resolvedCity: String get() = city?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_CITY
    fun validate() {
        require(resolvedCity in BATANGAS_CITIES) { "Choose a city or municipality in Batangas." }
        require(category in CATEGORIES) { "Select a valid category." }
        require(description.trim().length in 10..2000) { "Description must contain 10 to 2000 characters." }
        require(location.trim().length in 3..200) { "Location must contain 3 to 200 characters." }
        require(barangay.trim().length in 2..100) { "Barangay must contain 2 to 100 characters." }
        require((latitude == null) == (longitude == null)) { "Enter both latitude and longitude, or leave both blank." }
        require(latitude == null || (latitude.isFinite() && latitude in -90.0..90.0)) { "Latitude must be between -90 and 90." }
        require(longitude == null || (longitude.isFinite() && longitude in -180.0..180.0)) { "Longitude must be between -180 and 180." }
    }
}

val CATEGORIES = listOf("Road Damage", "Streetlight", "Flooding", "Garbage", "Water Interruption", "Other")

/** Status moves the server accepts (update_report_status); the menu offers only these plus the current status. */
fun allowedStatuses(current: String): List<String> = listOf(current) + when (current) {
    "Pending" -> listOf("Under Review", "Rejected")
    "Under Review" -> listOf("In Progress", "Resolved", "Rejected")
    "In Progress" -> listOf("Under Review", "Resolved")
    "Resolved", "Rejected" -> listOf("Under Review")
    else -> emptyList()
}

data class StatusChange(val status: String,val previousStatus: String,val createdAt: String)
