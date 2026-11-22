package com.mark1.tax.formats;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** A Form 16 layout learned from Case 3 uploads, read as Case {@code caseNumber} from then on. */
@Entity
@Table(name = "form16_format")
public class Form16Format {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "case_number", nullable = false)
    private int caseNumber;

    @Column(nullable = false)
    private String signature;

    @Column(name = "captions_json", nullable = false)
    private String captionsJson;

    @Column(name = "sample_count", nullable = false)
    private int sampleCount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Form16Format() {
    }

    Form16Format(int caseNumber, String signature, String captionsJson) {
        this.caseNumber = caseNumber;
        this.signature = signature;
        this.captionsJson = captionsJson;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    void addSamples(int count) {
        sampleCount += count;
        updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public int getCaseNumber() {
        return caseNumber;
    }

    public String getSignature() {
        return signature;
    }

    public String getCaptionsJson() {
        return captionsJson;
    }

    public int getSampleCount() {
        return sampleCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
