package com.mark1.tax.privacy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mark1.tax.account.TokenService;
import com.mark1.tax.form16.Form16Samples;
import com.mark1.tax.training.Form16Training;
import com.mark1.tax.training.Form16TrainingRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PrivacyFlowTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private TokenService tokens;

    @Autowired
    private Form16TrainingRepository documents;

    @Test
    void form16IsStoredEncryptedOnlyWithConsentAndDeletedOnWithdrawal() throws Exception {
        String user = register();
        byte[] pdf = Form16Samples.pdf(Form16Samples.TRACES_LAYOUT, "secret");

        mvc.perform(get("/api/v1/me/consents").header("Authorization", user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].granted").value(false));

        for (String password : new String[]{null, "wrong"}) {
            var request = multipart("/api/v1/me/years/fy2024-25/form16")
                    .file(new MockMultipartFile("file", "form16.pdf", "application/pdf", pdf))
                    .header("Authorization", user);
            if (password != null) {
                request.param("password", password);
            }
            mvc.perform(request)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("PDF_PASSWORD"))
                    .andExpect(jsonPath("$.message").value(password == null
                            ? "This PDF is locked. Enter its password to open it."
                            : "That password did not open the PDF."));
        }

        upload(user, pdf).andExpect(jsonPath("$.storedForTraining").value(false));
        mvc.perform(get("/api/v1/me/form16-documents").header("Authorization", user))
                .andExpect(jsonPath("$", hasSize(0)));

        consent(user, "FORM16_TRAINING", true);
        upload(user, pdf)
                .andExpect(jsonPath("$.storedForTraining").value(true))
                .andExpect(jsonPath("$.extracted.checks[0].passed").value(true));
        upload(user, pdf);

        String list = mvc.perform(get("/api/v1/me/form16-documents").header("Authorization", user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].confirmed").value(false))
                .andReturn().getResponse().getContentAsString();
        String documentId = json.readTree(list).get(0).get("id").asText();

        Form16Training stored = documents.findById(documentId).orElseThrow();
        assertThat(new String(java.util.Base64.getDecoder().decode(stored.getEncryptedPdf()), StandardCharsets.ISO_8859_1))
                .doesNotContain("%PDF", "Sample Employee");
        assertThat(stored.getExtracted().toJson()).contains("salarySection17_1", "checks").doesNotContain("Sample Employee", "ABCDE1234F", "SAMPLE EMPLOYER");
        assertThat(new String(java.util.Base64.getDecoder().decode(stored.getEncryptedIdentity()), StandardCharsets.ISO_8859_1))
                .doesNotContain("Sample Employee");

        String admin = "Bearer " + tokens.issueAdmin().token();
        mvc.perform(get("/api/v1/admin/training/form16/" + documentId).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.extracted.employeeName.value").value("Sample Employee"))
                .andExpect(jsonPath("$.extracted.salarySection17_1.value").value(219336.0))
                .andExpect(jsonPath("$.confirmed").doesNotExist());

        JsonNode profile = json.readTree(mvc.perform(get("/api/v1/me/years/fy2024-25/profile").header("Authorization", user))
                .andReturn().getResponse().getContentAsString()).get("profile");
        mvc.perform(put("/api/v1/me/years/fy2024-25/profile").header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON).content(profile.toString()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/me/form16-documents").header("Authorization", user))
                .andExpect(jsonPath("$[0].confirmed").value(true));
        mvc.perform(get("/api/v1/admin/training/form16/" + documentId).header("Authorization", admin))
                .andExpect(jsonPath("$.confirmed.income.salarySection17_1").value(219336.0));
        byte[] decrypted = mvc.perform(get("/api/v1/admin/training/form16/" + documentId + "/pdf").header("Authorization", admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(decrypted, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");

        mvc.perform(get("/api/v1/admin/training/form16/evaluation").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentsEvaluated").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.fields").isArray());
        mvc.perform(get("/api/v1/admin/training/form16/" + documentId + "/pdf").header("Authorization", user))
                .andExpect(status().isForbidden());

        consent(user, "FORM16_TRAINING", false);
        mvc.perform(get("/api/v1/me/form16-documents").header("Authorization", user))
                .andExpect(jsonPath("$", hasSize(0)));
        assertThat(documents.findById(documentId)).isEmpty();
    }

    @Test
    void correctionsAndEventsAreRecordedAnonymouslyOnlyWithConsent() throws Exception {
        String user = register();
        String admin = "Bearer " + tokens.issueAdmin().token();
        byte[] pdf = Form16Samples.pdf(Form16Samples.TRACES_LAYOUT, null);

        mvc.perform(post("/api/v1/me/years/fy2024-25/recommendations/events").header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"recommendationId\":\"80c\",\"action\":\"SHOWN\"}"))
                .andExpect(jsonPath("$.recorded").value(false));

        consent(user, "PRODUCT_ANALYTICS", true);
        upload(user, pdf);
        JsonNode profile = json.readTree(mvc.perform(get("/api/v1/me/years/fy2024-25/profile").header("Authorization", user))
                .andReturn().getResponse().getContentAsString()).get("profile");
        ((com.fasterxml.jackson.databind.node.ObjectNode) profile.get("income")).put("salarySection17_1", 220000);
        mvc.perform(put("/api/v1/me/years/fy2024-25/profile").header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON).content(profile.toString()))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/me/years/fy2024-25/profile").header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON).content(profile.toString()))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/me/years/fy2024-25/invoices").header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"LIFE_INSURANCE","amount":12000,"invoiceDate":"2024-08-01",
                                 "extracted":{"category":"OTHER","amount":12000,"invoiceDate":"2024-08-01"}}
                                """))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/v1/me/years/fy2024-25/recommendations/events").header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"recommendationId\":\"80c\",\"action\":\"ACTED\"}"))
                .andExpect(jsonPath("$.recorded").value(true));

        String feedback = mvc.perform(get("/api/v1/admin/analytics/feedback").header("Authorization", admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode rows = json.readTree(feedback);
        assertThat(find(rows, "FORM16", "income.salarySection17_1").get("corrected").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(find(rows, "FORM16", "income.salarySection17_1").get("reviewed").asLong())
                .isEqualTo(find(rows, "FORM16", "income.salaryFromOtherEmployers").get("reviewed").asLong());
        assertThat(find(rows, "INVOICE", "category").get("corrected").asLong()).isGreaterThanOrEqualTo(1);

        mvc.perform(get("/api/v1/admin/analytics/recommendations").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.recommendationId == '80c' && @.action == 'ACTED')]").exists());
    }

    @Test
    void deletingTheAccountDeletesItsMongoCopies() throws Exception {
        String user = register();
        consent(user, "FORM16_TRAINING", true);
        upload(user, Form16Samples.pdf(Form16Samples.TRACES_LAYOUT, null))
                .andExpect(jsonPath("$.storedForTraining").value(true));
        long userId = json.readTree(mvc.perform(get("/api/v1/me").header("Authorization", user))
                .andReturn().getResponse().getContentAsString()).get("id").asLong();
        assertThat(documents.findByUserIdOrderByTaxYearAsc(userId)).hasSize(1);

        mvc.perform(delete("/api/v1/me").header("Authorization", user)).andExpect(status().isNoContent());
        assertThat(documents.findByUserIdOrderByTaxYearAsc(userId)).isEmpty();
    }

    @Test
    void unknownConsentPurposeIsRejected() throws Exception {
        mvc.perform(put("/api/v1/me/consents/SELL_MY_DATA").header("Authorization", register())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"granted\":true}"))
                .andExpect(status().isBadRequest());
    }

    private static JsonNode find(JsonNode rows, String source, String field) {
        for (JsonNode row : rows) {
            if (row.get("source").asText().equals(source) && row.get("field").asText().equals(field)) {
                return row;
            }
        }
        throw new AssertionError("No feedback row for " + source + " " + field + " in " + rows);
    }

    @Test
    void partAOnlyAddsTdsWithoutWipingTheSalaryAndOtherDocumentsGetAdvice() throws Exception {
        String user = register();
        upload(user, Form16Samples.pdf(Form16Samples.TRACES_LAYOUT, null))
                .andExpect(jsonPath("$.extracted.layout").value("TRACES"))
                .andExpect(jsonPath("$.extracted.readStatus").value("COMPLETE"));

        upload(user, Form16Samples.pdf(Form16Samples.PART_A_ONLY.replace("Assessment Year 2026-27", "Assessment Year 2025-26"), null))
                .andExpect(jsonPath("$.extracted.layout").value("PART_A_ONLY"))
                .andExpect(jsonPath("$.extracted.readStatus").value("PARTIAL"))
                .andExpect(jsonPath("$.extracted.missing[0]").value("Gross salary"))
                .andExpect(jsonPath("$.saved.profile.income.salarySection17_1").value(219336.0))
                .andExpect(jsonPath("$.saved.profile.tds").value(86341.0));

        mvc.perform(multipart("/api/v1/me/years/fy2024-25/form16")
                        .file(new MockMultipartFile("file", "26as.pdf", "application/pdf",
                                Form16Samples.pdf("Annual Tax Statement\nForm 26AS\nPART-I Details of Tax Deducted at Source", null)))
                        .header("Authorization", user))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.startsWith("This is Form 26AS.")));
    }

    private org.springframework.test.web.servlet.ResultActions upload(String user, byte[] pdf) throws Exception {
        return mvc.perform(multipart("/api/v1/me/years/fy2024-25/form16")
                        .file(new MockMultipartFile("file", "form16.pdf", "application/pdf", pdf))
                        .param("password", "secret")
                        .header("Authorization", user))
                .andExpect(status().isOk());
    }

    private void consent(String user, String purpose, boolean granted) throws Exception {
        mvc.perform(put("/api/v1/me/consents/" + purpose).header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"granted\":" + granted + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.granted").value(granted))
                .andExpect(jsonPath("$.policyVersion").value(ConsentService.POLICY_VERSION));
    }

    private String register() throws Exception {
        String username = "p" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        String response = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"Tax-Saver-2024\",\"email\":\"" + username + "@example.com\",\"phone\":\"9876543210\",\"name\":\"Priya\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(response).get("token").asText();
    }
}
