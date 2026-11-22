package com.mark1.tax.account;

import com.mark1.tax.pan.PanCheck;

import java.time.Instant;
import java.time.LocalDate;

public record UserView(
        Long id,
        String username,
        String email,
        boolean emailVerified,
        String phone,
        String phoneCountry,
        boolean phoneVerified,
        String name,
        Instant createdAt,
        Kyc kyc
) {

    public record Kyc(
            LocalDate dateOfBirth,
            String phone,
            String pan,
            String maskedPan,
            PanCheck panCheck,
            String aadhaarLast4,
            String addressLine1,
            String addressLine2,
            String city,
            String state,
            String pincode,
            KycStatus status,
            String note,
            Instant updatedAt
    ) {
    }

    public static UserView of(AppUser user) {
        return build(user, null);
    }

    public static UserView withFullPan(AppUser user, PiiCipher cipher) {
        return build(user, cipher.decrypt(user.getPanEncrypted()));
    }

    private static UserView build(AppUser user, String pan) {
        Kyc kyc = new Kyc(user.getDateOfBirth(), user.getPhone(), pan, user.getMaskedPan(), user.getPanCheck(), user.getAadhaarLast4(),
                user.getAddressLine1(), user.getAddressLine2(), user.getCity(), user.getState(), user.getPincode(),
                user.getKycStatus(), user.getKycNote(), user.getKycUpdatedAt());
        PhoneNumbers.Phone mobile = user.getMobile();
        return new UserView(user.getId(), user.getUsername(), user.getEmail(), user.isEmailVerified(),
                mobile == null ? null : mobile.e164(), mobile == null ? null : mobile.country(), user.isPhoneVerified(),
                user.getName(), user.getCreatedAt(), kyc);
    }
}
