package com.mark1.tax.training;

import org.bson.Document;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;

import java.time.Instant;

/**
 * One user's Form 16 for one year, kept in MongoDB for improving the parser.
 * {@code userId} is {@code app_user.id} in PostgreSQL, where the user's data key and consent live.
 */
@org.springframework.data.mongodb.core.mapping.Document("form16_training")
@CompoundIndex(name = "user_year", def = "{'userId': 1, 'taxYear': 1}", unique = true)
public class Form16Training {

    @Id
    private String id;

    private Long userId;

    private String taxYear;

    private String layout;

    private int sizeBytes;

    /** The unlocked PDF, sealed with the owner's data key. */
    private String encryptedPdf;

    /** Parser output without identity fields; safe to query and aggregate. */
    private Document extracted;

    /** Names, PANs, TAN and certificate number from the parser output, sealed with the owner's data key. */
    private String encryptedIdentity;

    /** The profile the user saved after reviewing the extraction; null until they do. */
    private Document confirmed;

    private Instant confirmedAt;

    private Instant createdAt;

    @Indexed(name = "expires_at_ttl", expireAfter = "0s")
    private Instant expiresAt;

    protected Form16Training() {
    }

    Form16Training(Long userId, String taxYear) {
        this.userId = userId;
        this.taxYear = taxYear;
    }

    void replace(String encryptedPdf, int sizeBytes, String layout, Document extracted, String encryptedIdentity,
                 Instant expiresAt) {
        this.encryptedPdf = encryptedPdf;
        this.sizeBytes = sizeBytes;
        this.layout = layout;
        this.extracted = extracted;
        this.encryptedIdentity = encryptedIdentity;
        this.confirmed = null;
        this.confirmedAt = null;
        this.createdAt = Instant.now();
        this.expiresAt = expiresAt;
    }

    void confirm(Document profile) {
        this.confirmed = profile;
        this.confirmedAt = Instant.now();
    }

    public String getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getTaxYear() {
        return taxYear;
    }

    public String getLayout() {
        return layout;
    }

    public int getSizeBytes() {
        return sizeBytes;
    }

    public String getEncryptedPdf() {
        return encryptedPdf;
    }

    public Document getExtracted() {
        return extracted;
    }

    public String getEncryptedIdentity() {
        return encryptedIdentity;
    }

    public Document getConfirmed() {
        return confirmed;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
