package com.mark1.tax.privacy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "consent")
public class Consent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ConsentPurpose purpose;

    @Column(nullable = false)
    private boolean granted;

    @Column(name = "policy_version", nullable = false)
    private String policyVersion;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Consent() {
    }

    public Consent(Long userId, ConsentPurpose purpose) {
        this.userId = userId;
        this.purpose = purpose;
    }

    void set(boolean granted, String policyVersion) {
        this.granted = granted;
        this.policyVersion = policyVersion;
        this.updatedAt = Instant.now();
    }

    public ConsentPurpose getPurpose() {
        return purpose;
    }

    public boolean isGranted() {
        return granted;
    }

    public String getPolicyVersion() {
        return policyVersion;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
