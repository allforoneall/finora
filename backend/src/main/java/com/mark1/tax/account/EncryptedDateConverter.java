package com.mark1.tax.account;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** A date stored as encrypted ISO text; see {@link EncryptedStringConverter}. */
@Component
@Converter
public class EncryptedDateConverter implements AttributeConverter<LocalDate, String> {

    private final EncryptedStringConverter strings;

    public EncryptedDateConverter(EncryptedStringConverter strings) {
        this.strings = strings;
    }

    @Override
    public String convertToDatabaseColumn(LocalDate value) {
        return value == null ? null : strings.convertToDatabaseColumn(value.toString());
    }

    @Override
    public LocalDate convertToEntityAttribute(String stored) {
        String plain = strings.convertToEntityAttribute(stored);
        return plain == null ? null : LocalDate.parse(plain.trim().substring(0, 10));
    }
}
