package com.finora.app.data.api

import kotlinx.serialization.Serializable

@Serializable
data class ApiError(val message: String? = null, val code: String? = null)

// ---- Auth and account ----

@Serializable
data class RegisterRequest(
    val username: String,
    val password: String,
    val name: String,
    val email: String,
    /** Indian mobile; the backend accepts 9876543210, 09876543210 or +91 98765 43210. */
    val phone: String,
    val phoneCountry: String = "IN",
)

/** [username] may also be the account's email address. */
@Serializable
data class LoginRequest(val username: String, val password: String)

/** [identifier] is the username or email; [channel] is EMAIL or SMS. */
@Serializable
data class ForgotPasswordRequest(val identifier: String, val channel: String = "EMAIL")

@Serializable
data class ResetPasswordRequest(val identifier: String, val code: String, val newPassword: String)

@Serializable
data class ChangePasswordRequest(val currentPassword: String, val newPassword: String)

@Serializable
data class VerifyCodeRequest(val code: String)

@Serializable
data class MessageResponse(val message: String? = null)

@Serializable
data class TokenResponse(val token: String, val expiresAt: String? = null, val user: UserView)

@Serializable
data class UserView(
    val id: Long,
    val username: String,
    val email: String? = null,
    val name: String? = null,
    val createdAt: String? = null,
    val kyc: Kyc? = null,
    val emailVerified: Boolean = false,
    /** E.164, e.g. +919876543210. */
    val phone: String? = null,
    val phoneCountry: String? = null,
    val phoneVerified: Boolean = false,
)

@Serializable
data class Kyc(
    val dateOfBirth: String? = null,
    val phone: String? = null,
    val maskedPan: String? = null,
    val panCheck: String? = null,
    val aadhaarLast4: String? = null,
    val addressLine1: String? = null,
    val addressLine2: String? = null,
    val city: String? = null,
    val state: String? = null,
    val pincode: String? = null,
    val status: String? = null,
    val note: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class KycRequest(
    val name: String,
    val dateOfBirth: String,
    val phone: String,
    val pan: String,
    val aadhaarLast4: String? = null,
    val addressLine1: String,
    val addressLine2: String? = null,
    val city: String,
    val state: String,
    val pincode: String,
)

@Serializable
data class PincodeView(
    val pincode: String,
    val district: String,
    val state: String,
    val postOffices: List<String> = emptyList(),
)

// ---- Tax profile ----

@Serializable
data class Income(
    val salarySection17_1: Double = 0.0,
    val perquisites: Double = 0.0,
    val profitsInLieu: Double = 0.0,
    val salaryFromOtherEmployers: Double = 0.0,
    val basicPlusDa: Double = 0.0,
    val hraReceived: Double = 0.0,
    val rentPaid: Double = 0.0,
    val hraExemption: Double = 0.0,
    val ltaExemption: Double = 0.0,
    val otherExemptions: Double = 0.0,
    val professionalTax: Double = 0.0,
    val houseProperty: Double = 0.0,
    val housePropertyLetOut: Boolean = false,
    val otherIncome: Double = 0.0,
)

@Serializable
data class Deductions(
    val section80C: Double = 0.0,
    val section80CCC: Double = 0.0,
    val section80CCD1: Double = 0.0,
    val section80CCD1B: Double = 0.0,
    val section80CCD2: Double = 0.0,
    val section80CCH: Double = 0.0,
    val section80D: Double = 0.0,
    val section80E: Double = 0.0,
    val section80G: Double = 0.0,
    val section80TTA: Double = 0.0,
    val familyPension: Double = 0.0,
    val other: Double = 0.0,
    val selfSenior: Boolean = false,
    val parentsCovered: Boolean = false,
    val parentsSenior: Boolean = false,
)

@Serializable
data class TaxProfile(
    val year: String,
    val ageGroup: String = "BELOW_60",
    val resident: Boolean? = true,
    val metro: Boolean? = false,
    val selectedRegime: String? = null,
    val income: Income = Income(),
    val deductions: Deductions = Deductions(),
    val tds: Double = 0.0,
    val formDeclaredTax: Double? = null,
    /** Central or state government employer: 14% employer-NPS limit in both regimes. */
    val governmentEmployer: Boolean? = null,
    /** Own certified disability for section 80U: NONE, DISABLED (40%+) or SEVERE (80%+). */
    val disability: String = "NONE",
    val returnFacts: ReturnFacts = ReturnFacts(),
    val allowances: Allowances = Allowances(),
)

/** An allowance exempt up to what was actually spent on it. Yearly amounts. */
@Serializable
data class Spent(val received: Double = 0.0, val spent: Double = 0.0)

@Serializable
data class AreaAllowance(val kind: String, val amount: Double = 0.0, val months: Int? = null)

/** Salary allowances and perquisites received in the year, all part of gross salary. */
@Serializable
data class Allowances(
    val childrenEducation: Double = 0.0,
    val educationChildren: Int? = null,
    val hostel: Double = 0.0,
    val hostelChildren: Int? = null,
    val uniform: Spent = Spent(),
    val helper: Spent = Spent(),
    val academic: Spent = Spent(),
    val tourAndTransfer: Spent = Spent(),
    val dailyOnTour: Spent = Spent(),
    val conveyance: Spent = Spent(),
    val leaveTravel: Spent = Spent(),
    val disabledTransport: Double = 0.0,
    val transportSystem: Double = 0.0,
    val area: List<AreaAllowance> = emptyList(),
    val mealVouchers: Double = 0.0,
    val meals: Int? = null,
    val employerGifts: Double = 0.0,
)

@Serializable
data class AllowanceLine(
    val key: String,
    val label: String,
    val section: String? = null,
    val received: Double = 0.0,
    val exemptOld: Double = 0.0,
    val exemptNew: Double = 0.0,
    val note: String? = null,
)

@Serializable
data class RegimeTax(val regime: String, val taxWithout: Double = 0.0, val taxWith: Double = 0.0, val saving: Double = 0.0)

@Serializable
data class AllowanceReport(
    val year: String,
    val allowances: Allowances = Allowances(),
    val lines: List<AllowanceLine> = emptyList(),
    val received: Double = 0.0,
    val exemptOld: Double = 0.0,
    val exemptNew: Double = 0.0,
    val oldRegime: RegimeTax? = null,
    val newRegime: RegimeTax? = null,
    val recommendedRegime: String? = null,
    val taxPayable: Double = 0.0,
    val saving: Double = 0.0,
    val notes: List<String> = emptyList(),
)

/** Answers that decide the ITR form. Null means not answered yet. */
@Serializable
data class ReturnFacts(
    val companyDirector: Boolean? = null,
    val unlistedShares: Boolean? = null,
    val foreignAssetsOrIncome: Boolean? = null,
    val shortTermCapitalGains: Boolean? = null,
    val longTermGains112A: Double? = null,
    val otherCapitalGains: Boolean? = null,
    /** NONE, PRESUMPTIVE or REGULAR. */
    val businessIncome: String? = null,
    val houseProperties: Int? = null,
    val agriculturalIncome: Double? = null,
    val carriedForwardLosses: Boolean? = null,
    val esopTaxDeferred: Boolean? = null,
    val cashWithdrawalTds: Boolean? = null,
)

@Serializable
data class ItrSuggestion(
    val year: String,
    val form: String,
    val name: String = "",
    val summary: String = "",
    val why: List<String> = emptyList(),
    val notSimpler: List<String> = emptyList(),
    val unanswered: List<String> = emptyList(),
    val documents: List<String> = emptyList(),
)

@Serializable
data class ArrearsEntry(
    val year: String,
    val amount: Double,
    val taxableIncome: Double? = null,
    val regime: String? = null,
)

@Serializable
data class ArrearsRequest(val entries: List<ArrearsEntry>)

@Serializable
data class ArrearsEarlierYear(
    val year: String,
    val displayName: String = "",
    val arrears: Double = 0.0,
    val taxableIncome: Double = 0.0,
    val regime: String? = null,
    val taxWithout: Double = 0.0,
    val taxWith: Double = 0.0,
    val extraTax: Double = 0.0,
)

@Serializable
data class ArrearsRegimeRelief(
    val regime: String,
    val taxWithArrears: Double = 0.0,
    val taxWithoutArrears: Double = 0.0,
    val extraTaxThisYear: Double = 0.0,
    val extraTaxEarlierYears: Double = 0.0,
    val relief: Double = 0.0,
)

@Serializable
data class ArrearsResult(
    val year: String,
    val section: String = "89(1)",
    val arrears: Double = 0.0,
    val regimes: List<ArrearsRegimeRelief> = emptyList(),
    val earlierYears: List<ArrearsEarlierYear> = emptyList(),
    val notes: List<String> = emptyList(),
)

@Serializable
data class ProfileView(
    val year: String,
    val profile: TaxProfile,
    val source: String? = null,
    val maskedPan: String? = null,
    val employer: String? = null,
    val updatedAt: String? = null,
)

// ---- Tax results ----

@Serializable
data class TaxResult(
    val regime: String,
    val grossSalary: Double = 0.0,
    val exemptions: Double = 0.0,
    val standardDeduction: Double = 0.0,
    val grossTotalIncome: Double = 0.0,
    val chapterViaDeductions: Double = 0.0,
    val taxableIncome: Double = 0.0,
    val slabTax: Double = 0.0,
    val rebate: Double = 0.0,
    val surcharge: Double = 0.0,
    val cess: Double = 0.0,
    val totalTaxLiability: Double = 0.0,
    val tds: Double = 0.0,
    val balance: Double = 0.0,
    val notes: List<String> = emptyList(),
)

@Serializable
data class TaxComparison(
    val year: String,
    val oldRegime: TaxResult,
    val newRegime: TaxResult,
    val recommendedRegime: String,
    val selectedRegime: String? = null,
    val savingsByChoosingRecommended: Double = 0.0,
)

@Serializable
data class Recommendation(
    val id: String,
    val section: String? = null,
    val title: String,
    val detail: String? = null,
    val headroom: Double = 0.0,
    val taxSaved: Double = 0.0,
)

@Serializable
data class SectionSummary(
    val key: String,
    val section: String? = null,
    val title: String,
    val fromForm16: Double = 0.0,
    val fromInvoices: Double = 0.0,
    val limit: Double? = null,
    val counted: Double = 0.0,
    val headroom: Double? = null,
)

@Serializable
data class InvoiceOutcome(
    /** Null for a preview of a bill that is not saved yet. */
    val id: Long? = null,
    val category: String,
    val seller: String? = null,
    val amount: Double = 0.0,
    val counted: Boolean = false,
    val reason: String? = null,
    val section: String? = null,
    /** Regimes in which this kind of bill lowers tax; empty when it never does. */
    val regimes: List<String> = emptyList(),
    /** Rupee figures are null when the year has no Form 16 yet. */
    val deduction: Double? = null,
    val oldRegimeSaving: Double? = null,
    val newRegimeSaving: Double? = null,
    val taxSaving: Double? = null,
    val headline: String? = null,
    val details: List<String> = emptyList(),
)

@Serializable
data class SavingsReport(
    val year: String,
    val withoutInvoices: TaxComparison,
    val withInvoices: TaxComparison,
    val bestTaxWithoutInvoices: Double = 0.0,
    val bestTaxWithInvoices: Double = 0.0,
    val totalSaving: Double = 0.0,
    val recommendedRegime: String,
    val sections: List<SectionSummary> = emptyList(),
    val invoices: List<InvoiceOutcome> = emptyList(),
    val recommendations: List<Recommendation> = emptyList(),
    val notes: List<String> = emptyList(),
)

// ---- Invoices ----

@Serializable
data class InvoiceView(
    val id: Long,
    val year: String,
    val category: String,
    val seller: String? = null,
    val sellerGstin: String? = null,
    val invoiceNumber: String? = null,
    val invoiceDate: String? = null,
    val amount: Double = 0.0,
    val gstAmount: Double? = null,
    val paymentMode: String? = null,
    val declaredToEmployer: Boolean = false,
    val donationPercent: Int? = null,
    val donationCapped: Boolean = false,
    val note: String? = null,
    val createdAt: String? = null,
    val loanSanctionedOn: String? = null,
    val repairLoan: Boolean = false,
    val severeDisability: Boolean = false,
)

@Serializable
data class ExtractedInvoice(
    val category: String? = null,
    val amount: Double? = null,
    val gstAmount: Double? = null,
    val invoiceDate: String? = null,
)

@Serializable
data class InvoiceRequest(
    val category: String,
    val seller: String? = null,
    val sellerGstin: String? = null,
    val invoiceNumber: String? = null,
    val invoiceDate: String? = null,
    val amount: Double,
    val gstAmount: Double? = null,
    val paymentMode: String? = null,
    val declaredToEmployer: Boolean = false,
    val donationPercent: Int? = null,
    val donationCapped: Boolean? = null,
    val note: String? = null,
    val extracted: ExtractedInvoice? = null,
    /** Rent only: the home is in a 50% HRA city. */
    val rentMetro: Boolean? = null,
    /** Home-loan interest only: sanction date, yyyy-mm-dd. */
    val loanSanctionedOn: String? = null,
    /** Home-loan interest only: the loan is for repairs or renovation. */
    val repairLoan: Boolean? = null,
    /** Dependant-with-disability bills only: 80% or more. */
    val severeDisability: Boolean? = null,
)

@Serializable
data class Field<T>(val value: T? = null, val confidence: Double = 0.0)

@Serializable
data class InvoiceDraft(
    val seller: Field<String> = Field(),
    val sellerGstin: Field<String> = Field(),
    val gstinValid: Boolean = false,
    val invoiceNumber: Field<String> = Field(),
    val invoiceDate: Field<String> = Field(),
    val amount: Field<Double> = Field(),
    val gstAmount: Field<Double> = Field(),
    val category: Field<String> = Field(),
    val warnings: List<String> = emptyList(),
)

// ---- Form 16 ----

@Serializable
data class ConsistencyCheck(val name: String, val passed: Boolean)

@Serializable
data class ExtractedForm16(
    val employerName: Field<String> = Field(),
    val maskedPan: String? = null,
    val financialYear: Field<String> = Field(),
    val newRegime: Field<Boolean> = Field(),
    val salarySection17_1: Field<Double> = Field(),
    val grossTotalIncome: Field<Double> = Field(),
    val taxableIncome: Field<Double> = Field(),
    val taxPayable: Field<Double> = Field(),
    val tds: Field<Double> = Field(),
    val checks: List<ConsistencyCheck> = emptyList(),
    val warnings: List<String> = emptyList(),
    /** TRACES, AFCAO, GENERIC (read by its labels) or PART_A_ONLY. */
    val layout: String? = null,
    /** COMPLETE, or PARTIAL when [missing] is not empty or a check failed. */
    val readStatus: String? = null,
    val missing: List<String> = emptyList(),
)

@Serializable
data class Form16Upload(
    val extracted: ExtractedForm16,
    val saved: ProfileView,
    val storedForTraining: Boolean = false,
)

// ---- Opportunities ----

@Serializable
data class Opportunity(
    val id: String,
    val section: String? = null,
    val title: String,
    val detail: String? = null,
    val unusedLimit: Double? = null,
    val oldRegimeSaving: Double = 0.0,
    val bestTaxSaving: Double = 0.0,
    val makesOldRegimeCheaper: Boolean = false,
    val ifApplicable: Boolean = false,
    val invoiceCategory: String? = null,
    val documentsToUpload: List<String> = emptyList(),
    val regimes: List<String> = emptyList(),
)

@Serializable
data class Benefit(
    val id: String,
    val type: String? = null,
    val title: String,
    val section: String? = null,
    val regimes: List<String> = emptyList(),
    val limit: String? = null,
    val conditions: String? = null,
    val documents: String? = null,
    val source: String? = null,
)

@Serializable
data class OpportunityReport(
    val year: String,
    val currentBestTax: Double = 0.0,
    val recommendedRegime: String,
    val savingFromCommonDeductions: Double = 0.0,
    val opportunities: List<Opportunity> = emptyList(),
    val otherBenefits: List<Benefit> = emptyList(),
    val notes: List<String> = emptyList(),
)

// ---- Privacy ----

@Serializable
data class ConsentView(
    val purpose: String,
    val description: String? = null,
    val granted: Boolean = false,
    val policyVersion: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class ConsentChoice(val granted: Boolean)
