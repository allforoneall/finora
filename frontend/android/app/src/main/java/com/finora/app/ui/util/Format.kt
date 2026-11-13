package com.finora.app.ui.util

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Elderly
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.ElectricCar
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.House
import androidx.compose.material.icons.outlined.HowToVote
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.ui.graphics.vector.ImageVector
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

private const val RUPEE = "\u20B9"
private val DIGIT = Regex("\\d")

/** Keeps the shape of the amount but not its value: ₹36,570 becomes ₹xx,xxx. */
private fun mask(formatted: String, hidden: Boolean) = if (hidden) formatted.replace(DIGIT, "x") else formatted

/** Indian digit grouping: 12,34,567. */
fun rupees(amount: Double?, hidden: Boolean = false): String = mask(rupeesExact(amount), hidden)

private fun rupeesExact(amount: Double?): String {
    val value = (amount ?: 0.0).roundToLong()
    val digits = abs(value).toString()
    val grouped = if (digits.length <= 3) {
        digits
    } else {
        val head = digits.dropLast(3)
        head.reversed().chunked(2).joinToString(",").reversed() + "," + digits.takeLast(3)
    }
    return (if (value < 0) "-$RUPEE" else RUPEE) + grouped
}

/** Short form for chart labels: ₹1.2L, ₹45K. */
fun rupeesShort(amount: Double, hidden: Boolean = false): String = mask(
    when {
        amount >= 1_00_00_000 -> "$RUPEE%.1fCr".format(Locale.ENGLISH, amount / 1_00_00_000)
        amount >= 1_00_000 -> "$RUPEE%.1fL".format(Locale.ENGLISH, amount / 1_00_000)
        amount >= 1_000 -> "$RUPEE%.0fK".format(Locale.ENGLISH, amount / 1_000)
        else -> "$RUPEE%.0f".format(Locale.ENGLISH, amount)
    },
    hidden,
)

private val dayFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

fun prettyDate(iso: String?): String =
    iso?.let { runCatching { LocalDate.parse(it.take(10)).format(dayFormat) }.getOrNull() } ?: "No date"

fun greeting(now: LocalTime = LocalTime.now()): String = when (now.hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
}

fun regimeLabel(regime: String?): String = when (regime) {
    "OLD" -> "Old regime"
    "NEW" -> "New regime"
    else -> "–"
}

object Categories {
    val ALL = listOf(
        "HEALTH_INSURANCE_SELF", "HEALTH_INSURANCE_PARENTS", "PREVENTIVE_CHECKUP", "SENIOR_MEDICAL_SELF",
        "SENIOR_MEDICAL_PARENTS", "MEDICAL_TREATMENT", "DISABLED_DEPENDENT", "LIFE_INSURANCE",
        "INVESTMENT_80C", "TUITION_FEES", "HOME_LOAN_PRINCIPAL", "HOME_LOAN_INTEREST", "NPS",
        "EDUCATION_LOAN_INTEREST", "EV_LOAN_INTEREST", "RENT", "DONATION", "RESEARCH_DONATION", "POLITICAL_DONATION",
        "SAVINGS_INTEREST", "DEPOSIT_INTEREST", "UTILITY", "PHONE_INTERNET", "OTHER",
    )

    fun interest(category: String?): Boolean = category == "SAVINGS_INTEREST" || category == "DEPOSIT_INTEREST"

    fun label(category: String?): String = when (category) {
        "LIFE_INSURANCE" -> "Life insurance"
        "TUITION_FEES" -> "Tuition fees"
        "INVESTMENT_80C" -> "PPF, ELSS or tax-saver FD"
        "HOME_LOAN_PRINCIPAL" -> "Home-loan principal"
        "HEALTH_INSURANCE_SELF" -> "Health insurance (family)"
        "HEALTH_INSURANCE_PARENTS" -> "Health insurance (parents)"
        "PREVENTIVE_CHECKUP" -> "Preventive check-up"
        "MEDICAL_TREATMENT" -> "Treatment of a serious illness"
        "SENIOR_MEDICAL_SELF" -> "Medical bills, senior citizen (no insurance)"
        "SENIOR_MEDICAL_PARENTS" -> "Medical bills, senior parents (no insurance)"
        "DISABLED_DEPENDENT" -> "Care of a dependant with a disability"
        "RESEARCH_DONATION" -> "Donation for research or rural development"
        "SAVINGS_INTEREST" -> "Savings-account interest"
        "DEPOSIT_INTEREST" -> "FD or RD interest"
        "NPS" -> "NPS contribution"
        "EDUCATION_LOAN_INTEREST" -> "Education-loan interest"
        "HOME_LOAN_INTEREST" -> "Home-loan interest"
        "EV_LOAN_INTEREST" -> "Electric-vehicle loan interest"
        "RENT" -> "Rent"
        "DONATION" -> "Donation"
        "POLITICAL_DONATION" -> "Political party contribution"
        "UTILITY" -> "Electricity, water or gas"
        "PHONE_INTERNET" -> "Phone or internet"
        "OTHER" -> "Other purchase"
        else -> category ?: "Bill"
    }

    fun icon(category: String?): ImageVector = when (category) {
        "LIFE_INSURANCE" -> Icons.Outlined.Shield
        "TUITION_FEES", "EDUCATION_LOAN_INTEREST" -> Icons.Outlined.School
        "INVESTMENT_80C" -> Icons.AutoMirrored.Outlined.TrendingUp
        "HOME_LOAN_PRINCIPAL", "HOME_LOAN_INTEREST" -> Icons.Outlined.House
        "HEALTH_INSURANCE_SELF", "HEALTH_INSURANCE_PARENTS" -> Icons.Outlined.HealthAndSafety
        "PREVENTIVE_CHECKUP" -> Icons.Outlined.MedicalServices
        "MEDICAL_TREATMENT" -> Icons.Outlined.LocalHospital
        "SENIOR_MEDICAL_SELF", "SENIOR_MEDICAL_PARENTS" -> Icons.Outlined.Elderly
        "DISABLED_DEPENDENT" -> Icons.Outlined.Accessibility
        "RESEARCH_DONATION" -> Icons.Outlined.Science
        "SAVINGS_INTEREST", "DEPOSIT_INTEREST" -> Icons.Outlined.AccountBalance
        "NPS" -> Icons.Outlined.Savings
        "EV_LOAN_INTEREST" -> Icons.Outlined.ElectricCar
        "RENT" -> Icons.Outlined.Home
        "DONATION" -> Icons.Outlined.VolunteerActivism
        "POLITICAL_DONATION" -> Icons.Outlined.HowToVote
        "UTILITY" -> Icons.Outlined.Bolt
        "PHONE_INTERNET" -> Icons.Outlined.Wifi
        "OTHER" -> Icons.Outlined.Receipt
        else -> Icons.Outlined.Favorite
    }
}

/** Cities where HRA can be up to 50% of basic pay. Rule 279 of the 2026 rules added four cities. */
fun hraMetroCities(year: String): List<String> {
    val base = listOf("Delhi", "Mumbai", "Kolkata", "Chennai")
    val start = year.filter(Char::isDigit).take(4).toIntOrNull() ?: 0
    return if (start >= 2026) base + listOf("Bengaluru", "Hyderabad", "Pune", "Ahmedabad") else base
}

fun hraMetroText(year: String): String {
    val cities = hraMetroCities(year)
    return cities.dropLast(1).joinToString(", ") + " or " + cities.last()
}

