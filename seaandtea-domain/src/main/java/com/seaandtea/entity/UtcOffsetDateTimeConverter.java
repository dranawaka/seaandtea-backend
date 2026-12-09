package com.seaandtea.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Stores {@link OffsetDateTime} as a timezone-less timestamp holding the UTC clock time.
 * The users table uses TIMESTAMP WITHOUT TIME ZONE, so the offset is normalized here
 * instead of changing the column type.
 */
@Converter
public class UtcOffsetDateTimeConverter implements AttributeConverter<OffsetDateTime, LocalDateTime> {

    @Override
    public LocalDateTime convertToDatabaseColumn(OffsetDateTime attribute) {
        if (attribute == null) {
            return null;
        }
        return attribute.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    @Override
    public OffsetDateTime convertToEntityAttribute(LocalDateTime dbData) {
        if (dbData == null) {
            return null;
        }
        return dbData.atOffset(ZoneOffset.UTC);
    }
}
