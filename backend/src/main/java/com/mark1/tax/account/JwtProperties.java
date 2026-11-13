package com.mark1.tax.account;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "mark1.jwt")
public record JwtProperties(String secret, Duration validity) {

    public JwtProperties {
        if (validity == null) {
            validity = Duration.ofDays(7);
        }
    }
}
