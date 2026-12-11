package com.digitallib;

import com.digitallib.model.entity.Entity;
import com.digitallib.model.entity.EntityType;
import com.digitallib.model.entity.Pessoa;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Type-ahead field to link documents to entities. Chosen records are shown as chips (click the
 * name for a read-only card, × to remove); typing shows matching records, accents ignored, and
 * offers to create a new one with the typed name.
 *
 * <p>Order is kept and the same record can't be added twice. Ids that no longer resolve to a
 * record are kept and shown as a warning chip, so saving never drops data silently.
 */
public class EntityPicker extends VBox {

    private static final Logger logger = LogManager.getLogger(EntityPicker.class);
    private static final int MAX_SUGGESTIONS = 8;

    /** Entities shared by all pickers of one editor: loaded once, on first use. */
    public static final class Catalog {
        private final Supplier<List<Entity>> loader;
        private List<Entity> entries;

        public Catalog(Supplier<List<Entity>> loader) {
            this.loader = loader;
        }

        public List<Entity> entries() {
            if (entries == null) entries = new ArrayList<>(loader.get());
            return entries;
        }

        public Optional<Entity> find(String id) {
            if (id == null) return Optional.empty();
            return entries().stream().filter(e -> id.equals(e.getId())).findFirst();
        }

        void add(Entity entity) {
            entries().add(entity);
        }
    }

    private final FlowPane chips = new FlowPane(6, 6);
    private final TextField input = new TextField();
    private final ContextMenu suggestions = new ContextMenu();
    private final List<String> selectedIds = new ArrayList<>();

    private Set<EntityType> types = EnumSet.of(EntityType.PESSOA);
    private boolean single;
    private Catalog catalog = new Catalog(List::of);
    private Popup card;

    public EntityPicker() {
        setSpacing(4);
        getStyleClass().add("entity-picker");
        chips.getStyleClass().add("entity-chips");
        input.getStyleClass().add("entity-picker-input");
        getChildren().addAll(chips, input);

        input.textProperty().addListener((obs, o, n) -> showSuggestions());
        input.focusedProperty().addListener((obs, o, focused) -> {
            if (!focused) suggestions.hide();
        });
        input.setOnKeyPressed(ev -> {
            if (ev.getCode() == KeyCode.ENTER && !suggestions.getItems().isEmpty()) {
                // Enter picks the first suggestion (an existing record when there is one)
                ((CustomMenuItem) suggestions.getItems().get(0)).fire();
                ev.consume();
            } else if (ev.getCode() == KeyCode.ESCAPE) {
                suggestions.hide();
            }
        });
        refresh();
    }

    /**
     * @param types  which entity types can be picked (citations accept all three)
     * @param single true for a single value (place of publication)
     */
    public void configure(Set<EntityType> types, boolean single, Catalog catalog) {
        this.types = EnumSet.copyOf(types);
        this.single = single;
        this.catalog = catalog;
        input.setPromptText(promptText());
        refresh();
    }

    public void setSelectedIds(List<String> ids) {
        selectedIds.clear();
        if (ids != null) {
            for (String id : ids) {
                if (id != null && !selectedIds.contains(id)) selectedIds.add(id);
            }
        }
        refresh();
    }

    /** Selected ids, in the order they were added. */
    public List<String> getSelectedIds() {
        return List.copyOf(selectedIds);
    }

    /** First selected id, or null (for single-value pickers). */
    public String getSelectedId() {
        return selectedIds.isEmpty() ? null : selectedIds.get(0);
    }

    // ── Selection ───────────────────────────────────────────────────────────

    void add(Entity entity) {
        if (single) selectedIds.clear();
        if (!selectedIds.contains(entity.getId())) selectedIds.add(entity.getId());
        input.clear();
        suggestions.hide();
        refresh();
    }

    private void remove(String id) {
        selectedIds.remove(id);
        refresh();
        input.requestFocus();
    }

    private void refresh() {
        chips.getChildren().setAll(selectedIds.stream().map(this::chip).toList());
        chips.setVisible(!selectedIds.isEmpty());
        chips.setManaged(!selectedIds.isEmpty());
        boolean showInput = !single || selectedIds.isEmpty();
        input.setVisible(showInput);
        input.setManaged(showInput);
    }

    private Node chip(String id) {
        Optional<Entity> entity = catalog.find(id);
        Node label;
        if (entity.isPresent()) {
            Hyperlink name = new Hyperlink(entity.get().getName());
            name.getStyleClass().add("chip-name");
            name.setTooltip(new Tooltip("Ver ficha"));
            name.setOnAction(e -> showCard(entity.get(), name));
            label = name;
        } else {
            Label missing = new Label("⚠ Registro inexistente (#" + id + ")");
            missing.getStyleClass().add("chip-missing");
            missing.setTooltip(new Tooltip("Este registro foi excluído. Remova-o ou mantenha a referência."));
            label = missing;
        }
        Button removeButton = new Button("×");
        removeButton.getStyleClass().add("chip-remove");
        removeButton.setFocusTraversable(false);
        removeButton.setTooltip(new Tooltip("Remover"));
        removeButton.setOnAction(e -> remove(id));

        HBox chip = new HBox(2, label, removeButton);
        chip.setAlignment(Pos.CENTER_LEFT);
        chip.getStyleClass().add("chip");
        if (entity.isEmpty()) chip.getStyleClass().add("missing");
        return chip;
    }

    // ── Suggestions ─────────────────────────────────────────────────────────

    /** Matching records not yet selected: names starting with the text first, then containing it. */
    List<Entity> matches(String text) {
        String q = EntityBrowserController.normalize(text);
        if (q.isEmpty()) return List.of();
        return catalog.entries().stream()
                .filter(e -> types.contains(e.getType()))
                .filter(e -> !selectedIds.contains(e.getId()))
                .filter(e -> EntityBrowserController.normalize(e.getName()).contains(q))
                .sorted(Comparator
                        .comparing((Entity e) -> !EntityBrowserController.normalize(e.getName()).startsWith(q))
                        .thenComparing(e -> Objects.toString(e.getName(), ""), EntityBrowserController.COLLATOR::compare))
                .limit(MAX_SUGGESTIONS)
                .toList();
    }

    private void showSuggestions() {
        String text = input.getText() == null ? "" : input.getText().trim();
        suggestions.getItems().clear();
        if (text.isEmpty()) {
            suggestions.hide();
            return;
        }
        for (Entity e : matches(text)) {
            Label name = new Label(e.getName());
            Label detail = new Label(detailText(e));
            detail.getStyleClass().add("muted");
            CustomMenuItem item = new CustomMenuItem(new HBox(8, name, detail), true);
            item.setOnAction(ev -> add(e));
            suggestions.getItems().add(item);
        }
        for (EntityType type : types) {
            Label create = new Label("+ Criar " + EntityBrowserController.singularLabel(type).toLowerCase()
                    + " \"" + text + "\"");
            create.getStyleClass().add("create-suggestion");
            CustomMenuItem item = new CustomMenuItem(create, true);
            item.setOnAction(ev -> create(type, text));
            suggestions.getItems().add(item);
        }
        if (!suggestions.isShowing() && getScene() != null && getScene().getWindow() != null) {
            suggestions.show(input, Side.BOTTOM, 0, 0);
        }
    }

    private String detailText(Entity e) {
        String typePart = types.size() > 1 ? EntityBrowserController.singularLabel(e.getType()) : "";
        String life = EntityBrowserController.lifespan(e).replaceFirst("^ · ", "");
        if (typePart.isEmpty()) return life;
        return life.isEmpty() ? typePart : typePart + " · " + life;
    }

    private void create(EntityType type, String name) {
        suggestions.hide();
        try {
            EntityFormController.showDialog(null, type, getScene().getWindow(), name).ifPresent(created -> {
                catalog.add(created);
                add(created);
            });
        } catch (java.io.IOException e) {
            logger.error("Failed to open entity form", e);
        }
    }

    private String promptText() {
        if (types.size() > 1) return "Pesquisar pessoa, instituição ou local…";
        EntityType type = types.iterator().next();
        return switch (type) {
            case PESSOA -> single ? "Pesquisar pessoa…" : "Pesquisar e adicionar pessoa…";
            case INSTITUICAO -> "Pesquisar instituição…";
            case LOCAL -> "Pesquisar local…";
        };
    }

    // ── Read-only card ──────────────────────────────────────────────────────

    private void showCard(Entity entity, Node anchor) {
        if (card != null) card.hide();
        VBox content = new VBox(6);
        content.getStyleClass().add("entity-card");
        content.getStylesheets().add(Objects.requireNonNull(
                getClass().getResource("/com/digitallib/app.css")).toExternalForm());
        content.setMaxWidth(340);

        Label title = new Label(entity.getName());
        title.getStyleClass().add("card-title");
        title.setWrapText(true);
        Label subtitle = new Label(EntityBrowserController.singularLabel(entity.getType())
                + EntityBrowserController.lifespan(entity));
        subtitle.getStyleClass().add("muted");
        content.getChildren().addAll(title, subtitle);

        if (entity instanceof Pessoa p) {
            GridPane grid = new GridPane();
            grid.setHgap(10);
            grid.setVgap(4);
            int row = 0;
            row = cardRow(grid, row, "Gênero", p.getGenero() == null ? null : p.getGenero().toString());
            row = cardRow(grid, row, "Nascimento", EntityBrowserController.formatDate(p.getDataNascimento()));
            row = cardRow(grid, row, "Óbito", EntityBrowserController.formatDate(p.getDataObito()));
            cardRow(grid, row, "Local de nascimento", p.getLocalNascimento());
            content.getChildren().add(grid);
        }

        String desc = entity.getDescription();
        if (desc != null && !desc.isBlank()) {
            Label description = new Label(desc.length() > 400 ? desc.substring(0, 400) + "…" : desc);
            description.setWrapText(true);
            content.getChildren().add(description);
        }

        card = new Popup();
        card.setAutoHide(true);
        card.getContent().add(content);
        Bounds b = anchor.localToScreen(anchor.getBoundsInLocal());
        card.show(anchor, b.getMinX(), b.getMaxY() + 4);
    }

    private static int cardRow(GridPane grid, int row, String key, String value) {
        if (value == null || value.isBlank()) return row;
        Label k = new Label(key);
        k.getStyleClass().add("field-label");
        Label v = new Label(value);
        v.setWrapText(true);
        grid.addRow(row, k, v);
        return row + 1;
    }
}
