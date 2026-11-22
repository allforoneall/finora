package com.mark1.tax.planner.portfolio;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mark1.tax.privacy.UserKeyService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

/** Stores each user's portfolio encrypted under their own data key, which is deleted with the account. */
@Service
public class PortfolioService {

    private final PortfolioRepository portfolios;
    private final UserKeyService keys;
    private final ObjectMapper json;

    public PortfolioService(PortfolioRepository portfolios, UserKeyService keys, ObjectMapper json) {
        this.portfolios = portfolios;
        this.keys = keys;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public Stored get(Long userId) {
        return portfolios.findById(userId)
                .map(record -> new Stored(read(userId, record.getData()), record.getUpdatedAt()))
                .orElse(new Stored(Portfolio.empty(), null));
    }

    @Transactional
    public Stored save(Long userId, Portfolio portfolio) {
        String sealed = keys.encrypt(userId, write(portfolio));
        PortfolioRecord record = portfolios.findById(userId).orElse(null);
        if (record == null) {
            record = new PortfolioRecord(userId, sealed);
        } else {
            record.update(sealed);
        }
        PortfolioRecord saved = portfolios.save(record);
        return new Stored(portfolio, saved.getUpdatedAt());
    }

    private Portfolio read(Long userId, String sealed) {
        try {
            return json.readValue(keys.decrypt(userId, sealed), Portfolio.class);
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("Stored portfolio could not be read.", exception);
        }
    }

    private byte[] write(Portfolio portfolio) {
        try {
            return json.writeValueAsString(portfolio).getBytes(StandardCharsets.UTF_8);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Portfolio could not be written.", exception);
        }
    }

    /** {@code updatedAt} is null until the user saves a portfolio. */
    public record Stored(Portfolio portfolio, Instant updatedAt) {
    }
}
