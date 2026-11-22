package com.finora.app.data.api

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface FinoraApi {

    @POST("api/v1/auth/register")
    suspend fun register(@Body body: RegisterRequest): TokenResponse

    @POST("api/v1/auth/login")
    suspend fun login(@Body body: LoginRequest): TokenResponse

    /** Always 202, whether or not an account matches. */
    @POST("api/v1/auth/password/forgot")
    suspend fun forgotPassword(@Body body: ForgotPasswordRequest): MessageResponse

    @POST("api/v1/auth/password/reset")
    suspend fun resetPassword(@Body body: ResetPasswordRequest): Response<Unit>

    /** Revokes every earlier token, including the one sending this request. */
    @PUT("api/v1/me/password")
    suspend fun changePassword(@Body body: ChangePasswordRequest): TokenResponse

    @POST("api/v1/me/verification/email")
    suspend fun sendEmailCode(): MessageResponse

    @POST("api/v1/me/verification/email/confirm")
    suspend fun confirmEmail(@Body body: VerifyCodeRequest): UserView

    @GET("api/v1/pincodes/{pin}")
    suspend fun pincode(@Path("pin") pin: String): PincodeView

    @GET("api/v1/me")
    suspend fun me(): UserView

    @PUT("api/v1/me/kyc")
    suspend fun saveKyc(@Body body: KycRequest): UserView

    @DELETE("api/v1/me")
    suspend fun deleteAccount(): Response<Unit>

    @GET("api/v1/me/years/{year}/profile")
    suspend fun profile(@Path("year") year: String): ProfileView

    @PUT("api/v1/me/years/{year}/profile")
    suspend fun saveProfile(@Path("year") year: String, @Body body: TaxProfile): ProfileView

    @Multipart
    @POST("api/v1/me/years/{year}/form16")
    suspend fun uploadForm16(
        @Path("year") year: String,
        @Part file: MultipartBody.Part,
        @Part("password") password: RequestBody?,
    ): Form16Upload

    @Multipart
    @POST("api/v1/me/invoices/extract")
    suspend fun extractInvoice(
        @Part file: MultipartBody.Part,
        @Part("password") password: RequestBody?,
    ): InvoiceDraft

    @GET("api/v1/me/years/{year}/invoices")
    suspend fun invoices(@Path("year") year: String): List<InvoiceView>

    @POST("api/v1/me/years/{year}/invoices")
    suspend fun addInvoice(@Path("year") year: String, @Body body: InvoiceRequest): InvoiceView

    @POST("api/v1/me/years/{year}/invoices/preview")
    suspend fun previewInvoice(@Path("year") year: String, @Body body: InvoiceRequest): InvoiceOutcome

    @PUT("api/v1/me/years/{year}/invoices/{id}")
    suspend fun updateInvoice(
        @Path("year") year: String,
        @Path("id") id: Long,
        @Query("moveTo") moveTo: String?,
        @Body body: InvoiceRequest,
    ): InvoiceView

    @DELETE("api/v1/me/years/{year}/invoices/{id}")
    suspend fun deleteInvoice(@Path("year") year: String, @Path("id") id: Long): Response<Unit>

    @GET("api/v1/me/years/{year}/savings")
    suspend fun savings(@Path("year") year: String): SavingsReport

    @GET("api/v1/me/years/{year}/opportunities")
    suspend fun opportunities(@Path("year") year: String): OpportunityReport

    @GET("api/v1/me/years/{year}/itr-form")
    suspend fun itrForm(@Path("year") year: String): ItrSuggestion

    @PUT("api/v1/me/years/{year}/return-facts")
    suspend fun saveReturnFacts(@Path("year") year: String, @Body body: ReturnFacts): ItrSuggestion

    @GET("api/v1/me/years/{year}/allowances")
    suspend fun allowances(@Path("year") year: String): AllowanceReport

    @PUT("api/v1/me/years/{year}/allowances")
    suspend fun saveAllowances(@Path("year") year: String, @Body body: Allowances): AllowanceReport

    @POST("api/v1/me/years/{year}/arrears-relief")
    suspend fun arrearsRelief(@Path("year") year: String, @Body body: ArrearsRequest): ArrearsResult

    @GET("api/v1/me/consents")
    suspend fun consents(): List<ConsentView>

    @PUT("api/v1/me/consents/{purpose}")
    suspend fun setConsent(@Path("purpose") purpose: String, @Body body: ConsentChoice): ConsentView

    @GET("api/v1/me/portfolio")
    suspend fun portfolio(): PortfolioView

    @PUT("api/v1/me/portfolio")
    suspend fun savePortfolio(@Body body: Portfolio): PortfolioView

    /** Updates mutual fund prices from AMFI's daily NAV file for holdings with a scheme code. */
    @POST("api/v1/me/portfolio/refresh-prices")
    suspend fun refreshPrices(): RefreshResult

    @Multipart
    @POST("api/v1/me/portfolio/import/cas")
    suspend fun importCas(
        @Part file: MultipartBody.Part,
        @Part("password") password: RequestBody?,
    ): CasImport

    @GET("api/v1/me/planner/funds")
    suspend fun searchFunds(@Query("q") query: String): List<FundMatch>

    @POST("api/v1/me/planner/withdraw")
    suspend fun planWithdrawal(@Body body: WithdrawRequest): WithdrawalPlan

    @POST("api/v1/me/planner/fund")
    suspend fun planFunding(@Body body: FundingRequest): FundingReport

    @POST("api/v1/me/planner/invest")
    suspend fun planInvestment(@Body body: InvestRequest): InvestmentPlan

    @POST("api/v1/me/planner/ask")
    suspend fun ask(@Body body: AskRequest): AskAnswer
}
