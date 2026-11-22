package com.mark1.tax.account;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.stereotype.Component;

/**
 * Stores a column as {@code enc:} + AES-GCM ciphertext under the master key. Values written before encryption was
 * added have no prefix and are read as they are; {@link LegacyPiiEncryptor} encrypts them at startup.
 */
@Component
@Converter
public class EncryptedStringConverter implements AttributeConverter<String, String> {

    static final String PREFIX = "enc:";

    private final PiiCipher cipher;

    public EncryptedStringConverter(PiiCipher cipher) {
        this.cipher = cipher;
    }

    @Override
    public String convertToDatabaseColumn(String value) {
        return value == null ? null : PREFIX + cipher.encrypt(value);
    }

    @Override
    public String convertToEntityAttribute(String stored) {
        if (stored == null) {
            return null;
        }
        return stored.startsWith(PREFIX) ? cipher.decrypt(stored.substring(PREFIX.length())) : stored;
    }
}
