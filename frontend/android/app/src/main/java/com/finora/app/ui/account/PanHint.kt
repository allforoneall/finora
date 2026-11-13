package com.finora.app.ui.account

/** Instant feedback while typing a PAN. The backend repeats the blocking checks when KYC is saved. */
sealed interface PanHint {
    val text: String

    data class Info(override val text: String) : PanHint
    data class Good(override val text: String) : PanHint
    data class Warning(override val text: String) : PanHint
    data class Problem(override val text: String) : PanHint
}

private val PAN_FORMAT = Regex("[A-Z]{5}\\d{4}[A-Z]")

private val NON_INDIVIDUAL_HOLDERS = mapOf(
    'A' to "an association of persons",
    'B' to "a body of individuals",
    'C' to "a company",
    'F' to "a firm or LLP",
    'G' to "a government body",
    'H' to "a Hindu undivided family",
    'J' to "an artificial juridical person",
    'L' to "a local authority",
    'T' to "a trust",
)

fun panHint(pan: String, name: String, maskedPan: String?, panCheck: String?): PanHint {
    if (pan.isBlank()) {
        return if (maskedPan == null) {
            PanHint.Info("Stored encrypted; only the masked form is shown.")
        } else {
            val status = when (panCheck) {
                "VERIFIED" -> "verified with Income Tax records"
                "FORMAT_ONLY" -> "format checked"
                else -> "not verified yet"
            }
            PanHint.Info("Saved as $maskedPan, $status. Enter it again to update KYC.")
        }
    }
    if (pan.length < 10) return PanHint.Info("5 letters, 4 digits, then a letter")
    if (!PAN_FORMAT.matches(pan)) return PanHint.Problem("A PAN has 5 letters, 4 digits and a letter, like ABCPK1234F.")
    if (pan[3] != 'P') {
        val holder = NON_INDIVIDUAL_HOLDERS[pan[3]]
        return PanHint.Problem(
            if (holder == null) "This is not a valid PAN. Its 4th letter is P for a person."
            else "This PAN belongs to $holder. Enter your personal PAN; its 4th letter is P.",
        )
    }
    val initials = name.split(' ', '.').filter(String::isNotBlank).map { it.first().uppercaseChar() }
    if (initials.isNotEmpty() && pan[4] !in initials) {
        return PanHint.Warning("The 5th letter (${pan[4]}) is usually your surname's first letter. Check the PAN and name.")
    }
    return PanHint.Good("Looks right. It is checked again when you save.")
}
