package ma.ensaj.proptech.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.math.BigDecimal;

/** Les colonnes booléennes du schéma Oracle utilisent NUMBER(1). */
@Converter(autoApply = true)
public class OracleBooleanConverter implements AttributeConverter<Boolean, BigDecimal> {

    @Override
    public BigDecimal convertToDatabaseColumn(Boolean value) {
        if (value == null) {
            return null;
        }
        return value ? BigDecimal.ONE : BigDecimal.ZERO;
    }

    @Override
    public Boolean convertToEntityAttribute(BigDecimal value) {
        return value == null ? null : value.signum() != 0;
    }
}
