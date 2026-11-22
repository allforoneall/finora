package com.mark1.tax.account;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mark1.tax.otp.EmailSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.mark1.tax.account.AccountFlowTest.body;
import static com.mark1.tax.account.AccountFlowTest.login;
import static com.mark1.tax.account.AccountFlowTest.unique;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AccountSecurityTest {

    private static final String PASSWORD = "Tax-Saver-2024";
    private static final Pattern CODE = Pattern.compile("Your code is: (\\d{6})");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private LegacyPiiEncryptor legacyEncryptor;

    @Autowired
    private AppUserRepository users;

    @MockitoBean
    private EmailSender email;

    @BeforeEach
    void emailWorks() {
        when(email.available()).thenReturn(true);
    }

    @Test
    void signupNeedsAnEmailAndAnIndianMobileNumber() throws Exception {
        String username = unique();
        register(registration(username, PASSWORD, null, "9876543210")).andExpect(status().isBadRequest());
        register(registration(username, PASSWORD, "not-an-email", "9876543210")).andExpect(status().isBadRequest());
        register(registration(username, PASSWORD, username + "@example.com", null)).andExpect(status().isBadRequest());
        register(registration(username, PASSWORD, username + "@example.com", "12345"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Mobile number must be a 10-digit Indian mobile number."));
        register(registration(username, PASSWORD, username + "@example.com", "+1 415 555 0100"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Only Indian (+91) mobile numbers are supported right now."));

        register(registration(username, PASSWORD, username.toUpperCase() + "@Example.com", "+91 98765-43210"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.email").value(username + "@example.com"))
                .andExpect(jsonPath("$.user.phone").value("+919876543210"))
                .andExpect(jsonPath("$.user.phoneCountry").value("IN"))
                .andExpect(jsonPath("$.user.emailVerified").value(false));

        register(registration(unique(), PASSWORD, username + "@example.com", "9876543210"))
                .andExpect(status().isConflict());
    }

    @Test
    void weakPasswordsAreRefused() throws Exception {
        String username = unique();
        for (String weak : new String[]{"short1", "password123", "onlyletters", "1234567890", username + "1"}) {
            register(registration(username, weak, username + "@example.com", "9876543210"))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void kycDetailsAndPhoneAreEncryptedInTheDatabase() throws Exception {
        String username = unique();
        String token = token(register(registration(username, PASSWORD, username + "@example.com", "9123456780"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mvc.perform(put("/api/v1/me/kyc").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(AccountFlowTest.KYC))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kyc.phone").value("9876543210"))
                .andExpect(jsonPath("$.kyc.dateOfBirth").value("1990-05-20"))
                .andExpect(jsonPath("$.kyc.addressLine1").value("12 MG Road"));

        Map<String, Object> row = jdbc.queryForMap(
                "select phone, date_of_birth, aadhaar_last4, address_line1 from app_user where username = ?", username);
        assertThat(row.values()).allSatisfy(value -> assertThat(value.toString()).startsWith("enc:"));
        assertThat(row.toString()).doesNotContain("9876543210", "1990-05-20", "4321", "MG Road");
    }

    @Test
    void detailsSavedBeforeEncryptionAreEncryptedAtStartup() throws Exception {
        String username = unique();
        registerUser(username);
        jdbc.update("update app_user set phone = '9988776655', date_of_birth = '1985-01-31', address_line1 = '7 Old Street' where username = ?", username);

        legacyEncryptor.run(null);

        Map<String, Object> row = jdbc.queryForMap("select phone, date_of_birth, address_line1 from app_user where username = ?", username);
        assertThat(row.values()).allSatisfy(value -> assertThat(value.toString()).startsWith("enc:"));
        AppUser user = users.findByUsername(username).orElseThrow();
        assertThat(user.getPhone()).isEqualTo("9988776655");
        assertThat(user.getDateOfBirth()).hasToString("1985-01-31");
        assertThat(user.getAddressLine1()).isEqualTo("7 Old Street");
    }

    @Test
    void forgotPasswordSendsAnEmailCodeThatResetsThePasswordAndSignsOutOtherDevices() throws Exception {
        String username = unique();
        String address = username + "@example.com";
        String oldToken = registerUser(username);

        forgot(username).andExpect(status().isAccepted());
        String code = sentCode(address, 1);

        reset(username, wrong(code), "New-Password-77").andExpect(status().isBadRequest());
        reset(username, code, "New-Password-77").andExpect(status().isNoContent());
        reset(username, code, "Other-Password-88").andExpect(status().isBadRequest());

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + oldToken)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login(username, PASSWORD)))
                .andExpect(status().isUnauthorized());
        String fresh = token(mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(login(address, "New-Password-77")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + fresh))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailVerified").value(true));
    }

    @Test
    void forgotPasswordAnswersTheSameForUnknownAccountsAndThrottlesResends() throws Exception {
        String unknown = forgot("nobody-" + unique()).andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();

        String username = unique();
        registerUser(username);
        String known = forgot(username).andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        forgot(username).andExpect(status().isAccepted());

        assertThat(known).isEqualTo(unknown);
        verify(email, after(500).times(1)).send(anyString(), anyString(), anyString());
        verify(email).send(eq(username + "@example.com"), anyString(), anyString());
    }

    @Test
    void aCodeStopsWorkingAfterFiveWrongGuesses() throws Exception {
        String username = unique();
        registerUser(username);
        forgot(username).andExpect(status().isAccepted());
        String code = sentCode(username + "@example.com", 1);
        for (int i = 0; i < 5; i++) {
            reset(username, wrong(code), "New-Password-77").andExpect(status().isBadRequest());
        }
        reset(username, code, "New-Password-77").andExpect(status().isBadRequest());
    }

    @Test
    void smsCodesAreRefusedUntilAProviderIsConfigured() throws Exception {
        mvc.perform(post("/api/v1/auth/password/forgot").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + unique() + "\",\"channel\":\"SMS\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(containsString("SMS")));
    }

    @Test
    void repeatedWrongPasswordsLockTheAccountForAWhile() throws Exception {
        String username = unique();
        registerUser(username);
        for (int i = 1; i < AccountService.MAX_FAILED_LOGINS; i++) {
            mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login(username, "Wrong-pass-1")))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login(username, "Wrong-pass-1")))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(login(username, PASSWORD)))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void changingThePasswordRevokesOldTokens() throws Exception {
        String username = unique();
        String oldToken = registerUser(username);
        mvc.perform(put("/api/v1/me/password").header("Authorization", "Bearer " + oldToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"wrong-one-1\",\"newPassword\":\"New-Password-77\"}"))
                .andExpect(status().isBadRequest());
        String newToken = token(mvc.perform(put("/api/v1/me/password").header("Authorization", "Bearer " + oldToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"New-Password-77\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + oldToken)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + newToken)).andExpect(status().isOk());
    }

    @Test
    void emailCanBeVerifiedWithACode() throws Exception {
        String username = unique();
        String token = registerUser(username);
        mvc.perform(post("/api/v1/me/verification/email").header("Authorization", "Bearer " + token))
                .andExpect(status().isAccepted());
        String code = sentCode(username + "@example.com", 1);
        mvc.perform(post("/api/v1/me/verification/email").header("Authorization", "Bearer " + token))
                .andExpect(status().isTooManyRequests());

        mvc.perform(post("/api/v1/me/verification/email/confirm").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailVerified").value(true));
        mvc.perform(post("/api/v1/me/verification/email").header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/me/verification/sms").header("Authorization", "Bearer " + token))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void tokensOfDeletedAccountsStopWorking() throws Exception {
        String token = registerUser(unique());
        mvc.perform(delete("/api/v1/me")
                .header("Authorization", "Bearer " + token)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
    }

    private String sentCode(String address, int times) {
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(email, timeout(5000).times(times)).send(eq(address), anyString(), text.capture());
        Matcher matcher = CODE.matcher(text.getValue());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private static String wrong(String code) {
        return String.format("%06d", (Integer.parseInt(code) + 1) % 1_000_000);
    }

    private ResultActions forgot(String identifier) throws Exception {
        return mvc.perform(post("/api/v1/auth/password/forgot").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"" + identifier + "\"}"));
    }

    private ResultActions reset(String identifier, String code, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/password/reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"" + identifier + "\",\"code\":\"" + code + "\",\"newPassword\":\"" + password + "\"}"));
    }

    private ResultActions register(String content) throws Exception {
        return mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(content));
    }

    private String registerUser(String username) throws Exception {
        return token(register(body(username, PASSWORD, "Test User")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    private String token(String response) throws Exception {
        return json.readTree(response).get("token").asText();
    }

    private String registration(String username, String password, String emailAddress, String phone) throws Exception {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("username", username);
        fields.put("password", password);
        fields.put("name", "Test User");
        if (emailAddress != null) {
            fields.put("email", emailAddress);
        }
        if (phone != null) {
            fields.put("phone", phone);
        }
        return json.writeValueAsString(fields);
    }
}
