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
        Long alice = accounts.register("k" + UUID.randomUUID().toString().substring(0, 18), "password123", "A", null).getId();
        Long bob = accounts.register("k" + UUID.randomUUID().toString().substring(0, 18), "password123", "B", null).getId();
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
