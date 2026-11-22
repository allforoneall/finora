package com.mark1.tax.planner;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "mark1.amfi.enabled=false")
@AutoConfigureMockMvc
class PlannerFlowTest {

    private static final String PORTFOLIO = """
            {"holdings":[
              {"id":"h1","kind":"EQUITY_FUND","name":"Nifty 50 Index Fund","currentPrice":200,"priceAsOf":"2026-11-14",
               "lots":[{"units":1000,"price":100,"date":"2021-04-01"}]},
              {"id":"h2","kind":"STOCK","name":"Infosys","symbol":"INFY","currentPrice":1500,"priceAsOf":"2026-11-14",
               "lots":[{"units":100,"price":1400,"date":"2026-08-01"}]}
             ],
             "finances":{"monthlyIncome":150000,"monthlyExpenses":60000,"emergencyFund":360000,"risk":"MODERATE","slabRatePercent":30}}
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Test
    void portfolioIsStoredAndEachPlannerAnswers() throws Exception {
        String user = register();
        mvc.perform(get("/api/v1/me/portfolio").header("Authorization", user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.portfolio.holdings").isEmpty());

        mvc.perform(put("/api/v1/me/portfolio").header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON).content(PORTFOLIO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value(350000));

        JsonNode withdraw = body(post("/api/v1/me/planner/withdraw"), user, "{\"amount\":100000}");
        assertThat(withdraw.get("recommended").asText()).isNotBlank();
        assertThat(withdraw.get("disclaimer").asText()).contains("not");

        JsonNode fund = body(post("/api/v1/me/planner/fund"), user, "{\"amount\":200000,\"tenureMonths\":24}");
        assertThat(fund.get("options").size()).isGreaterThanOrEqualTo(5);
        assertThat(fund.get("sources").toString()).contains("Assumption");

        JsonNode invest = body(post("/api/v1/me/planner/invest"), user, "{\"amount\":500000,\"horizonMonths\":84}");
        assertThat(invest.get("projections").size()).isEqualTo(3);

        JsonNode ask = body(post("/api/v1/me/planner/ask"), user, "{\"question\":\"I need 2 lakh for 18 months\"}");
        assertThat(ask.get("intent").asText()).isEqualTo("NEED_MONEY");
        assertThat(ask.get("funding").get("tenureMonths").asInt()).isEqualTo(18);
        assertThat(ask.get("byModel").asBoolean()).isFalse();
    }

    @Test
    void badInputIsRejected() throws Exception {
        String user = register();
        mvc.perform(post("/api/v1/me/planner/withdraw").header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":1000}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/me/portfolio").header("Authorization", user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"holdings\":[{\"id\":\"x\",\"kind\":\"STOCK\",\"name\":\"X\",\"currentPrice\":1,\"lots\":[{\"units\":1,\"price\":1,\"date\":\"2099-01-01\"}]}]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/me/planner/funds").param("q", "nifty").header("Authorization", user))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(get("/api/v1/me/portfolio")).andExpect(status().isUnauthorized());
    }

    private JsonNode body(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String user,
                          String content) throws Exception {
        return json.readTree(mvc.perform(request.header("Authorization", user).contentType(MediaType.APPLICATION_JSON).content(content))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private String register() throws Exception {
        String username = "p" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        String response = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"Tax-Saver-2024\",\"email\":\"" + username + "@example.com\",\"phone\":\"9876543210\",\"name\":\"Om\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(response).get("token").asText();
    }
}
