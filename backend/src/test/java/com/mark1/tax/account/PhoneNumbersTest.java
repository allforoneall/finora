package com.mark1.tax.account;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PhoneNumbersTest {

    @Test
    void indianNumbersAreAcceptedInTheUsualWritings() {
        for (String written : new String[]{"9876543210", "98765 43210", "09876543210", "919876543210", "+91 98765-43210", "0091 9876543210"}) {
            PhoneNumbers.Phone phone = PhoneNumbers.parse(null, written);
            assertThat(phone.country()).isEqualTo("IN");
            assertThat(phone.number()).isEqualTo("9876543210");
            assertThat(phone.e164()).isEqualTo("+919876543210");
        }
        assertThat(PhoneNumbers.parse("in", "9123456780").number()).isEqualTo("9123456780");
    }

    @Test
    void otherNumbersAreRefused() {
        for (String bad : new String[]{"12345", "5876543210", "98765432101", "abcdefghij", "+14155550100"}) {
            assertThatThrownBy(() -> PhoneNumbers.parse(null, bad)).isInstanceOf(PhoneNumbers.InvalidPhoneException.class);
        }
        assertThatThrownBy(() -> PhoneNumbers.parse("US", "4155550100"))
                .isInstanceOf(PhoneNumbers.InvalidPhoneException.class)
                .hasMessageContaining("not supported yet");
    }
}
