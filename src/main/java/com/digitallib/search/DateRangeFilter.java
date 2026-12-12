package com.digitallib.search;

import com.digitallib.model.Documento;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Keeps documents whose date (in {@code field}) falls between {@code from} and {@code to}.
 * Either bound may be null for an open range. Both bounds are spans, so "1960"–"1969" means
 * 01/01/1960–31/12/1969.
 *
 * @param includeApproximate keep dates marked as uncertain ("c. 1964")
 * @param includePartial     a year- or month-only date counts when it overlaps the range; when
 *                           false it must lie wholly inside it
 * @param includeUndated     also keep documents with no date
 * @param onlyUndated        keep only documents with no date; the bounds are then ignored
 */
public record DateRangeFilter(DateField field, DateSpan from, DateSpan to,
                              boolean includeApproximate, boolean includePartial,
                              boolean includeUndated, boolean onlyUndated) implements Predicate<Documento> {

    public static DateRangeFilter between(DateSpan from, DateSpan to) {
        return new DateRangeFilter(DateField.DOCUMENT_DATE, from, to, true, true, false, false);
    }

    public static DateRangeFilter undatedOnly() {
        return new DateRangeFilter(DateField.DOCUMENT_DATE, null, null, true, true, true, true);
    }

    @Override
    public boolean test(Documento documento) {
        DateSpan span = field.spanOf(documento);
        if (onlyUndated) return span == null;
        // with no range there is nothing for an undated document to fall outside of
        if (span == null) return includeUndated || (from == null && to == null);
        if (span.approximate() && !includeApproximate) return false;
        LocalDate lo = from == null ? LocalDate.MIN : from.start();
        LocalDate hi = to == null ? LocalDate.MAX : to.end();
        return includePartial
                ? !span.start().isAfter(hi) && !span.end().isBefore(lo)
                : !span.start().isBefore(lo) && !span.end().isAfter(hi);
    }

    /**
     * True when the filter keeps every document: no bounds, not "only undated", and approximate
     * dates kept. Unchecking "approximate" with no bounds is still a filter.
     */
    public boolean keepsEverything() {
        return !onlyUndated && from == null && to == null && includeApproximate;
    }

    /** Short text for the filter's tag, e.g. "Data 1960–1969" or "Data até 05/1966 · sem datas incertas". */
    public String describe() {
        if (onlyUndated) return "Sem data";
        String range;
        if (from != null && to != null) {
            range = from.formatPlain().equals(to.formatPlain())
                    ? from.formatPlain()
                    : from.formatPlain() + "–" + to.formatPlain();
        } else if (from != null) {
            range = "desde " + from.formatPlain();
        } else if (to != null) {
            range = "até " + to.formatPlain();
        } else {
            range = null; // no bounds: only the options below filter
        }
        List<String> notes = new ArrayList<>();
        if (!includeApproximate) notes.add("sem datas incertas");
        if (range != null && !includePartial) notes.add("só datas dentro do intervalo");
        if (range != null && includeUndated) notes.add("inclui sem data");
        String label = DateField.DOCUMENT_DATE.equals(field) ? "Data" : field.label();
        if (range == null) return label + ": " + (notes.isEmpty() ? "qualquer" : String.join(" · ", notes));
        return label + " " + range + (notes.isEmpty() ? "" : " · " + String.join(" · ", notes));
    }
}
