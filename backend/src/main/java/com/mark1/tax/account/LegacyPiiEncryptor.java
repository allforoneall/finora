package com.mark1.tax.account;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/** Encrypts KYC columns of rows written before they were stored encrypted. Does nothing once every row is done. */
@Component
public class LegacyPiiEncryptor implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LegacyPiiEncryptor.class);
    private static final List<String> COLUMNS = List.of("phone", "date_of_birth", "aadhaar_last4", "address_line1", "address_line2");

    private final JdbcTemplate jdbc;
    private final EncryptedStringConverter converter;

    public LegacyPiiEncryptor(JdbcTemplate jdbc, EncryptedStringConverter converter) {
        this.jdbc = jdbc;
        this.converter = converter;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        int updated = 0;
        for (String column : COLUMNS) {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "select id, " + column + " as v from app_user where " + column + " is not null and " + column + " not like 'enc:%'");
            for (Map<String, Object> row : rows) {
                String plain = String.valueOf(row.get("v"));
                jdbc.update("update app_user set " + column + " = ? where id = ?", converter.convertToDatabaseColumn(plain), row.get("id"));
                updated++;
            }
        }
        if (updated > 0) {
            log.info("Encrypted {} KYC values that were stored before encryption at rest was added.", updated);
        }
    }
}
