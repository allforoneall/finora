package com.mark1.tax.account;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AccountFlowTest {

    static final String PROFILE = """
            {
              "resident": true,
              "metro": true,
              "income": { "salarySection17_1": 1200000 }
            }
            """;

    static final String KYC = """
            {
              "name": "Ravi Kumar",
              "dateOfBirth": "1990-05-20",
              "phone": "9876543210",
              "pan": "abcpk1234f",
              "aadhaarLast4": "4321",
              "addressLine1": "12 MG Road",
              "city": "Bengaluru",
              "state": "Karnataka",
              "pincode": "560001"
            }
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private AppUserRepository users;

    @Test
    void registerLoginAndRejectBadCredentials() throws Exception {
        String username = unique();
        register(username);

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body(username.toUpperCase(), "Tax-Saver-2024", "Again")))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(login(username, "wrong-password")))
                .andExpect(status().isUnauthorized());

        String token = token(mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(login(username.toUpperCase(), "Tax-Saver-2024")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.kyc.status").value("PENDING"));
    }

    @Test
    void badRegistrationsAndMissingTokensAreRejected() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body(unique(), "short", "Name")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body("has space", "Tax-Saver-2024", "Name")))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer not-a-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void kycIsStoredWithTheUserAndPanIsEncrypted() throws Exception {
        String username = unique();
        String token = register(username);

        mvc.perform(put("/api/v1/me/kyc").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(KYC))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ravi Kumar"))
                .andExpect(jsonPath("$.kyc.maskedPan").value("ABCPK****F"))
                .andExpect(jsonPath("$.kyc.panCheck").value("FORMAT_ONLY"))
                .andExpect(jsonPath("$.kyc.pan").value(nullValue()))
                .andExpect(jsonPath("$.kyc.aadhaarLast4").value("4321"))
                .andExpect(jsonPath("$.kyc.status").value("PENDING"));

        AppUser stored = users.findByUsername(username).orElseThrow();
        assertThat(stored.getPanEncrypted()).doesNotContain("ABCPK1234F").isNotBlank();

        mvc.perform(put("/api/v1/me/kyc").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(KYC.replace("9876543210", "12345")))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/me/kyc").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(KYC.replace("abcpk1234f", "1234567890")))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/me/kyc").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(KYC.replace("abcpk1234f", "abccd1234f")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("This PAN belongs to a company. Enter your personal PAN; its 4th letter is P."));
    }

    @Test
    void savingsReportUsesOnlyTheCallersInvoices() throws Exception {
        String alice = register(unique());
        String bob = register(unique());

        mvc.perform(put("/api/v1/me/years/fy2024-25/profile").header("Authorization", "Bearer " + alice)
                        .contentType(MediaType.APPLICATION_JSON).content(PROFILE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.year").value("fy2024-25"));

        String created = mvc.perform(post("/api/v1/me/years/fy2024-25/invoices").header("Authorization", "Bearer " + alice)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"HOME_LOAN_INTEREST","seller":"Bank","invoiceDate":"2024-09-30","amount":250000}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long invoiceId = json.readTree(created).get("id").asLong();
        for (String invoice : new String[]{
                "{\"category\":\"LIFE_INSURANCE\",\"amount\":100000,\"invoiceDate\":\"2024-06-01\"}",
                "{\"category\":\"HEALTH_INSURANCE_SELF\",\"amount\":30000,\"invoiceDate\":\"2024-07-15\",\"sellerGstin\":\"27AAPFU0939F1ZV\"}",
                "{\"category\":\"NPS\",\"amount\":50000,\"invoiceDate\":\"2024-12-01\"}",
                "{\"category\":\"DONATION\",\"amount\":10000,\"donationPercent\":100,\"invoiceDate\":\"2025-01-10\"}"}) {
            mvc.perform(post("/api/v1/me/years/fy2024-25/invoices").header("Authorization", "Bearer " + alice)
                            .contentType(MediaType.APPLICATION_JSON).content(invoice))
                    .andExpect(status().isCreated());
        }

        mvc.perform(get("/api/v1/me/years/fy2024-25/savings").header("Authorization", "Bearer " + alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendedRegime").value("OLD"))
                .andExpect(jsonPath("$.totalSaving").value(3380))
                .andExpect(jsonPath("$.invoices", hasSize(5)))
                .andExpect(jsonPath("$.invoices[0].section").value("80C"))
                .andExpect(jsonPath("$.invoices[0].regimes[0]").value("OLD"));

        String parents = "{\"category\":\"HEALTH_INSURANCE_PARENTS\",\"amount\":20000,\"invoiceDate\":\"2024-08-01\"}";
        mvc.perform(post("/api/v1/me/years/fy2024-25/invoices/preview").header("Authorization", "Bearer " + alice)
                        .contentType(MediaType.APPLICATION_JSON).content(parents))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.section").value("80D"))
                .andExpect(jsonPath("$.regimes[0]").value("OLD"))
                .andExpect(jsonPath("$.deduction").value(20000))
                .andExpect(jsonPath("$.taxSaving").value(greaterThan(0)))
                .andExpect(jsonPath("$.headline").value(startsWith("Lowers your tax by")));
        mvc.perform(get("/api/v1/me/years/fy2024-25/invoices").header("Authorization", "Bearer " + alice))
                .andExpect(jsonPath("$", hasSize(5)));
        mvc.perform(post("/api/v1/me/years/fy2024-25/invoices/preview").header("Authorization", "Bearer " + bob)
                        .contentType(MediaType.APPLICATION_JSON).content(parents))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headline").value("Section 80D · old regime only"))
                .andExpect(jsonPath("$.taxSaving").value(nullValue()));

        mvc.perform(get("/api/v1/me/years/fy2024-25/invoices").header("Authorization", "Bearer " + bob))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(delete("/api/v1/me/years/fy2024-25/invoices/" + invoiceId).header("Authorization", "Bearer " + bob))
                .andExpect(status().isNotFound());

        String edited = """
                {"category":"HOME_LOAN_INTEREST","seller":"Bank","invoiceDate":"2024-09-30","amount":30000,"repairLoan":true}
                """;
        mvc.perform(put("/api/v1/me/years/fy2024-25/invoices/" + invoiceId).header("Authorization", "Bearer " + bob)
                        .contentType(MediaType.APPLICATION_JSON).content(edited))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/me/years/fy2024-25/invoices/" + invoiceId).header("Authorization", "Bearer " + alice)
                        .contentType(MediaType.APPLICATION_JSON).content(edited))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(invoiceId))
                .andExpect(jsonPath("$.amount").value(30000))
                .andExpect(jsonPath("$.repairLoan").value(true))
                .andExpect(jsonPath("$.createdAt").exists());
        mvc.perform(put("/api/v1/me/years/fy2024-25/invoices/" + invoiceId).param("moveTo", "fy2025-26")
                        .header("Authorization", "Bearer " + alice)
                        .contentType(MediaType.APPLICATION_JSON).content(edited.replace("2024-09-30", "2025-05-01")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.year").value("fy2025-26"));
        mvc.perform(get("/api/v1/me/years/fy2024-25/invoices").header("Authorization", "Bearer " + alice))
                .andExpect(jsonPath("$", hasSize(4)));
        mvc.perform(get("/api/v1/me/years/fy2025-26/invoices").header("Authorization", "Bearer " + alice))
                .andExpect(jsonPath("$[0].amount").value(30000));
        mvc.perform(get("/api/v1/me/years/fy2024-25/savings").header("Authorization", "Bearer " + bob))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidInvoicesAreRejected() throws Exception {
        String token = register(unique());

        mvc.perform(post("/api/v1/me/years/fy2024-25/invoices").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"DONATION\",\"amount\":5000}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/me/years/fy2024-25/invoices").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"LIFE_INSURANCE\",\"amount\":5000,\"sellerGstin\":\"27AAPFU0939F1ZA\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/me/years/fy1999-00/invoices").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"LIFE_INSURANCE\",\"amount\":5000}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void itrFormAnswersAndArrearsReliefAreSavedPerYear() throws Exception {
        String token = register(unique());
        mvc.perform(put("/api/v1/me/years/fy2025-26/profile").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"governmentEmployer\":true,\"disability\":\"DISABLED\",\"income\":{\"salarySection17_1\":1800000}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.governmentEmployer").value(true))
                .andExpect(jsonPath("$.profile.disability").value("DISABLED"));

        mvc.perform(get("/api/v1/me/years/fy2025-26/itr-form").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.form").value("ITR-1"));
        mvc.perform(put("/api/v1/me/years/fy2025-26/return-facts").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"shortTermCapitalGains\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.form").value("ITR-2"));
        mvc.perform(get("/api/v1/me/years/fy2025-26/profile").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.profile.returnFacts.shortTermCapitalGains").value(true))
                .andExpect(jsonPath("$.profile.disability").value("DISABLED"));

        mvc.perform(post("/api/v1/me/years/fy2025-26/arrears-relief").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entries\":[{\"year\":\"fy2023-24\",\"amount\":100000,\"taxableIncome\":400000,\"regime\":\"OLD\"}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.section").value("89(1)"))
                .andExpect(jsonPath("$.regimes", hasSize(2)));
        mvc.perform(post("/api/v1/me/years/fy2025-26/arrears-relief").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entries\":[{\"year\":\"fy2023-24\",\"amount\":100000}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(startsWith("Enter the taxable income")));
    }

    @Test
    void allowanceDetailsLowerTheTaxAndStayWithTheProfile() throws Exception {
        String token = register(unique());
        mvc.perform(get("/api/v1/me/years/ty2026-27/allowances").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/me/years/ty2026-27/profile").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"income\":{\"salarySection17_1\":1500000}}"))
                .andExpect(status().isOk());

        mvc.perform(put("/api/v1/me/years/ty2026-27/allowances").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mealVouchers\":52800,\"childrenEducation\":36000,\"educationChildren\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exemptNew").value(52800))
                .andExpect(jsonPath("$.exemptOld").value(88800))
                .andExpect(jsonPath("$.lines", hasSize(2)))
                .andExpect(jsonPath("$.newRegime.saving").value(org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.saving").value(org.hamcrest.Matchers.greaterThan(0)));

        mvc.perform(put("/api/v1/me/years/ty2026-27/profile").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"income\":{\"salarySection17_1\":1600000},\"allowances\":{\"mealVouchers\":52800}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.allowances.mealVouchers").value(52800));
    }

    @Test
    void deletingTheAccountRemovesItsData() throws Exception {
        String username = unique();
        String token = register(username);
        mvc.perform(put("/api/v1/me/years/fy2024-25/profile").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(PROFILE))
                .andExpect(status().isOk());

        mvc.perform(delete("/api/v1/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(login(username, "Tax-Saver-2024")))
                .andExpect(status().isUnauthorized());
        String again = register(username);
        mvc.perform(get("/api/v1/me/years/fy2024-25/profile").header("Authorization", "Bearer " + again))
                .andExpect(status().isNotFound());
    }

    String register(String username) throws Exception {
        return token(mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body(username, "Tax-Saver-2024", "Test User")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    private String token(String response) throws Exception {
        return json.readTree(response).get("token").asText();
    }

    static String body(String username, String password, String name) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\",\"name\":\"" + name
                + "\",\"email\":\"" + username + "@example.com\",\"phone\":\"9876543210\"}";
    }

    static String login(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }

    static String unique() {
        return "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
    }
}
