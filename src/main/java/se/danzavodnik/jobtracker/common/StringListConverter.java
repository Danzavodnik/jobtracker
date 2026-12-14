package se.danzavodnik.jobtracker.common;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.Arrays;
import java.util.List;

/**
 * Sparar en lista med id:n som en kommaseparerad text i en enda kolumn, t.ex. "AvNB_uwa_6n6,CifL_Rzy_Mku".
 * Fungerar eftersom id:na bara får innehålla bokstäver, siffror och understreck – aldrig komma.
 */
@Converter
public class StringListConverter implements AttributeConverter<List<String>, String> {

    @Override
    public String convertToDatabaseColumn(List<String> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        return String.join(",", values);
    }

    @Override
    public List<String> convertToEntityAttribute(String column) {
        if (column == null || column.isBlank()) {
            return List.of();
        }
        return Arrays.stream(column.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }
}
