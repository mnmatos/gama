package com.digitallib.search;

import com.digitallib.model.DataDocumento;
import com.digitallib.model.Documento;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * A date of a document that the date filter can work on. Each field turns its stored value,
 * however precise, into a {@link DateSpan}.
 *
 * <p>Only the document date is offered today. To let users filter on another date, add an
 * implementation here and list it in {@link #ALL}; the date filter and its popup work on any of them.
 */
public interface DateField {

    /** Name shown to the user. */
    String label();

    /** The document's date in this field, or null when it has none. */
    DateSpan spanOf(Documento documento);

    DateField DOCUMENT_DATE = new DocumentDate();

    List<DateField> ALL = List.of(DOCUMENT_DATE);

    /**
     * {@code data_documento} (year, optional month and day, "data incerta" flag), else the legacy {@code data}.
     * The year may be loose, as {@link YearText} reads it: "[195-]" covers 1950–1959.
     */
    final class DocumentDate implements DateField {

        private DocumentDate() {
        }

        @Override
        public String label() {
            return "Data do documento";
        }

        @Override
        public DateSpan spanOf(Documento documento) {
            DataDocumento data = documento.getDataDocumento();
            if (data != null) {
                Optional<DateSpan> year = YearText.parse(data.getAno(), data.isDataIncerta());
                if (year.isPresent()) {
                    DateSpan y = year.get();
                    // month and day only refine a single known year, not "[195-]"
                    return y.precision() == DateSpan.Precision.YEAR
                            ? span(y.startYear(), data.getMes(), data.getDia(), y.approximate())
                            : y;
                }
            }
            LocalDate legacy = documento.getData();
            return legacy == null ? null : DateSpan.ofDay(legacy, false);
        }

        /** As precise as the recorded parts allow: an impossible day falls back to the month, a bad month to the year. */
        private static DateSpan span(int year, Integer month, Integer day, boolean approximate) {
            if (month == null || month < 1 || month > 12) return DateSpan.ofYear(year, approximate);
            if (day != null) {
                try {
                    return DateSpan.ofDay(LocalDate.of(year, month, day), approximate);
                } catch (DateTimeException ignored) {
                    // e.g. 31/02: keep the month
                }
            }
            return DateSpan.ofMonth(year, month, approximate);
        }
    }
}
