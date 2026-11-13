package com.mark1.tax.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record KycRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull @Past LocalDate dateOfBirth,
        @NotBlank @Pattern(regexp = "[6-9]\\d{9}", message = "must be a 10-digit Indian mobile number") String phone,
        @NotBlank @Pattern(regexp = "[A-Za-z]{5}\\d{4}[A-Za-z]", message = "must be a PAN like ABCDE1234F") String pan,
        @Pattern(regexp = "\\d{4}", message = "must be the last 4 digits of Aadhaar") String aadhaarLast4,
        @NotBlank @Size(max = 200) String addressLine1,
        @Size(max = 200) String addressLine2,
        @NotBlank @Size(max = 100) String city,
        @NotBlank @Size(max = 100) String state,
        @NotBlank @Pattern(regexp = "[1-9]\\d{5}", message = "must be a 6-digit PIN code") String pincode
) {
}
