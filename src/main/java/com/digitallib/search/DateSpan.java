package com.digitallib.search;

import java.time.LocalDate;
import java.time.YearMonth;

/**
 * A date as precise as it was recorded, seen as the span of days it covers: a century
 * ("19--"), a decade ("195-"), a run of years ("1950–1955"), a year, a month or a single day.
 * "1964" covers 01/01/1964–31/12/1964 and "195-" covers 01/01/1950–31/12/1959, so a document
 * dated only loosely can still be placed in a range.
 */
public record DateSpan(LocalDate start, LocalDate end, Precision precision, boolean approximate) {

    public enum Precision { CENTURY, DECADE, YEARS, YEAR, MONTH, DAY }

    /** "19--": the century whose first two digits are {@code prefix} (19 → 1900–1999). */
    public static DateSpan ofCentury(int prefix, boolean approximate) {
        return new DateSpan(LocalDate.of(prefix * 100, 1, 1), LocalDate.of(prefix * 100 + 99, 12, 31), Precision.CENTURY, approximate);
    }

    /** "195-": the decade whose first three digits are {@code prefix} (195 → 1950–1959). */
    public static DateSpan ofDecade(int prefix, boolean approximate) {
        return new DateSpan(LocalDate.of(prefix * 10, 1, 1), LocalDate.of(prefix * 10 + 9, 12, 31), Precision.DECADE, approximate);
    }

    /** "1950–1955": from the start of {@code first} to the end of {@code last}, in either order. */
    public static DateSpan ofYears(int first, int last, boolean approximate) {
        if (first == last) return ofYear(first, approximate);
        int lo = Math.min(first, last), hi = Math.max(first, last);
        return new DateSpan(LocalDate.of(lo, 1, 1), LocalDate.of(hi, 12, 31), Precision.YEARS, approximate);
    }

    public static DateSpan ofYear(int year, boolean approximate) {
        return new DateSpan(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), Precision.YEAR, approximate);
    }

    public static DateSpan ofMonth(int year, int month, boolean approximate) {
        YearMonth ym = YearMonth.of(year, month);
        return new DateSpan(ym.atDay(1), ym.atEndOfMonth(), Precision.MONTH, approximate);
    }

    public static DateSpan ofDay(LocalDate day, boolean approximate) {
        return new DateSpan(day, day, Precision.DAY, approximate);
    }

    public int startYear() {
        return start.getYear();
    }

    public int endYear() {
        return end.getYear();
    }

    /** The date as it was recorded, without the approximate mark: "19--", "195-", "1950–1955", "1964", "05/1966" or "12/03/1962". */
    public String formatPlain() {
        return switch (precision) {
            case CENTURY -> start.getYear() / 100 + "--";
            case DECADE -> start.getYear() / 10 + "-";
            case YEARS -> start.getYear() + "–" + end.getYear();
            case YEAR -> String.valueOf(start.getYear());
            case MONTH -> String.format("%02d/%d", start.getMonthValue(), start.getYear());
            case DAY -> String.format("%02d/%02d/%d", start.getDayOfMonth(), start.getMonthValue(), start.getYear());
        };
    }

    /** As {@link #formatPlain()}, with "c." in front of an approximate date. */
    public String format() {
        return approximate ? "c. " + formatPlain() : formatPlain();
    }

    /** What the date covers, for a tooltip: "Década (1950–1959)", "Só o ano"… */
    public String describePrecision() {
        return switch (precision) {
            case CENTURY -> "Século (" + startYear() + "–" + endYear() + ")";
            case DECADE -> "Década (" + startYear() + "–" + endYear() + ")";
            case YEARS -> "Entre " + startYear() + " e " + endYear();
            case YEAR -> "Só o ano";
            case MONTH -> "Mês e ano";
            case DAY -> "Data completa";
        };
    }
}
