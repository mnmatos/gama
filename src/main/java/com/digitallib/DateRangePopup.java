package com.digitallib;

import com.digitallib.model.Documento;
import com.digitallib.search.DateField;
import com.digitallib.search.DateInput;
import com.digitallib.search.DateRangeFilter;
import com.digitallib.search.DateSpan;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The date filter's popup: a per-year bar chart to click or drag a range on, From/To fields,
 * shortcuts and the options for imprecise dates. The count at the bottom updates as the range
 * changes. Nothing is applied until "Aplicar" (or Enter); closing it any other way discards the edit.
 */
class DateRangePopup {

    /** Wider date spans are grouped into buckets of this many years so the chart keeps ~80 bars at most. */
    private static final int[] BUCKET_SIZES = {1, 2, 5, 10, 25, 50, 100};
    private static final int MAX_BARS = 80;

    private final DateField field = DateField.DOCUMENT_DATE;
    private final List<Documento> candidates;
    private final Consumer<DateRangeFilter> onApply;
    private final Popup popup = new Popup();

    private final TextField fromField = new TextField();
    private final TextField toField = new TextField();
    private final CheckBox approximate = new CheckBox("Incluir datas aproximadas (c. 1964)");
    private final CheckBox partial = new CheckBox("Incluir datas parciais que tocam o intervalo (década, só ano ou mês)");
    private final CheckBox undated = new CheckBox("Incluir documentos sem data");
    private final ToggleButton onlyUndated = new ToggleButton("Apenas sem data");
    private final Label countLabel = new Label();
    private final Button applyButton = new Button("Aplicar");

    // Chart
    private int firstYear;
    private int bucketSize = 1;
    private final List<Region> bars = new ArrayList<>();
    private final HBox barBox = new HBox(2);
    private int dragAnchor = -1;

    /**
     * @param candidates the documents the other filters keep; the chart and the count are over these
     * @param current    the filter now applied, or null
     */
    DateRangePopup(List<Documento> candidates, DateRangeFilter current, Consumer<DateRangeFilter> onApply) {
        this.candidates = candidates;
        this.onApply = onApply;

        VBox root = new VBox(14);
        root.getStyleClass().add("popup-panel");
        root.getStylesheets().add(getClass().getResource("/com/digitallib/app.css").toExternalForm());
        root.setPadding(new Insets(16));
        root.setPrefWidth(520);

        Label title = new Label("Filtrar por " + field.label().toLowerCase());
        title.getStyleClass().add("popup-title");

        root.getChildren().addAll(title, shortcuts(), chart(), rangeFields(), options(), footer());
        popup.getContent().add(root);
        popup.setAutoHide(true);
        popup.setHideOnEscape(true);

        load(current);
        for (TextField f : List.of(fromField, toField)) {
            f.textProperty().addListener((obs, o, n) -> update());
            f.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER && !applyButton.isDisabled()) apply();
            });
        }
        for (CheckBox c : List.of(approximate, partial, undated)) c.selectedProperty().addListener((obs, o, n) -> update());
        onlyUndated.selectedProperty().addListener((obs, o, n) -> update());
        update();
    }

    void show(Node anchor) {
        Bounds b = anchor.localToScreen(anchor.getBoundsInLocal());
        popup.show(anchor, b.getMinX(), b.getMaxY() + 4);
        fromField.requestFocus();
    }

    // ── Layout ──────────────────────────────────────────────────────────────

    private Node shortcuts() {
        Button before = new Button("Antes de…");
        before.setOnAction(e -> {
            onlyUndated.setSelected(false);
            fromField.clear();
            toField.requestFocus();
        });
        Button after = new Button("Depois de…");
        after.setOnAction(e -> {
            onlyUndated.setSelected(false);
            toField.clear();
            fromField.requestFocus();
        });
        HBox box = new HBox(6, before, after, onlyUndated);
        box.getChildren().forEach(n -> n.getStyleClass().add("pill"));
        return box;
    }

    private Node chart() {
        List<DateSpan> spans = candidates.stream().map(field::spanOf).filter(s -> s != null).toList();
        if (spans.isEmpty()) {
            Label none = new Label("Nenhum documento com data entre os resultados atuais.");
            none.getStyleClass().add("muted");
            return none;
        }
        firstYear = spans.stream().mapToInt(DateSpan::startYear).min().orElseThrow();
        int lastYear = spans.stream().mapToInt(DateSpan::endYear).max().orElseThrow();
        for (int size : BUCKET_SIZES) {
            bucketSize = size;
            if ((lastYear - firstYear) / size + 1 <= MAX_BARS) break;
        }
        firstYear = Math.floorDiv(firstYear, bucketSize) * bucketSize;
        int n = (lastYear - firstYear) / bucketSize + 1;
        int[] counts = new int[n];
        // a loose date ("195-") counts in every bar it touches, as picking any of those bars keeps it
        for (DateSpan s : spans) {
            for (int b = (s.startYear() - firstYear) / bucketSize; b <= (s.endYear() - firstYear) / bucketSize; b++) counts[b]++;
        }
        int max = java.util.Arrays.stream(counts).max().orElse(1);

        barBox.setPrefHeight(90);
        barBox.setMinHeight(90);
        barBox.setAlignment(Pos.BOTTOM_LEFT);
        barBox.getStyleClass().add("year-chart");
        for (int i = 0; i < n; i++) {
            Region bar = new Region();
            bar.getStyleClass().add("year-bar");
            bar.setMaxHeight(Region.USE_PREF_SIZE);
            bar.setPrefHeight(counts[i] == 0 ? 0 : Math.max(3, 86.0 * counts[i] / max));
            StackPane slot = new StackPane(bar);
            slot.setAlignment(Pos.BOTTOM_CENTER);
            slot.setMinWidth(2);
            HBox.setHgrow(slot, Priority.ALWAYS);
            slot.setMaxWidth(Double.MAX_VALUE);
            Tooltip.install(slot, new Tooltip(bucketLabel(i) + ": " + counts[i] + (counts[i] == 1 ? " documento" : " documentos")));
            bars.add(bar);
            barBox.getChildren().add(slot);
        }
        barBox.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            dragAnchor = bucketAt(e.getX());
            selectBuckets(dragAnchor, dragAnchor);
        });
        barBox.addEventHandler(MouseEvent.MOUSE_DRAGGED, e -> {
            if (dragAnchor >= 0) selectBuckets(dragAnchor, bucketAt(e.getX()));
        });
        barBox.addEventHandler(MouseEvent.MOUSE_RELEASED, e -> dragAnchor = -1);

        HBox axis = new HBox();
        Label first = new Label(String.valueOf(firstYear));
        Label last = new Label(String.valueOf(firstYear + (n - 1) * bucketSize));
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        axis.getChildren().addAll(first, gap, last);
        axis.getStyleClass().add("muted");

        Label hint = new Label(bucketSize == 1
                ? "Clique numa barra para escolher um ano, ou arraste para um intervalo."
                : "Cada barra cobre " + bucketSize + " anos. Clique ou arraste para escolher.");
        hint.getStyleClass().addAll("muted", "small");
        return new VBox(3, barBox, axis, hint);
    }

    private Node rangeFields() {
        fromField.setPromptText("aaaa, mm/aaaa ou dd/mm/aaaa");
        toField.setPromptText("aaaa, mm/aaaa ou dd/mm/aaaa");
        fromField.setId("dateFrom");
        toField.setId("dateTo");
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(4);
        grid.add(new Label("De"), 0, 0);
        grid.add(new Label("Até"), 1, 0);
        grid.add(fromField, 0, 1);
        grid.add(toField, 1, 1);
        GridPane.setHgrow(fromField, Priority.ALWAYS);
        GridPane.setHgrow(toField, Priority.ALWAYS);
        Label hint = new Label("“1960” vale desde 01/01/1960; “1969” até 31/12/1969. Deixe um campo vazio para não ter limite.");
        hint.getStyleClass().addAll("muted", "small");
        hint.setWrapText(true);
        return new VBox(4, grid, hint);
    }

    private Node options() {
        Label legend = new Label("Datas imprecisas");
        legend.getStyleClass().add("subsection-header");
        return new VBox(6, legend, approximate, partial, undated);
    }

    private Node footer() {
        Button clear = new Button("Limpar");
        clear.setOnAction(e -> {
            popup.hide();
            onApply.accept(null);
        });
        applyButton.getStyleClass().add("accent");
        applyButton.setDefaultButton(true);
        applyButton.setOnAction(e -> apply());
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox box = new HBox(8, countLabel, gap, clear, applyButton);
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().add("popup-footer");
        return box;
    }

    // ── State ───────────────────────────────────────────────────────────────

    private void load(DateRangeFilter f) {
        boolean has = f != null;
        fromField.setText(has && f.from() != null ? f.from().formatPlain() : "");
        toField.setText(has && f.to() != null ? f.to().formatPlain() : "");
        approximate.setSelected(!has || f.includeApproximate());
        partial.setSelected(!has || f.includePartial());
        undated.setSelected(has && f.includeUndated() && !f.onlyUndated());
        onlyUndated.setSelected(has && f.onlyUndated());
    }

    /** The filter the popup now describes; empty when a field can't be read. */
    private Optional<DateRangeFilter> draft() {
        if (onlyUndated.isSelected()) return Optional.of(DateRangeFilter.undatedOnly());
        String fromText = fromField.getText().trim();
        String toText = toField.getText().trim();
        Optional<DateSpan> from = DateInput.parse(fromText);
        Optional<DateSpan> to = DateInput.parse(toText);
        if ((!fromText.isEmpty() && from.isEmpty()) || (!toText.isEmpty() && to.isEmpty())) return Optional.empty();
        if (from.isPresent() && to.isPresent() && from.get().start().isAfter(to.get().end())) return Optional.empty();
        return Optional.of(new DateRangeFilter(field, from.orElse(null), to.orElse(null),
                approximate.isSelected(), partial.isSelected(), undated.isSelected(), false));
    }

    private void update() {
        boolean undatedOnly = onlyUndated.isSelected();
        for (Node n : List.of(fromField, toField, approximate, partial, undated)) n.setDisable(undatedOnly);
        markInvalid(fromField);
        markInvalid(toField);

        Optional<DateRangeFilter> draft = draft();
        applyButton.setDisable(draft.isEmpty());
        if (draft.isEmpty()) {
            countLabel.setText("Data inválida");
        } else {
            long count = candidates.stream().filter(draft.get()).count();
            countLabel.setText(count + (count == 1 ? " documento" : " documentos"));
        }
        paintBars(draft.orElse(null));
    }

    private static void markInvalid(TextField f) {
        String t = f.getText().trim();
        boolean bad = !t.isEmpty() && DateInput.parse(t).isEmpty();
        f.getStyleClass().remove("invalid");
        if (bad) f.getStyleClass().add("invalid");
    }

    private void paintBars(DateRangeFilter f) {
        boolean anyBound = f != null && !f.onlyUndated() && (f.from() != null || f.to() != null);
        for (int i = 0; i < bars.size(); i++) {
            int lo = firstYear + i * bucketSize;
            int hi = lo + bucketSize - 1;
            boolean inside = anyBound
                    && (f.from() == null || hi >= f.from().startYear())
                    && (f.to() == null || lo <= f.to().end().getYear());
            bars.get(i).getStyleClass().remove("selected");
            if (inside) bars.get(i).getStyleClass().add("selected");
        }
    }

    private int bucketAt(double x) {
        double w = barBox.getWidth() / Math.max(1, bars.size());
        return (int) Math.max(0, Math.min(bars.size() - 1, Math.floor(x / w)));
    }

    private void selectBuckets(int a, int b) {
        onlyUndated.setSelected(false);
        int lo = Math.min(a, b);
        int hi = Math.max(a, b);
        fromField.setText(String.valueOf(firstYear + lo * bucketSize));
        toField.setText(String.valueOf(firstYear + hi * bucketSize + bucketSize - 1));
    }

    private String bucketLabel(int i) {
        int lo = firstYear + i * bucketSize;
        return bucketSize == 1 ? String.valueOf(lo) : lo + "–" + (lo + bucketSize - 1);
    }

    private void apply() {
        draft().ifPresent(f -> {
            popup.hide();
            // No bounds and no "only undated": nothing to filter on
            boolean empty = !f.onlyUndated() && f.from() == null && f.to() == null;
            onApply.accept(empty ? null : f);
        });
    }
}
