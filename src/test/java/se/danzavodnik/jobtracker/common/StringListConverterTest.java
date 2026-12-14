package se.danzavodnik.jobtracker.common;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StringListConverterTest {

    private final StringListConverter converter = new StringListConverter();

    @Test
    void roundTrip() {
        String column = converter.convertToDatabaseColumn(List.of("AvNB_uwa_6n6", "CifL_Rzy_Mku"));

        assertThat(column).isEqualTo("AvNB_uwa_6n6,CifL_Rzy_Mku");
        assertThat(converter.convertToEntityAttribute(column)).containsExactly("AvNB_uwa_6n6", "CifL_Rzy_Mku");
    }

    @Test
    void emptyListIsStoredAsNull_andNullIsReadAsEmptyList() {
        assertThat(converter.convertToDatabaseColumn(List.of())).isNull();
        assertThat(converter.convertToDatabaseColumn(null)).isNull();
        assertThat(converter.convertToEntityAttribute(null)).isEmpty();
        assertThat(converter.convertToEntityAttribute("")).isEmpty();
    }
}
