package org.example.model;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.math.BigDecimal;

@Converter
public class PriceConverter implements AttributeConverter<BigDecimal, Integer> {

    @Override
    public Integer convertToDatabaseColumn(BigDecimal attribute) {
        // BigDecimal("19.99") -> 1999 (копійки)
        return attribute == null ? null : attribute.movePointRight(2).intValue();
    }

    @Override
    public BigDecimal convertToEntityAttribute(Integer dbData) {
        // 1999 -> BigDecimal("19.99")
        return dbData == null ? null : BigDecimal.valueOf(dbData).movePointLeft(2);
    }
}