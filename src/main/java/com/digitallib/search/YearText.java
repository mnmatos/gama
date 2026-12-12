package com.digitallib.search;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a year written the way catalogue records write them, including the loose forms:
 * <ul>
 *   <li>"1964", "[1964]": the year</li>
 *   <li>"[195-]": some year in the 1950s (1950–1959)</li>
 *   <li>"[19--]": some year in the 1900s (1900–1999)</li>
 *   <li>"1950-1955", "1950/1955", "entre 1950 e 1955": some year in that run</li>
 *   <li>"[1964?]", "[195-?]", "ca. 1964", "c. 1964": as above, marked approximate</li>
 * </ul>
 * Brackets (a date supplied by the cataloguer) do not change the span.
 */
public final class YearText {

    private static final Pattern UNCERTAIN = Pattern.compile("\\?|\\bc(?:a|irca)?\\.|\\bcirca\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern RANGE = Pattern.compile("(?<!\\d)(\\d{4})\\s*(?:-|–|—|/|\\ba\\b|\\be\\b)\\s*(\\d{4})(?!\\d)");
    private static final Pattern CENTURY = Pattern.compile("(?<!\\d)(\\d{2})[-_xX?]{2}(?![\\d])");
    private static final Pattern DECADE = Pattern.compile("(?<!\\d)(\\d{3})[-_xX?](?![\\d-])");
    private static final Pattern YEAR = Pattern.compile("(?<!\\d)(\\d{4})(?!\\d)");
    private static final Pattern SHORT_YEAR = Pattern.compile("\\[?\\s*(\\d{3})\\s*\\]?");

    private YearText() {
    }

    /** What the text covers; {@code approximate} is added to any uncertainty the text itself shows. Empty when no year can be read. */
    public static Optional<DateSpan> parse(String text, boolean approximate) {
        if (text == null || text.isBlank()) return Optional.empty();
        String s = text.trim();
        boolean approx = approximate || UNCERTAIN.matcher(s).find();
        Matcher m;
        if ((m = RANGE.matcher(s)).find()) {
            return Optional.of(DateSpan.ofYears(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), approx));
        }
        if ((m = YEAR.matcher(s)).find()) {
            return Optional.of(DateSpan.ofYear(Integer.parseInt(m.group(1)), approx));
        }
        if ((m = DECADE.matcher(s)).find()) {
            return Optional.of(DateSpan.ofDecade(Integer.parseInt(m.group(1)), approx));
        }
        if ((m = CENTURY.matcher(s)).find()) {
            return Optional.of(DateSpan.ofCentury(Integer.parseInt(m.group(1)), approx));
        }
        if ((m = SHORT_YEAR.matcher(s)).matches()) {
            return Optional.of(DateSpan.ofYear(Integer.parseInt(m.group(1)), approx)); // a three-digit year, e.g. "987"
        }
        return Optional.empty();
    }
}
