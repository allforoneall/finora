package com.mark1.tax.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TaxApiTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void calculateAndRecommendTheSampleSalary() throws Exception {
        String body = """
                {
                  "year": "fy2024-25",
                  "resident": true,
                  "selectedRegime": "NEW",
                  "income": {
                    "salarySection17_1": 219336,
                    "salaryFromOtherEmployers": 707306,
                    "basicPlusDa": 116668,
                    "hraReceived": 58334
                  },
                  "tds": 5243,
                  "formDeclaredTax": 36572
                }
                """;

        mvc.perform(post("/api/v1/tax/calculate").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendedRegime").value("NEW"))
                .andExpect(jsonPath("$.newRegime.totalTaxLiability").value(36570))
                .andExpect(jsonPath("$.newRegime.balance").value(31327));

        mvc.perform(post("/api/v1/tax/recommendations").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '80c')]").exists())
                .andExpect(jsonPath("$[?(@.id == 'break-even')]").exists());
    }

    @Test
    void rulesEndpointReturnsFy2024Slabs() throws Exception {
        mvc.perform(get("/api/v1/tax/rules/fy2024-25"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.standardDeductionNew").value(75000))
                .andExpect(jsonPath("$.sectionLabels.newRegime").value("115BAC"));
    }

    @Test
    void rulesEndpointServesFy2023() throws Exception {
        mvc.perform(get("/api/v1/tax/rules/fy2023-24"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.standardDeductionNew").value(50000));
    }

    @Test
    void unknownYearIsNotFound() throws Exception {
        mvc.perform(post("/api/v1/tax/calculate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"year\":\"fy1999-00\"}"))
                .andExpect(status().isNotFound());
    }
}
