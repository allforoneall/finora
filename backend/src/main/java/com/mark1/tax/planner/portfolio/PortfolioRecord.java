package com.mark1.tax.planner.portfolio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** {@code data} is the portfolio JSON sealed with the user's own data key. */
@Entity
@Table(name = "portfolio")
public class PortfolioRecord {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false)
    private String data;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PortfolioRecord() {
    }

    public PortfolioRecord(Long userId, String data) {
        this.userId = userId;
        update(data);
    }

    public void update(String data) {
        this.data = data;
        this.updatedAt = Instant.now();
    }

    public Long getUserId() {
        return userId;
    }

    public String getData() {
        return data;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
