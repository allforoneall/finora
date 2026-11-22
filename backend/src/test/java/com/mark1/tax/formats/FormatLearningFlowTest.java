package com.mark1.tax.formats;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mark1.tax.form16.Form16Samples;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class FormatLearningFlowTest {

    /** A layout of its own, so formats learned by other tests in the shared database do not match it. */
    private static final String LAYOUT = Form16Samples.PAYROLL_LAYOUT
            .replace("ACME PAYROLL SERVICES", "ZENITH HR CLOUD")
            .replace("7. Gross total income", "7. Gross total income (6)")
            .replace("10. Total taxable income", "10. Total taxable income (7-9)");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private Form16Formats formats;

    @Autowired
    private UploadedForm16Repository uploads;

    @Test
    void anUnknownLayoutIsCase3UntilLearnedThenItsOwnCase() throws Exception {
        String first = register();
        upload(first, LAYOUT)
                .andExpect(jsonPath("$.extracted.formatCase").value("CASE_3"))
                .andExpect(jsonPath("$.extracted.layout").value("GENERIC"))
                .andExpect(jsonPath("$.extracted.captions").doesNotExist());
        UploadedForm16 stored = latest(first);
        assertThat(stored.getFormatCase()).isEqualTo("CASE_3");
        assertThat(stored.isLearnable()).isTrue();
        assertThat(stored.getCaptionsJson()).contains("gross total income (6)").doesNotContain("ABCDE1234F", "Sample Worker", "12,00,000");

        Form16Formats.LearnReport report = formats.learn();

        UploadedForm16 reclassified = latest(first);
        String learnedCase = reclassified.getFormatCase();
        assertThat(report.newFormats()).contains(learnedCase);
        assertThat(Integer.parseInt(learnedCase.substring("CASE_".length()))).isGreaterThanOrEqualTo(4);
        assertThat(reclassified.getFirstCase()).isEqualTo("CASE_3");
        assertThat(reclassified.getReclassifiedAt()).isNotNull();

        String second = register();
        upload(second, LAYOUT.replace("Sample Worker", "Another Person").replace("ABCDE1234F", "PQRSX6789K"))
                .andExpect(jsonPath("$.extracted.formatCase").value(learnedCase))
                .andExpect(jsonPath("$.extracted.layout").value("LEARNED"))
                .andExpect(jsonPath("$.extracted.readStatus").value("COMPLETE"))
                .andExpect(jsonPath("$.saved.profile.income.salarySection17_1").value(1200000.0));
        assertThat(latest(second).getFormatCase()).isEqualTo(learnedCase);

        assertThat(formats.learn().newFormats()).isEmpty();
        assertThat(formats.list()).anyMatch(f -> f.formatCase().equals(learnedCase) && f.uploads() == 2);
    }

    @Test
    void knownLayoutsAreStoredAsCase1And2AndAreNotLearned() throws Exception {
        String user = register();
        upload(user, Form16Samples.TRACES_LAYOUT.replace("Assessment Year 2025-26", "Assessment Year 2026-27"))
                .andExpect(jsonPath("$.extracted.formatCase").value("CASE_1"));
        UploadedForm16 stored = latest(user);
        assertThat(stored.getFormatCase()).isEqualTo("CASE_1");
        assertThat(stored.isLearnable()).isFalse();
    }

    @Test
    void aCase3UploadWhoseChecksFailIsNotLearned() throws Exception {
        String user = register();
        String wrongTotal = LAYOUT.replace("13. Surcharge", "13. Surcharge levied").replace("Rs. 8,52,600.00", "Rs. 8,62,600.00");
        upload(user, wrongTotal).andExpect(jsonPath("$.extracted.formatCase").value("CASE_3"));
        assertThat(latest(user).isLearnable()).isFalse();

        formats.learn();

        assertThat(latest(user).getFormatCase()).isEqualTo("CASE_3");
    }

    @Test
    void adminCanListFormatsAndCasesButUsersCannot() throws Exception {
        String user = register();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/admin/form16/formats")
                        .header("Authorization", user))
                .andExpect(status().isForbidden());
    }

    private UploadedForm16 latest(String user) {
        Long id = Long.valueOf(json.convertValue(decode(user), java.util.Map.class).get("sub").toString());
        List<UploadedForm16> rows = uploads.findByUserIdOrderByCreatedAtDesc(id);
        assertThat(rows).isNotEmpty();
        return rows.getFirst();
    }

    private Object decode(String bearer) {
        String payload = bearer.substring("Bearer ".length()).split("\\.")[1];
        try {
            return json.readTree(java.util.Base64.getUrlDecoder().decode(payload));
        } catch (java.io.IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private ResultActions upload(String user, String text) throws Exception {
        return mvc.perform(multipart("/api/v1/me/years/fy2025-26/form16")
                        .file(new MockMultipartFile("file", "form16.pdf", "application/pdf", Form16Samples.pdf(text, null)))
                        .header("Authorization", user))
                .andExpect(status().isOk());
    }

    private String register() throws Exception {
        String username = "f" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        String response = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"Tax-Saver-2024\",\"email\":\"" + username
                                + "@example.com\",\"phone\":\"9876543210\",\"name\":\"Priya\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(response).get("token").asText();
    }
}
