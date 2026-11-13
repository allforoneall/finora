package com.mark1.tax.profile;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "tax_profile")
public class SavedProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "tax_year", nullable = false)
    private String taxYear;

    @Column(name = "profile_json", nullable = false)
    private String profileJson;

    @Column(name = "masked_pan")
    private String maskedPan;

    @Column(name = "employer")
    private String employer;

    @Column(name = "source", nullable = false)
    private String source;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "extracted_json")
    private String extractedJson;

    private String layout;

    protected SavedProfile() {
    }

    public SavedProfile(Long userId, String taxYear) {
        this.userId = userId;
        this.taxYear = taxYear;
    }

    public void update(String profileJson, String source, String maskedPan, String employer) {
        this.profileJson = profileJson;
        this.source = source;
        if (maskedPan != null) {
            this.maskedPan = maskedPan;
        }
        if (employer != null) {
            this.employer = employer;
        }
        this.updatedAt = Instant.now();
    }

    void extracted(String extractedJson, String layout) {
        this.extractedJson = extractedJson;
        this.layout = layout;
    }

    void reviewed() {
        this.extractedJson = null;
    }

    public String getExtractedJson() {
        return extractedJson;
    }

    public String getLayout() {
        return layout;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getTaxYear() {
        return taxYear;
    }

    public String getProfileJson() {
        return profileJson;
    }

    public String getMaskedPan() {
        return maskedPan;
    }

    public String getEmployer() {
        return employer;
    }

    public String getSource() {
        return source;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
