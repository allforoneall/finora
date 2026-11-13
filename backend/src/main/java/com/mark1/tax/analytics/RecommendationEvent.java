package com.mark1.tax.analytics;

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
@Table(name = "recommendation_event")
public class RecommendationEvent {

    public enum Action { SHOWN, DISMISSED, ACTED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "recommendation_id", nullable = false)
    private String recommendationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Action action;

    @Column(name = "tax_year", nullable = false)
    private String taxYear;

    @Column(name = "income_band")
    private String incomeBand;

    @Column(name = "age_group")
    private String ageGroup;

    private String regime;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected RecommendationEvent() {
    }

    public RecommendationEvent(String recommendationId, Action action, String taxYear, String incomeBand,
                               String ageGroup, String regime) {
        this.recommendationId = recommendationId;
        this.action = action;
        this.taxYear = taxYear;
        this.incomeBand = incomeBand;
        this.ageGroup = ageGroup;
        this.regime = regime;
        this.createdAt = Instant.now();
    }
}
