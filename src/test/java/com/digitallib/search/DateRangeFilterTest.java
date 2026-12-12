package com.digitallib.search;

import com.digitallib.model.DataDocumento;
import com.digitallib.model.Documento;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class DateRangeFilterTest {

    private static Documento doc(Integer dia, Integer mes, String ano, boolean incerta) {
        Documento d = new Documento();
        DataDocumento data = new DataDocumento(dia, mes, ano);
        data.setDataIncerta(incerta);
        d.setDataDocumento(data);
        return d;
    }

    private static DateSpan parse(String s) {
        return DateInput.parse(s).orElseThrow();
    }

    @Test
    void documentDateKeepsTheRecordedPrecision() {
        DateField f = DateField.DOCUMENT_DATE;
        assertEquals("1964", f.spanOf(doc(null, null, "1964", false)).format());
        assertEquals("05/1966", f.spanOf(doc(null, 5, "1966", false)).format());
        assertEquals("12/03/1962", f.spanOf(doc(12, 3, "1962", false)).format());
        assertEquals("c. 1968", f.spanOf(doc(null, null, "1968", true)).format());
        // An impossible day keeps the month; a bad month keeps the year; text around the year is ignored
        assertEquals("02/1964", f.spanOf(doc(31, 2, "1964", false)).format());
        assertEquals("1964", f.spanOf(doc(1, 13, "1964", false)).format());
        assertEquals("1964", f.spanOf(doc(null, null, "[1964]", false)).format());
        assertEquals("c. 1964", f.spanOf(doc(null, null, "[1964?]", false)).format());
        assertNull(f.spanOf(doc(null, null, "", false)));
        assertNull(f.spanOf(new Documento()));
    }

    @Test
    void looseYearsCoverTheWholeDecadeCenturyOrRun() {
        DateField f = DateField.DOCUMENT_DATE;
        DateSpan decade = f.spanOf(doc(null, null, "[195-]", false));
        assertEquals(LocalDate.of(1950, 1, 1), decade.start());
        assertEquals(LocalDate.of(1959, 12, 31), decade.end());
        assertEquals("195-", decade.format());
        assertFalse(decade.approximate());

        assertEquals("c. 195-", f.spanOf(doc(null, null, "[195-?]", false)).format());
        assertEquals("c. 196-", f.spanOf(doc(null, null, "[196?]", false)).format());
        DateSpan century = f.spanOf(doc(null, null, "[19--]", false));
        assertEquals(LocalDate.of(1900, 1, 1), century.start());
        assertEquals(LocalDate.of(1999, 12, 31), century.end());
        assertEquals("19--", century.format());
        assertEquals("1950–1955", f.spanOf(doc(null, null, "1950-1955", false)).format());
        assertEquals("1950–1955", f.spanOf(doc(null, null, "[entre 1950 e 1955]", false)).format());
        assertEquals("c. 1964", f.spanOf(doc(null, null, "ca. 1964", false)).format());
        // a month means nothing without a single year
        assertEquals("195-", f.spanOf(doc(3, 5, "[195-]", false)).format());
    }

    @Test
    void aDecadeMatchesRangesItTouchesOrLiesIn() {
        Documento d = doc(null, null, "[195-]", false);
        assertTrue(DateRangeFilter.between(parse("1950"), parse("1959")).test(d));
        assertTrue(DateRangeFilter.between(parse("1955"), parse("1955")).test(d), "touches 1955");
        assertTrue(DateRangeFilter.between(parse("1940"), parse("1950")).test(d), "touches 1950");
        assertFalse(DateRangeFilter.between(parse("1960"), parse("1969")).test(d));
        assertFalse(DateRangeFilter.between(null, parse("1949")).test(d));

        DateRangeFilter onlyInside = new DateRangeFilter(DateField.DOCUMENT_DATE, parse("1955"), parse("1965"),
                true, false, false, false);
        assertFalse(onlyInside.test(d), "not wholly inside 1955–1965");
        DateRangeFilter decadeInside = new DateRangeFilter(DateField.DOCUMENT_DATE, parse("1950"), parse("1960"),
                true, false, false, false);
        assertTrue(decadeInside.test(d));
    }

    @Test
    void decadesCanBeTypedAsBounds() {
        assertEquals(LocalDate.of(1950, 1, 1), parse("195-").start());
        assertEquals(LocalDate.of(1959, 12, 31), parse("[195-]").end());
        assertEquals(LocalDate.of(1999, 12, 31), parse("19--").end());
        assertTrue(DateInput.parse("195--").isEmpty());
    }

    @Test
    void documentDateFallsBackToTheLegacyDate() {
        Documento d = new Documento();
        d.setData(LocalDate.of(1970, 4, 2));
        assertEquals("02/04/1970", DateField.DOCUMENT_DATE.spanOf(d).format());
    }

    @Test
    void inputAcceptsYearMonthOrDay() {
        assertEquals(LocalDate.of(1960, 1, 1), parse("1960").start());
        assertEquals(LocalDate.of(1960, 12, 31), parse(" 1960 ").end());
        assertEquals(LocalDate.of(1966, 2, 28), parse("2/1966").end());
        assertEquals(LocalDate.of(1962, 3, 12), parse("12-03-1962").start());
        assertTrue(DateInput.parse("31/02/1964").isEmpty());
        assertTrue(DateInput.parse("13/1964").isEmpty());
        assertTrue(DateInput.parse("abc").isEmpty());
        assertTrue(DateInput.parse("").isEmpty());
    }

    @Test
    void rangeCoversWholeYearsAtBothEnds() {
        DateRangeFilter sixties = DateRangeFilter.between(parse("1960"), parse("1969"));
        assertTrue(sixties.test(doc(1, 1, "1960", false)));
        assertTrue(sixties.test(doc(31, 12, "1969", false)));
        assertFalse(sixties.test(doc(31, 12, "1959", false)));
        assertFalse(sixties.test(doc(1, 1, "1970", false)));
        assertFalse(sixties.test(new Documento()));
    }

    @Test
    void partialDatesOverlapOrMustFitInside() {
        Documento yearOnly = doc(null, null, "1969", false);
        DateRangeFilter toJune = DateRangeFilter.between(parse("1960"), parse("06/1969"));
        assertTrue(toJune.test(yearOnly), "1969 overlaps 1960–06/1969");
        DateRangeFilter strict = new DateRangeFilter(DateField.DOCUMENT_DATE, parse("1960"), parse("06/1969"),
                true, false, false, false);
        assertFalse(strict.test(yearOnly), "the whole of 1969 is not inside the range");
        assertTrue(strict.test(doc(null, 5, "1969", false)));
    }

    @Test
    void openRangesApproximateAndUndated() {
        DateRangeFilter before = DateRangeFilter.between(null, parse("1965"));
        assertTrue(before.test(doc(null, null, "1800", false)));
        assertFalse(before.test(doc(null, null, "1966", false)));

        Documento uncertain = doc(null, null, "1964", true);
        assertTrue(DateRangeFilter.between(parse("1960"), parse("1969")).test(uncertain));
        DateRangeFilter certainOnly = new DateRangeFilter(DateField.DOCUMENT_DATE, parse("1960"), parse("1969"),
                false, true, false, false);
        assertFalse(certainOnly.test(uncertain));

        DateRangeFilter withUndated = new DateRangeFilter(DateField.DOCUMENT_DATE, parse("1960"), parse("1969"),
                true, true, true, false);
        assertTrue(withUndated.test(new Documento()));

        assertTrue(DateRangeFilter.undatedOnly().test(new Documento()));
        assertFalse(DateRangeFilter.undatedOnly().test(doc(null, null, "1964", false)));
    }

    @Test
    void describesItselfForTheFilterTag() {
        assertEquals("Data 1960–1969", DateRangeFilter.between(parse("1960"), parse("1969")).describe());
        assertEquals("Data 1964", DateRangeFilter.between(parse("1964"), parse("1964")).describe());
        assertEquals("Data até 05/1966", DateRangeFilter.between(null, parse("05/1966")).describe());
        assertEquals("Data desde 1960 · sem datas incertas", new DateRangeFilter(DateField.DOCUMENT_DATE,
                parse("1960"), null, false, true, false, false).describe());
        assertEquals("Sem data", DateRangeFilter.undatedOnly().describe());
    }

    @Test
    void withoutBoundsOnlyTheApproximateOptionFilters() {
        Documento exact = doc(null, null, "1964", false);
        Documento approx = doc(null, null, "1964", true);
        Documento undated = new Documento();

        DateRangeFilter all = DateRangeFilter.between(null, null);
        assertTrue(all.keepsEverything());
        assertTrue(all.test(exact) && all.test(approx) && all.test(undated));

        DateRangeFilter noApprox = new DateRangeFilter(DateField.DOCUMENT_DATE, null, null, false, true, false, false);
        assertFalse(noApprox.keepsEverything(), "kept so the popup doesn't drop it");
        assertTrue(noApprox.test(exact));
        assertFalse(noApprox.test(approx));
        assertTrue(noApprox.test(undated), "no range for it to fall outside");
        assertEquals("Data: sem datas incertas", noApprox.describe());

        assertFalse(DateRangeFilter.undatedOnly().keepsEverything());
        assertFalse(DateRangeFilter.between(parse("1960"), null).keepsEverything());
    }
}
