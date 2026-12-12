package com.digitallib.search;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a date typed by the user as "aaaa", "mm/aaaa" or "dd/mm/aaaa" ("-" and "." also separate),
 * or as a decade or century in catalogue form: "195-" (1950–1959), "19--" (1900–1999).
 */
public final class DateInput {

    private static final Pattern YEAR = Pattern.compile("(\\d{3,4})");
    private static final Pattern MONTH = Pattern.compile("(\\d{1,2})[/.-](\\d{3,4})");
    private static final Pattern LOOSE = Pattern.compile("\\[?\\d{2,3}-{1,2}\\]?");
    private static final Pattern DAY = Pattern.compile("(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{3,4})");

    private DateInput() {
    }

    /** The span the text names, or empty when the text is blank or not a valid date. */
    public static Optional<DateSpan> parse(String text) {
        if (text == null) return Optional.empty();
        String s = text.trim();
        try {
            Matcher m;
            if ((m = YEAR.matcher(s)).matches()) {
                return Optional.of(DateSpan.ofYear(Integer.parseInt(m.group(1)), false));
            }
            if (LOOSE.matcher(s).matches()) {
                return YearText.parse(s, false);
            }
            if ((m = MONTH.matcher(s)).matches()) {
                return Optional.of(DateSpan.ofMonth(Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)), false));
            }
            if ((m = DAY.matcher(s)).matches()) {
                LocalDate day = LocalDate.of(Integer.parseInt(m.group(3)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
                return Optional.of(DateSpan.ofDay(day, false));
            }
        } catch (DateTimeException e) {
            return Optional.empty(); // 13/1964, 31/02/1964…
        }
        return Optional.empty();
    }
}
