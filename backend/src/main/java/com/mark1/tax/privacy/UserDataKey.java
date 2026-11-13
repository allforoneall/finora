package com.mark1.tax.privacy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "user_data_key")
public class UserDataKey {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "wrapped_key", nullable = false)
    private String wrappedKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected UserDataKey() {
    }

    public UserDataKey(Long userId, String wrappedKey) {
        this.userId = userId;
        this.wrappedKey = wrappedKey;
        this.createdAt = Instant.now();
    }

    public Long getUserId() {
        return userId;
    }

    public String getWrappedKey() {
        return wrappedKey;
    }
}
