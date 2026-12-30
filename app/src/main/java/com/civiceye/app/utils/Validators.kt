package com.civiceye.app.utils

import android.util.Patterns

/**
 * Centralized input validation rules shared by Auth and Profile ViewModels.
 * Returning null means the input is valid; returning a non-null string gives the field error message.
 */
object Validators {

    private val INDIAN_MOBILE_REGEX = Regex("^[6-9]\\d{9}$")
    private val HAS_LETTER_REGEX = Regex("[A-Za-z]")
    private val HAS_DIGIT_REGEX = Regex("\\d")
    private val RESET_CODE_REGEX = Regex("^\\d{6}$")

    fun validateFullName(name: String): String? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> "Full name is required."
            trimmed.length < 2 -> "Enter at least 2 characters."
            trimmed.length > 80 -> "Name is too long (max 80 characters)."
            else -> null
        }
    }

    fun validateEmail(email: String): String? {
        val trimmed = email.trim()
        return when {
            trimmed.isEmpty() -> "Email address is required."
            !Patterns.EMAIL_ADDRESS.matcher(trimmed).matches() ->
                "Enter a valid email address (e.g. name@example.com)."
            else -> null
        }
    }

    /** Validates a 10-digit Indian mobile number starting with 6, 7, 8, or 9. */
    fun validateIndianMobile(mobile: String): String? {
        val digits = mobile.trim()
        return when {
            digits.isEmpty() -> "Mobile number is required."
            !INDIAN_MOBILE_REGEX.matches(digits) ->
                "Enter a valid 10-digit Indian mobile number (starts with 6–9)."
            else -> null
        }
    }

    /** Accepts either a valid email address or a valid 10-digit Indian mobile number. */
    fun validateIdentifier(identifier: String): String? {
        val trimmed = identifier.trim()
        if (trimmed.isEmpty()) return "Enter your email or 10-digit mobile number."
        val isDigitsOnly = trimmed.all { it.isDigit() }
        return if (isDigitsOnly) {
            validateIndianMobile(trimmed)
        } else {
            validateEmail(trimmed)
        }
    }

    fun validateDistrict(district: String): String? {
        val trimmed = district.trim()
        return when {
            trimmed.isEmpty() -> "District is required."
            trimmed.length < 2 -> "Enter a valid district name."
            else -> null
        }
    }

    /** Enforces minimum 8 characters with at least one letter and one number. */
    fun validatePassword(password: String): String? {
        return when {
            password.isEmpty() -> "Password is required."
            password.length < 8 -> "Password must be at least 8 characters."
            !HAS_LETTER_REGEX.containsMatchIn(password) ->
                "Password must include at least one letter."
            !HAS_DIGIT_REGEX.containsMatchIn(password) ->
                "Password must include at least one number."
            else -> null
        }
    }

    fun validateConfirmPassword(password: String, confirmPassword: String): String? {
        return when {
            confirmPassword.isEmpty() -> "Please confirm your password."
            password != confirmPassword -> "Passwords do not match."
            else -> null
        }
    }

    fun validateResetCode(code: String): String? {
        val trimmed = code.trim()
        return when {
            trimmed.isEmpty() -> "Reset code is required."
            !RESET_CODE_REGEX.matches(trimmed) -> "Enter the 6-digit reset code."
            else -> null
        }
    }

    fun validateCurrentPassword(password: String): String? {
        return if (password.isEmpty()) "Enter your current password." else null
    }
}
