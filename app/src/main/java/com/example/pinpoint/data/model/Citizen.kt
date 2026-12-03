package com.example.pinpoint.data.model

data class Citizen(val id: String, val email: String, val displayName: String, val official: Boolean = false,val barangay: String?=null,
    val contactNumber: String?=null, val homeLocation: String?=null, val city: String?=null) {
    /** Where this person works or reports: an official's barangay and city, otherwise the whole province. */
    val areaLabel: String get() = when {
        official && !barangay.isNullOrBlank() -> "$barangay, ${city ?: DEFAULT_CITY}"
        official -> city ?: DEFAULT_CITY
        else -> PROVINCE
    }

    /** Mirrors the server rule: same city, and the same barangay unless the official covers the whole city (no barangay). */
    fun canManage(report: Report?): Boolean {
        if (!official || report == null) return false
        if (!(city ?: DEFAULT_CITY).trim().equals(report.city.trim(), ignoreCase = true)) return false
        return barangay.isNullOrBlank() || barangay.trim().equals(report.barangay.trim(), ignoreCase = true)
    }
}

/** Profile fields typed by the citizen. Blank means "not set"; anything else is validated the same way the database CHECKs it. */
object ProfileInput {
    /** Accepts "0917 123 4567", "+63 917-123-4567", "(043) 123 4567"; returns digits with an optional leading +, or null if blank. */
    fun contact(raw: String): String? {
        val cleaned = raw.trim().replace(Regex("""[\s\-().]"""), "")
        if (cleaned.isEmpty()) return null
        require(cleaned.matches(Regex("""\+?[0-9]{7,15}"""))) { "Enter a valid contact number (7 to 15 digits, for example 0917 123 4567)." }
        return cleaned
    }
    fun location(raw: String): String? {
        val trimmed = raw.trim().replace(Regex("""\s+"""), " ")
        if (trimmed.isEmpty()) return null
        require(trimmed.length in 2..120) { "Location must contain 2 to 120 characters." }
        return trimmed
    }
}
