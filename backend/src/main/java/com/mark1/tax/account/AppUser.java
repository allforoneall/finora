package com.mark1.tax.account;

import com.mark1.tax.pan.PanCheck;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "app_user")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String username;

    @Column(unique = true)
    private String email;

    @Column(nullable = false)
    private String name;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    private String phone;

    @Column(name = "pan_encrypted")
    private String panEncrypted;

    @Column(name = "masked_pan")
    private String maskedPan;

    @Enumerated(EnumType.STRING)
    @Column(name = "pan_check")
    private PanCheck panCheck;

    @Column(name = "aadhaar_last4")
    private String aadhaarLast4;

    @Column(name = "address_line1")
    private String addressLine1;

    @Column(name = "address_line2")
    private String addressLine2;

    private String city;

    private String state;

    private String pincode;

    @Enumerated(EnumType.STRING)
    @Column(name = "kyc_status", nullable = false)
    private KycStatus kycStatus = KycStatus.PENDING;

    @Column(name = "kyc_note")
    private String kycNote;

    @Column(name = "kyc_updated_at")
    private Instant kycUpdatedAt;

    protected AppUser() {
    }

    public AppUser(String username, String email, String name, String passwordHash) {
        this.username = username;
        this.email = email;
        this.name = name;
        this.passwordHash = passwordHash;
        this.createdAt = Instant.now();
    }

    void updateKyc(String name, LocalDate dateOfBirth, String phone, String panEncrypted, String maskedPan, PanCheck panCheck,
                   String aadhaarLast4, String addressLine1, String addressLine2, String city, String state, String pincode) {
        this.name = name;
        this.dateOfBirth = dateOfBirth;
        this.phone = phone;
        this.panEncrypted = panEncrypted;
        this.maskedPan = maskedPan;
        this.panCheck = panCheck;
        this.aadhaarLast4 = aadhaarLast4;
        this.addressLine1 = addressLine1;
        this.addressLine2 = addressLine2;
        this.city = city;
        this.state = state;
        this.pincode = pincode;
        this.kycStatus = KycStatus.PENDING;
        this.kycNote = null;
        this.kycUpdatedAt = Instant.now();
    }

    void reviewKyc(KycStatus status, String note) {
        this.kycStatus = status;
        this.kycNote = note;
        this.kycUpdatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public String getName() {
        return name;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public String getPhone() {
        return phone;
    }

    public String getPanEncrypted() {
        return panEncrypted;
    }

    public String getMaskedPan() {
        return maskedPan;
    }

    public PanCheck getPanCheck() {
        return panCheck;
    }

    public String getAadhaarLast4() {
        return aadhaarLast4;
    }

    public String getAddressLine1() {
        return addressLine1;
    }

    public String getAddressLine2() {
        return addressLine2;
    }

    public String getCity() {
        return city;
    }

    public String getState() {
        return state;
    }

    public String getPincode() {
        return pincode;
    }

    public KycStatus getKycStatus() {
        return kycStatus;
    }

    public String getKycNote() {
        return kycNote;
    }

    public Instant getKycUpdatedAt() {
        return kycUpdatedAt;
    }
}
