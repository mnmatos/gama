package com.digitallib;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import static org.junit.jupiter.api.Assertions.*;

class EntityFormDateFormatTest {

    @Test
    void parsesValidDatesAndRejectsImpossibleOnes() {
        assertEquals(LocalDate.of(2024, 2, 29), LocalDate.parse("29/02/2024", EntityFormController.DATE_FORMAT));
        assertEquals(LocalDate.of(1850, 3, 2), LocalDate.parse("02/03/1850", EntityFormController.DATE_FORMAT));
        assertEquals("02/03/1850", EntityFormController.DATE_FORMAT.format(LocalDate.of(1850, 3, 2)));

        assertThrows(DateTimeParseException.class, () -> LocalDate.parse("31/02/2024", EntityFormController.DATE_FORMAT));
        assertThrows(DateTimeParseException.class, () -> LocalDate.parse("29/02/2023", EntityFormController.DATE_FORMAT));
        assertThrows(DateTimeParseException.class, () -> LocalDate.parse("12/13/2020", EntityFormController.DATE_FORMAT));
    }
}
