package com.mark1.tax.account;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "mark1.admin")
public record AdminProperties(String tokenId, Duration tokenValidity) {

    public AdminProperties {
        if (tokenValidity == null) {
            tokenValidity = Duration.ofDays(365);
        }
    }

    public boolean enabled() {
        return tokenId != null && !tokenId.isBlank();
    }
}
