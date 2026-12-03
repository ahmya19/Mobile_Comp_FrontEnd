package com.example.pinpoint.util

/** Rates password strength for the sign-up screen. */
object PasswordPolicy {
    data class Strength(
        val minLength: Boolean,
        val hasUpperAndLower: Boolean,
        val hasDigit: Boolean,
        val hasSymbol: Boolean
    ) {
        val score: Int get() = listOf(minLength, hasUpperAndLower, hasDigit, hasSymbol).count { it }
        val label: String get() = when (score) {
            0, 1 -> "Weak password"
            2 -> "Fair password"
            3 -> "Good password"
            else -> "Strong password"
        }
    }

    fun evaluate(password: String): Strength = Strength(
        minLength = password.length >= 8,
        hasUpperAndLower = password.any { it.isUpperCase() } && password.any { it.isLowerCase() },
        hasDigit = password.any { it.isDigit() },
        hasSymbol = password.any { !it.isLetterOrDigit() }
    )
}
