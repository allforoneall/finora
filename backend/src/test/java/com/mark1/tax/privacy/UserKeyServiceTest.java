package com.mark1.tax.privacy;

import com.mark1.tax.account.AccountService;
import com.mark1.tax.analytics.ProfileFields;
import com.mark1.tax.form16.Form16Layout;
import com.mark1.tax.form16.Form16Samples;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class UserKeyServiceTest {

    @Autowired
    private UserKeyService keys;

    @Autowired
    private AccountService accounts;

    @Test
    void eachUsersDataOnlyOpensWithThatUsersKey() {
        String aliceName = "k" + UUID.randomUUID().toString().substring(0, 18);
        String bobName = "k" + UUID.randomUUID().toString().substring(0, 18);
        Long alice = accounts.register(aliceName, "Tax-Saver-2024", "A", aliceName + "@example.com", null, "9876543210").getId();
        Long bob = accounts.register(bobName, "Tax-Saver-2024", "B", bobName + "@example.com", null, "9876543210").getId();
        byte[] secret = "form 16 bytes".getBytes(StandardCharsets.UTF_8);

        String sealed = keys.encrypt(alice, secret);
        keys.encrypt(bob, secret);

        assertThat(keys.decrypt(alice, sealed)).isEqualTo(secret);
        assertThat(keys.encrypt(alice, secret)).isNotEqualTo(sealed);
        assertThatThrownBy(() -> keys.decrypt(bob, sealed)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void layoutFingerprintIgnoresNamesAndAmounts() {
        String other = Form16Samples.TRACES_LAYOUT.replace("Sample Employee", "Different Person")
                .replace("219336.00", "999999.00");
        assertThat(Form16Layout.fingerprint(other)).isEqualTo(Form16Layout.fingerprint(Form16Samples.TRACES_LAYOUT));
        assertThat(Form16Layout.fingerprint("PART B only")).isNotEqualTo(Form16Layout.fingerprint(Form16Samples.TRACES_LAYOUT));
    }

    @Test
    void missingAndZeroAmountsCompareEqual() {
        assertThat(ProfileFields.same(null, "0")).isTrue();
        assertThat(ProfileFields.same("1200.00", "1200")).isTrue();
        assertThat(ProfileFields.same("1200", "1300")).isFalse();
        assertThat(ProfileFields.same("NEW", "OLD")).isFalse();
        assertThat(ProfileFields.same(null, "true")).isFalse();
    }
}
