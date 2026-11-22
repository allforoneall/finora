package com.mark1.tax.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mark1.tax.account.TokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdminFlowTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private TokenService tokens;

    @Autowired
    private JwtEncoder encoder;

    @Test
    void adminCanSeeEverythingForAUserAndReviewKyc() throws Exception {
        String username = "a" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        String response = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"Tax-Saver-2024\",\"email\":\"" + username + "@example.com\",\"phone\":\"9876543210\",\"name\":\"Asha\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String user = json.readTree(response).get("token").asText();
        long id = json.readTree(response).get("user").get("id").asLong();
        mvc.perform(put("/api/v1/me/kyc").header("Authorization", "Bearer " + user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Asha Rao","dateOfBirth":"1988-01-02","phone":"9123456780","pan":"PQRPR6789K",
                                 "addressLine1":"5 Park Street","city":"Kolkata","state":"West Bengal","pincode":"700016"}
                                """))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/me/years/fy2024-25/profile").header("Authorization", "Bearer " + user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"income\":{\"salarySection17_1\":1000000}}"))
                .andExpect(status().isOk());

        String admin = "Bearer " + tokens.issueAdmin().token();

        mvc.perform(get("/api/v1/admin/users").param("query", username).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].maskedPan").value("PQRPR****K"));
        mvc.perform(get("/api/v1/admin/users/" + id).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.kyc.pan").value("PQRPR6789K"))
                .andExpect(jsonPath("$.profileYears[0]").value("fy2024-25"));
        mvc.perform(get("/api/v1/admin/users/" + id + "/years/fy2024-25/profile").header("Authorization", admin))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/users/" + id + "/years/fy2024-25/savings").header("Authorization", admin))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/users/" + id + "/years/fy2024-25/invoices").header("Authorization", admin))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/admin/users/" + id + "/kyc-status").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"VERIFIED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kyc.status").value("VERIFIED"));
        mvc.perform(get("/api/v1/admin/users/999999999").header("Authorization", admin))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + user))
                .andExpect(jsonPath("$.kyc.status").value("VERIFIED"));
        mvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + user))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/me").header("Authorization", admin))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminTokenWithAnOldIdIsRejected() throws Exception {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(TokenService.ISSUER)
                .subject(TokenService.ADMIN_SUBJECT)
                .id("revoked-id")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(3600))
                .claim(TokenService.ROLES, List.of(TokenService.ROLE_ADMIN))
                .build();
        String revoked = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();

        mvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + revoked))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/users"))
                .andExpect(status().isUnauthorized());
    }
}
