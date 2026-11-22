package com.mark1.tax.formats;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * How one uploaded Form 16 was classified. {@code firstCase} is the case at upload; {@code formatCase} changes when
 * a Case 3 upload's layout is later learned. Only captions are kept, never the PDF, names, PANs or amounts.
 */
@Entity
@Table(name = "form16_upload")
public class UploadedForm16 {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "tax_year", nullable = false)
    private String taxYear;

    @Column(name = "format_case", nullable = false)
    private String formatCase;

    @Column(name = "first_case", nullable = false)
    private String firstCase;

    @Column(name = "format_id")
    private Long formatId;

    @Column(nullable = false)
    private String layout;

    @Column(name = "read_status", nullable = false)
    private String readStatus;

    private String signature;

    @Column(name = "captions_json")
    private String captionsJson;

    @Column(nullable = false)
    private boolean learnable;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "reclassified_at")
    private Instant reclassifiedAt;

    protected UploadedForm16() {
    }

    UploadedForm16(Long userId, String taxYear, String formatCase, Long formatId, String layout, String readStatus,
                   String signature, String captionsJson, boolean learnable) {
        this.userId = userId;
        this.taxYear = taxYear;
        this.formatCase = formatCase;
        this.firstCase = formatCase;
        this.formatId = formatId;
        this.layout = layout;
        this.readStatus = readStatus;
        this.signature = signature;
        this.captionsJson = captionsJson;
        this.learnable = learnable;
        this.createdAt = Instant.now();
    }

    void reclassify(Form16Format format) {
        this.formatCase = com.mark1.tax.form16.Form16Case.of(format.getCaseNumber());
        this.formatId = format.getId();
        this.reclassifiedAt = Instant.now();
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

    public String getFormatCase() {
        return formatCase;
    }

    public String getFirstCase() {
        return firstCase;
    }

    public Long getFormatId() {
        return formatId;
    }

    public String getLayout() {
        return layout;
    }

    public String getReadStatus() {
        return readStatus;
    }

    public String getSignature() {
        return signature;
    }

    public String getCaptionsJson() {
        return captionsJson;
    }

    public boolean isLearnable() {
        return learnable;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getReclassifiedAt() {
        return reclassifiedAt;
    }
}
