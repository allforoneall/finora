package com.finora.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.finora.app.data.api.ApiError
import com.finora.app.data.api.AskAnswer
import com.finora.app.data.api.AskRequest
import com.finora.app.data.api.FundMatch
import com.finora.app.data.api.FundingReport
import com.finora.app.data.api.FundingRequest
import com.finora.app.data.api.InvestRequest
import com.finora.app.data.api.InvestmentPlan
import com.finora.app.data.api.Portfolio
import com.finora.app.data.api.PortfolioView
import com.finora.app.data.api.RefreshResult
import com.finora.app.data.api.CasImport
import com.finora.app.data.api.WithdrawRequest
import com.finora.app.data.api.WithdrawalPlan
import com.finora.app.data.api.AllowanceReport
import com.finora.app.data.api.Allowances
import com.finora.app.data.api.ArrearsRequest
import com.finora.app.data.api.ArrearsResult
import com.finora.app.data.api.ChangePasswordRequest
import com.finora.app.data.api.ConsentChoice
import com.finora.app.data.api.ForgotPasswordRequest
import com.finora.app.data.api.ResetPasswordRequest
import com.finora.app.data.api.VerifyCodeRequest
import com.finora.app.data.api.ConsentView
import com.finora.app.data.api.FinoraApi
import com.finora.app.data.api.Form16Upload
import com.finora.app.data.api.InvoiceDraft
import com.finora.app.data.api.InvoiceOutcome
import com.finora.app.data.api.InvoiceRequest
import com.finora.app.data.api.InvoiceView
import com.finora.app.data.api.ItrSuggestion
import com.finora.app.data.api.KycRequest
import com.finora.app.data.api.LoginRequest
import com.finora.app.data.api.OpportunityReport
import com.finora.app.data.api.PincodeView
import com.finora.app.data.api.ProfileView
import com.finora.app.data.api.RegisterRequest
import com.finora.app.data.api.ReturnFacts
import com.finora.app.data.api.SavingsReport
import com.finora.app.data.api.TaxProfile
import com.finora.app.data.api.UserView
import com.finora.app.data.session.SessionStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>
    /** [code] is the HTTP status; [reason] is the backend's machine-readable error code, if any. */
    data class Failed(
        val message: String,
        val code: Int? = null,
        val reason: String? = null,
        /** Seconds to wait before retrying, from the Retry-After header of a 429. */
        val retryAfter: Int? = null,
    ) : ApiResult<Nothing> {
        val notFound get() = code == 404
        val needsPdfPassword get() = reason == "PDF_PASSWORD"
        val rateLimited get() = code == 429 || reason == "RATE_LIMITED"
    }
}

@Singleton
class FinoraRepository @Inject constructor(
    private val api: FinoraApi,
    private val session: SessionStore,
    private val json: Json,
    @ApplicationContext private val context: Context,
) {

    suspend fun login(username: String, password: String): ApiResult<UserView> =
        call { api.login(LoginRequest(username.trim(), password)) }.onOk { session.signIn(it.token, it.user.name) }.map { it.user }

    suspend fun register(username: String, password: String, name: String, email: String, phone: String): ApiResult<UserView> =
        call { api.register(RegisterRequest(username.trim(), password, name.trim(), email.trim(), phone)) }
            .onOk { session.signIn(it.token, it.user.name) }
            .map { it.user }

    /** Returns the server's message; it is the same whether or not the account exists. */
    suspend fun forgotPassword(identifier: String): ApiResult<String> =
        call { api.forgotPassword(ForgotPasswordRequest(identifier.trim())) }
            .map { it.message ?: "If an account matches, a 6-digit code has been sent to its registered email." }

    suspend fun resetPassword(identifier: String, code: String, newPassword: String): ApiResult<Unit> =
        callEmpty { api.resetPassword(ResetPasswordRequest(identifier.trim(), code, newPassword)) }

    /** The old token stops working, so the new one replaces it before anything else is sent. */
    suspend fun changePassword(currentPassword: String, newPassword: String): ApiResult<UserView> =
        call { api.changePassword(ChangePasswordRequest(currentPassword, newPassword)) }
            .onOk { session.signIn(it.token, it.user.name) }
            .map { it.user }

    suspend fun sendEmailCode(): ApiResult<String> =
        call { api.sendEmailCode() }.map { it.message ?: "A 6-digit code has been sent to your email." }

    suspend fun confirmEmail(code: String): ApiResult<UserView> = call { api.confirmEmail(VerifyCodeRequest(code)) }

    suspend fun signOut() {
        cache.clear()
        session.signOut()
    }

    suspend fun me(): ApiResult<UserView> = call { api.me() }.onOk { session.setName(it.name) }

    suspend fun saveKyc(request: KycRequest): ApiResult<UserView> = call { api.saveKyc(request) }

    suspend fun pincode(pin: String): ApiResult<PincodeView> = call { api.pincode(pin) }

    suspend fun deleteAccount(): ApiResult<Unit> = callEmpty { api.deleteAccount() }.onOk { signOut() }

    suspend fun profile(year: String): ApiResult<ProfileView> = call { api.profile(year) }

    suspend fun saveProfile(year: String, profile: TaxProfile): ApiResult<ProfileView> =
        call { api.saveProfile(year, profile) }

    suspend fun uploadForm16(year: String, pdf: Uri, password: String?): ApiResult<Form16Upload> =
        call { api.uploadForm16(year, pdfPart(pdf), password?.trim()?.ifBlank { null }?.toRequestBody()) }

    suspend fun extractInvoice(pdf: Uri, password: String?): ApiResult<InvoiceDraft> =
        call { api.extractInvoice(pdfPart(pdf), password?.trim()?.ifBlank { null }?.toRequestBody()) }

    suspend fun invoices(year: String): ApiResult<List<InvoiceView>> = cachedCall("invoices/$year") { api.invoices(year) }

    /** The last answer for these, so a screen can show it at once while it refreshes. */
    fun cachedInvoices(year: String): ApiResult<List<InvoiceView>>? = peek("invoices/$year")
    fun cachedSavings(year: String): ApiResult<SavingsReport>? = peek("savings/$year")
    fun cachedOpportunities(year: String): ApiResult<OpportunityReport>? = peek("opportunities/$year")

    suspend fun addInvoice(year: String, request: InvoiceRequest): ApiResult<InvoiceView> =
        call { api.addInvoice(year, request) }

    suspend fun previewInvoice(year: String, request: InvoiceRequest): ApiResult<InvoiceOutcome> =
        call { api.previewInvoice(year, request) }

    /** Saves changes to a bill; a different [toYear] moves it to that tax year. */
    suspend fun updateInvoice(year: String, id: Long, request: InvoiceRequest, toYear: String): ApiResult<InvoiceView> =
        call { api.updateInvoice(year, id, toYear.takeIf { it != year }, request) }

    suspend fun deleteInvoice(year: String, id: Long): ApiResult<Unit> = callEmpty { api.deleteInvoice(year, id) }

    suspend fun savings(year: String): ApiResult<SavingsReport> = cachedCall("savings/$year") { api.savings(year) }

    suspend fun opportunities(year: String): ApiResult<OpportunityReport> =
        cachedCall("opportunities/$year") { api.opportunities(year) }

    suspend fun itrForm(year: String): ApiResult<ItrSuggestion> = call { api.itrForm(year) }

    suspend fun saveReturnFacts(year: String, facts: ReturnFacts): ApiResult<ItrSuggestion> =
        call { api.saveReturnFacts(year, facts) }

    suspend fun allowances(year: String): ApiResult<AllowanceReport> = call { api.allowances(year) }

    suspend fun saveAllowances(year: String, allowances: Allowances): ApiResult<AllowanceReport> =
        call { api.saveAllowances(year, allowances) }

    suspend fun arrearsRelief(year: String, request: ArrearsRequest): ApiResult<ArrearsResult> =
        call { api.arrearsRelief(year, request) }

    suspend fun consents(): ApiResult<List<ConsentView>> = call { api.consents() }

    suspend fun setConsent(purpose: String, granted: Boolean): ApiResult<ConsentView> =
        call { api.setConsent(purpose, ConsentChoice(granted)) }

    suspend fun portfolio(): ApiResult<PortfolioView> = cachedCall("portfolio") { api.portfolio() }

    fun cachedPortfolio(): ApiResult<PortfolioView>? = peek("portfolio")

    suspend fun savePortfolio(portfolio: Portfolio): ApiResult<PortfolioView> =
        call { api.savePortfolio(portfolio) }.onOk { cache[cacheKey("portfolio")] = ApiResult.Ok(it) }

    suspend fun refreshPrices(): ApiResult<RefreshResult> =
        call { api.refreshPrices() }.onOk { cache[cacheKey("portfolio")] = ApiResult.Ok(it.portfolio) }

    suspend fun importCas(pdf: Uri, password: String?): ApiResult<CasImport> =
        call { api.importCas(pdfPart(pdf), password?.trim()?.ifBlank { null }?.toRequestBody()) }

    suspend fun searchFunds(query: String): ApiResult<List<FundMatch>> = call { api.searchFunds(query.trim()) }

    suspend fun planWithdrawal(amount: Double): ApiResult<WithdrawalPlan> = call { api.planWithdrawal(WithdrawRequest(amount)) }

    suspend fun planFunding(request: FundingRequest): ApiResult<FundingReport> = call { api.planFunding(request) }

    suspend fun planInvestment(request: InvestRequest): ApiResult<InvestmentPlan> = call { api.planInvestment(request) }

    suspend fun ask(question: String): ApiResult<AskAnswer> = call { api.ask(AskRequest(question.trim())) }

    suspend fun fileName(uri: Uri): String = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: "document.pdf"
    }

    private suspend fun pdfPart(uri: Uri): MultipartBody.Part = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IOException("The file could not be opened.")
        MultipartBody.Part.createFormData("file", fileName(uri), bytes.toRequestBody("application/pdf".toMediaType()))
    }

    /** Keyed by session token, so a different sign-in never sees another account's answers. */
    private val cache = ConcurrentHashMap<String, ApiResult<*>>()

    private fun cacheKey(key: String) = "${session.token.value}|$key"

    @Suppress("UNCHECKED_CAST")
    private fun <T> peek(key: String): ApiResult<T>? = cache[cacheKey(key)] as ApiResult<T>?

    /** Keeps successes and 404s (no data yet); other failures leave the last good answer in place. */
    private suspend fun <T> cachedCall(key: String, block: suspend () -> T): ApiResult<T> {
        val fullKey = cacheKey(key)
        val result = call(block)
        if (result is ApiResult.Ok || (result as ApiResult.Failed).notFound) cache[fullKey] = result
        return result
    }

    private suspend fun <T> call(block: suspend () -> T): ApiResult<T> = try {
        ApiResult.Ok(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (http: HttpException) {
        failure(http.code(), http.response()?.errorBody()?.string(), http.response()?.headers()?.get("Retry-After"))
    } catch (io: IOException) {
        ApiResult.Failed(io.message?.takeIf { it.startsWith("The file") } ?: OFFLINE)
    } catch (other: Exception) {
        ApiResult.Failed(other.message ?: "Something went wrong.")
    }

    private suspend fun callEmpty(block: suspend () -> Response<Unit>): ApiResult<Unit> =
        when (val result = call(block)) {
            is ApiResult.Failed -> result
            is ApiResult.Ok -> if (result.value.isSuccessful) {
                ApiResult.Ok(Unit)
            } else {
                failure(result.value.code(), result.value.errorBody()?.string(), result.value.headers()["Retry-After"])
            }
        }

    private fun failure(code: Int, body: String?, retryAfterHeader: String? = null): ApiResult.Failed {
        val error = body?.let { runCatching { json.decodeFromString<ApiError>(it) }.getOrNull() }
        val retryAfter = retryAfterHeader?.trim()?.toIntOrNull()?.takeIf { code == 429 && it > 0 }
        var message = error?.message ?: messageOf(code)
        val mentionsWait = message.any(Char::isDigit) || Regex("second|minute|hour", RegexOption.IGNORE_CASE).containsMatchIn(message)
        if (retryAfter != null && !mentionsWait) message += " You can try again in ${waitText(retryAfter)}."
        return ApiResult.Failed(message, code, error?.code, retryAfter)
    }

    private fun waitText(seconds: Int): String = when {
        seconds < 60 -> "$seconds seconds"
        seconds < 120 -> "about a minute"
        else -> "about ${(seconds + 59) / 60} minutes"
    }

    private fun messageOf(code: Int): String {
        return when (code) {
            401 -> "Your session has ended. Please sign in again."
            403 -> "You are not allowed to do that."
            404 -> "Not found."
            413 -> "The file is too large (15 MB at most)."
            429 -> "Too many attempts."
            503 -> "The server is busy. Try again shortly."
            else -> "Request failed ($code)."
        }
    }

    private companion object {
        const val OFFLINE = "Can't reach the Finora server. Check your connection and that the backend is running."
    }
}

inline fun <T, R> ApiResult<T>.map(transform: (T) -> R): ApiResult<R> = when (this) {
    is ApiResult.Ok -> ApiResult.Ok(transform(value))
    is ApiResult.Failed -> this
}

suspend inline fun <T> ApiResult<T>.onOk(crossinline action: suspend (T) -> Unit): ApiResult<T> {
    if (this is ApiResult.Ok) action(value)
    return this
}
