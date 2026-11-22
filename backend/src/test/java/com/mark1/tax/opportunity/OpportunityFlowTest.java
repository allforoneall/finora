package com.mark1.tax.opportunity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class OpportunityFlowTest {

    private static final String PROFILE = """
            {"ageGroup":"BELOW_60","resident":true,"metro":true,"selectedRegime":"NEW",
             "income":{"salarySection17_1":1200000,"basicPlusDa":600000,"hraReceived":240000}}
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Test
    void newRegimeUserIsToldOnlyEmployerSideChangesLowerTax() throws Exception {
        String user = register();
        mvc.perform(put("/api/v1/me/years/fy2024-25/profile").header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON).content(PROFILE))
                .andExpect(status().isOk());

        JsonNode report = json.readTree(mvc.perform(get("/api/v1/me/years/fy2024-25/opportunities").header("Authorization", user))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        assertThat(report.get("currentBestTax").decimalValue()).isEqualByComparingTo("71500");
        assertThat(report.get("recommendedRegime").asText()).isEqualTo("NEW");
        assertThat(report.get("savingFromCommonDeductions").decimalValue()).isEqualByComparingTo("0");
        JsonNode first = report.get("opportunities").get(0);
        assertThat(first.get("id").asText()).isEqualTo("employer-nps");
        assertThat(first.get("bestTaxSaving").decimalValue()).isEqualByComparingTo("13100");

        JsonNode hra = item(report, "hra");
        assertThat(hra.get("unusedLimit").decimalValue()).isEqualByComparingTo("240000");
        assertThat(hra.get("detail").asText()).contains("Rent of ₹3,00,000");
        assertThat(item(report, "meal-vouchers").get("detail").asText()).contains("does not lower your tax");
        assertThat(item(report, "80c").get("oldRegimeSaving").decimalValue()).isPositive();
        assertThat(item(report, "80c").get("bestTaxSaving").decimalValue()).isEqualByComparingTo("0");
        assertThat(item(report, "meal-vouchers").get("regimes").toString()).isEqualTo("[\"OLD\"]");
        assertThat(report.get("notes").get(0).asText()).contains("new regime stays cheaper");
        assertThat(report.get("otherBenefits").toString()).contains("equity-ltcg", "meal-vouchers-before-2026")
                .doesNotContain("meal-vouchers-2026");
    }

    @Test
    void invoicesAlreadyUploadedShrinkTheOpportunity() throws Exception {
        String user = register();
        mvc.perform(put("/api/v1/me/years/fy2024-25/profile").header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON).content(PROFILE))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/me/years/fy2024-25/invoices").header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"LIFE_INSURANCE\",\"amount\":100000,\"invoiceDate\":\"2024-06-01\"}"))
                .andExpect(status().isCreated());

        JsonNode report = json.readTree(mvc.perform(get("/api/v1/me/years/fy2024-25/opportunities").header("Authorization", user))
                .andReturn().getResponse().getContentAsString());
        assertThat(item(report, "80c").get("unusedLimit").decimalValue()).isEqualByComparingTo("50000");
    }

    @Test
    void benefitsCatalogIsFilteredByYearAndType() throws Exception {
        mvc.perform(get("/api/v1/tax/benefits").param("year", "ty2026-27").param("type", "FOOD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value("meal-vouchers-2026"))
                .andExpect(jsonPath("$[0].regimes", hasSize(2)))
                .andExpect(jsonPath("$[0].source").value(org.hamcrest.Matchers.startsWith("https://www.incometaxindia.gov.in")));
        mvc.perform(get("/api/v1/tax/benefits").param("year", "fy2024-25").param("type", "FOOD"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value("meal-vouchers-before-2026"));
        mvc.perform(get("/api/v1/tax/benefits").param("year", "fy2024-25").param("type", "SELL"))
                .andExpect(jsonPath("$", hasSize(3)));
        mvc.perform(get("/api/v1/tax/benefits").param("year", "fy2023-24").param("type", "SELL"))
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].id").value("equity-ltcg-before-2024"));
        mvc.perform(get("/api/v1/tax/benefits").param("year", "fy2023-24").param("type", "FOOD"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value("meal-vouchers-before-2026"));
        mvc.perform(get("/api/v1/tax/benefits").param("year", "fy1999-00"))
                .andExpect(status().isNotFound());
    }

    private static JsonNode item(JsonNode report, String id) {
        for (JsonNode item : report.get("opportunities")) {
            if (item.get("id").asText().equals(id)) {
                return item;
            }
        }
        throw new AssertionError("No opportunity " + id + " in " + report.get("opportunities"));
    }

    private String register() throws Exception {
        String username = "o" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        String response = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"Tax-Saver-2024\",\"email\":\"" + username + "@example.com\",\"phone\":\"9876543210\",\"name\":\"Om\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(response).get("token").asText();
    }
}
