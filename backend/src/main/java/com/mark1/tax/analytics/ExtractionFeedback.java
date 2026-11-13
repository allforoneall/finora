package com.mark1.tax.analytics;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "extraction_feedback")
public class ExtractionFeedback {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String source;

    @Column(nullable = false)
    private String field;

    @Column(name = "extracted_value")
    private String extractedValue;

    @Column(name = "confirmed_value")
    private String confirmedValue;

    @Column(nullable = false)
    private boolean corrected;

    private String layout;

    @Column(name = "tax_year")
    private String taxYear;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ExtractionFeedback() {
    }

    public ExtractionFeedback(String source, String field, String extractedValue, String confirmedValue,
                              boolean corrected, String layout, String taxYear) {
        this.source = source;
        this.field = field;
        this.extractedValue = truncate(extractedValue);
        this.confirmedValue = truncate(confirmedValue);
        this.corrected = corrected;
        this.layout = layout;
        this.taxYear = taxYear;
        this.createdAt = Instant.now();
    }

    private static String truncate(String value) {
        return value == null || value.length() <= 100 ? value : value.substring(0, 100);
    }

    public String getSource() {
        return source;
    }

    public String getField() {
        return field;
    }

    public boolean isCorrected() {
        return corrected;
    }
}
