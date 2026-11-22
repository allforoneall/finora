package com.mark1.tax.otp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** No SMS provider yet. With {@code mark1.otp.log-codes=true} (local development only) messages go to the log. */
@Component
public class UnconfiguredSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(UnconfiguredSmsSender.class);

    private final boolean logCodes;

    public UnconfiguredSmsSender(@Value("${mark1.otp.log-codes:false}") boolean logCodes) {
        this.logCodes = logCodes;
    }

    @Override
    public boolean available() {
        return logCodes;
    }

    @Override
    public void send(String e164, String message) {
        if (logCodes) {
            log.warn("DEV ONLY, SMS not sent. To {}: {}", e164, message);
        }
    }
}
