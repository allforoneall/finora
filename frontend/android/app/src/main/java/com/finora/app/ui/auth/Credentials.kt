package com.finora.app.ui.auth

const val PASSWORD_HINT = "At least 8 characters, with a letter and a number"

private val EMAIL = Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")
private val INDIAN_MOBILE = Regex("[6-9]\\d{9}")

/**
 * Mirrors the server's rules so most mistakes are caught before sending. The server also rejects
 * common passwords; its 400 message is shown for that.
 */
fun passwordProblem(password: String, username: String = "", email: String = ""): String? {
    val lower = password.lowercase()
    val user = username.trim().lowercase()
    val mail = email.trim().lowercase()
    return when {
        password.length < 8 -> "Password must be at least 8 characters."
        password.length > 128 -> "Password must be at most 128 characters."
        password.none { it.isLetter() } || password.none { it.isDigit() } -> "Password needs at least one letter and one number."
        user.length >= 3 && user in lower -> "Password must not contain your username."
        mail.isNotEmpty() && (mail in lower || mail.substringBefore('@').let { it.length >= 3 && it in lower }) ->
            "Password must not contain your email."
        else -> null
    }
}

fun isEmail(value: String): Boolean = EMAIL.matches(value.trim())

/** Keeps the 10 national digits of an Indian mobile, dropping a pasted +91, 91 or 0 prefix. */
fun nationalMobile(input: String): String {
    var digits = input.filter(Char::isDigit)
    if (digits.length > 10 && digits.startsWith("91")) digits = digits.drop(2)
    if (digits.length > 10 && digits.startsWith("0")) digits = digits.drop(1)
    if (digits.length == 11 && digits.startsWith("0")) digits = digits.drop(1)
    return digits.take(10)
}

fun isIndianMobile(digits: String): Boolean = INDIAN_MOBILE.matches(digits)

/** "+91 98765 43210" for "+919876543210". */
fun prettyPhone(e164: String): String {
    val national = e164.removePrefix("+91")
    return if (e164.startsWith("+91") && national.length == 10) "+91 ${national.take(5)} ${national.drop(5)}" else e164
}
