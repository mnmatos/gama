package com.digitallib;

import com.digitallib.exception.RepositoryException;
import com.digitallib.exception.ValidationException;
import com.digitallib.manager.EntityManager;
import com.digitallib.manager.index.EntityReferences;
import com.digitallib.manager.index.EntityReferences.Reference;
import com.digitallib.manager.index.EntityReferences.Role;
import com.digitallib.model.Documento;
import com.digitallib.model.entity.Entity;
import com.digitallib.model.entity.EntityType;
import com.digitallib.model.entity.Pessoa;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.text.Collator;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Browses one entity type: searchable table on the left, detail pane on the right showing the
 * record's fields and every document that points to it. Records are edited in place in the
 * detail pane.
 *
 * <p>The view never loads data itself: the main window pushes documents and entities through
 * {@link #setData}, and is asked to reload through the {@link #setOnDataChanged} callback after
 * a save or removal.
 */
public class EntityBrowserController {

    private static final Logger logger = LogManager.getLogger(EntityBrowserController.class);
    private static final Collator COLLATOR = Collator.getInstance(new Locale("pt", "BR"));

    static {
        COLLATOR.setStrength(Collator.SECONDARY);
    }

    @FXML private Label titleLabel;
    @FXML private Button newButton;
    @FXML private Button removeButton;
    @FXML private TextField searchField;
    @FXML private TableView<Entity> entityTable;
    @FXML private TableColumn<Entity, String> colNome;
    @FXML private TableColumn<Entity, LocalDate> colNascimento;
    @FXML private TableColumn<Entity, LocalDate> colObito;
    @FXML private TableColumn<Entity, String> colLocal;
    @FXML private TableColumn<Entity, Integer> colDocumentos;
    @FXML private Label countLabel;
    @FXML private Label emptyLabel;
    @FXML private ScrollPane detailScroll;
    @FXML private VBox detailBox;
    @FXML private VBox editView;
    @FXML private VBox formHolder;

    private final ObservableList<Entity> items = FXCollections.observableArrayList();
    private FilteredList<Entity> filtered;
    private List<Entity> allEntities = List.of();
    private EntityReferences references = EntityReferences.empty();
    private EntityType type = EntityType.PESSOA;

    private final ReadOnlyBooleanWrapper editing = new ReadOnlyBooleanWrapper(false);
    private EntityFormController activeForm;

    private Consumer<Documento> onOpenDocument = doc -> { };
    private Runnable onDataChanged = () -> { };

    @FXML
    private void initialize() {
        filtered = new FilteredList<>(items, e -> true);
        SortedList<Entity> sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(entityTable.comparatorProperty());
        entityTable.setItems(sorted);

        colNome.setCellValueFactory(c -> new SimpleObjectProperty<>(nullToEmpty(c.getValue().getName())));
        colNome.setComparator(COLLATOR::compare);

        colNascimento.setCellValueFactory(c -> new SimpleObjectProperty<>(
                c.getValue() instanceof Pessoa p ? p.getDataNascimento() : null));
        colObito.setCellValueFactory(c -> new SimpleObjectProperty<>(
                c.getValue() instanceof Pessoa p ? p.getDataObito() : null));
        for (TableColumn<Entity, LocalDate> col : List.of(colNascimento, colObito)) {
            col.setCellFactory(column -> new TableCell<>() {
                @Override
                protected void updateItem(LocalDate date, boolean empty) {
                    super.updateItem(date, empty);
                    setText(empty || date == null ? null : EntityFormController.DATE_FORMAT.format(date));
                }
            });
            col.setComparator(Comparator.nullsLast(Comparator.naturalOrder()));
        }

        colLocal.setCellValueFactory(c -> new SimpleObjectProperty<>(
                c.getValue() instanceof Pessoa p ? nullToEmpty(p.getLocalNascimento()) : ""));
        colLocal.setComparator(COLLATOR::compare);

        colDocumentos.setCellValueFactory(c -> new SimpleObjectProperty<>(
                references.documentCount(c.getValue().getId())));

        entityTable.getSortOrder().add(colNome);
        entityTable.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
            if (!editing.get()) showDetail(n);
        });
        entityTable.setRowFactory(tv -> {
            TableRow<Entity> row = new TableRow<>();
            row.setOnMouseClicked(ev -> {
                if (ev.getClickCount() == 2 && !row.isEmpty()) startEdit(row.getItem());
            });
            return row;
        });

        searchField.textProperty().addListener((obs, o, n) -> applyFilter());

        // While a form is open, the rest of the view is locked so edits can't be lost by accident
        entityTable.disableProperty().bind(editing);
        searchField.disableProperty().bind(editing);
        newButton.disableProperty().bind(editing);
        removeButton.disableProperty().bind(editing.or(
                entityTable.getSelectionModel().selectedItemProperty().isNull()));

        applyType();
        showDetail(null);
    }

    // ── Wiring from the main window ─────────────────────────────────────────

    public void setOnOpenDocument(Consumer<Documento> onOpenDocument) {
        this.onOpenDocument = onOpenDocument;
    }

    public void setOnDataChanged(Runnable onDataChanged) {
        this.onDataChanged = onDataChanged;
    }

    /** True while a record is being created or edited. */
    public ReadOnlyBooleanProperty editingProperty() {
        return editing.getReadOnlyProperty();
    }

    /** Replaces the data shown; the current selection is kept when the record still exists. */
    public void setData(List<Documento> documentos, List<Entity> entities) {
        this.allEntities = List.copyOf(entities);
        this.references = EntityReferences.build(documentos);
        String selectedId = Optional.ofNullable(entityTable.getSelectionModel().getSelectedItem())
                .map(Entity::getId).orElse(null);
        reloadItems();
        if (!selectByIdInTable(selectedId) && !editing.get()) showDetail(null);
        entityTable.refresh(); // document counts may have changed
    }

    public EntityType getType() {
        return type;
    }

    /** Shows the records of the given type. */
    public void showType(EntityType newType) {
        if (newType == type) return;
        type = newType;
        applyType();
        searchField.clear();
        reloadItems();
        entityTable.getSelectionModel().clearSelection();
        showDetail(null);
    }

    /** Shows and selects the record with this id, switching type if needed. Returns false if not found. */
    public boolean select(String entityId) {
        Entity entity = findEntity(entityId);
        if (entity == null) return false;
        showType(entity.getType());
        if (!selectByIdInTable(entityId)) {
            searchField.clear(); // it was hidden by the search filter
            selectByIdInTable(entityId);
        }
        return true;
    }

    // ── Table ───────────────────────────────────────────────────────────────

    private void applyType() {
        titleLabel.setText(pluralLabel(type));
        boolean pessoa = type == EntityType.PESSOA;
        colNascimento.setVisible(pessoa);
        colObito.setVisible(pessoa);
        colLocal.setVisible(pessoa);
    }

    private void reloadItems() {
        items.setAll(allEntities.stream().filter(e -> e.getType() == type).toList());
        updateCount();
    }

    private void applyFilter() {
        String q = normalize(searchField.getText());
        filtered.setPredicate(e -> q.isEmpty()
                || normalize(e.getName()).contains(q)
                || normalize(e.getDescription()).contains(q)
                || (e instanceof Pessoa p && normalize(p.getLocalNascimento()).contains(q)));
        updateCount();
    }

    private void updateCount() {
        int shown = filtered.size();
        int total = items.size();
        countLabel.setText(shown == total
                ? total + (total == 1 ? " registro" : " registros")
                : shown + " de " + total + " registros");
    }

    private boolean selectByIdInTable(String id) {
        if (id == null) return false;
        for (Entity e : entityTable.getItems()) {
            if (id.equals(e.getId())) {
                entityTable.getSelectionModel().select(e);
                entityTable.scrollTo(e);
                return true;
            }
        }
        return false;
    }

    private Entity findEntity(String id) {
        if (id == null) return null;
        return allEntities.stream().filter(e -> id.equals(e.getId())).findFirst().orElse(null);
    }

    // ── Detail pane ─────────────────────────────────────────────────────────

    private void showOnly(Node pane) {
        for (Node n : List.of(emptyLabel, detailScroll, editView)) n.setVisible(n == pane);
    }

    private void showDetail(Entity entity) {
        if (entity == null) {
            detailBox.getChildren().clear();
            showOnly(emptyLabel);
            return;
        }
        detailBox.getChildren().setAll(buildDetail(entity));
        detailScroll.setVvalue(0);
        showOnly(detailScroll);
    }

    private List<Node> buildDetail(Entity entity) {
        List<Node> nodes = new java.util.ArrayList<>();

        Label title = new Label(nullToEmpty(entity.getName()));
        title.getStyleClass().add("detail-title");
        title.setWrapText(true);

        Button edit = new Button("Editar");
        edit.setOnAction(e -> startEdit(entity));
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(10, title, spacer, edit);
        nodes.add(header);

        Label subtitle = new Label(singularLabel(entity.getType()) + lifespan(entity));
        subtitle.getStyleClass().add("muted");
        nodes.add(subtitle);

        if (entity instanceof Pessoa p) {
            nodes.add(sectionHeader("Identificação"));
            nodes.add(fieldGrid(Map.entry("Gênero", p.getGenero() == null ? "" : p.getGenero().toString())));
            nodes.add(sectionHeader("Datas e locais"));
            nodes.add(fieldGrid(
                    Map.entry("Nascimento", formatDate(p.getDataNascimento())),
                    Map.entry("Óbito", formatDate(p.getDataObito())),
                    Map.entry("Local de nascimento", nullToEmpty(p.getLocalNascimento()))));
        }

        nodes.add(sectionHeader("Descrição"));
        String desc = entity.getDescription();
        Label descLabel = new Label(desc == null || desc.isBlank() ? "Sem descrição." : desc);
        descLabel.setWrapText(true);
        if (desc == null || desc.isBlank()) descLabel.getStyleClass().add("muted");
        nodes.add(descLabel);

        Map<Role, List<Reference>> byRole = references.referencesByRole(entity.getId());
        nodes.add(sectionHeader("Documentos relacionados (" + references.documentCount(entity.getId()) + ")"));
        if (byRole.isEmpty()) {
            Label none = new Label("Nenhum documento faz referência a este registro.");
            none.getStyleClass().add("muted");
            nodes.add(none);
        }
        byRole.forEach((role, refs) -> {
            Label roleLabel = new Label(role.getLabel() + " (" + refs.size() + ")");
            roleLabel.getStyleClass().add("subsection-header");
            VBox links = new VBox(2);
            links.getStyleClass().add("doc-links");
            for (Reference ref : refs) {
                Documento doc = ref.documento();
                String text = nullToEmpty(doc.getCodigo())
                        + (doc.getTitulo() == null || doc.getTitulo().isBlank() ? "" : " — " + doc.getTitulo());
                Hyperlink link = new Hyperlink(text);
                link.setWrapText(true);
                link.setTooltip(new Tooltip("Abrir documento"));
                link.setOnAction(e -> onOpenDocument.accept(doc));
                links.getChildren().add(link);
            }
            nodes.add(new VBox(4, roleLabel, links));
        });
        return nodes;
    }

    @SafeVarargs
    private static GridPane fieldGrid(Map.Entry<String, String>... rows) {
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(6);
        ColumnConstraints labels = new ColumnConstraints();
        labels.setMinWidth(140);
        ColumnConstraints values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(labels, values);
        for (int i = 0; i < rows.length; i++) {
            Label key = new Label(rows[i].getKey());
            key.getStyleClass().add("field-label");
            String v = rows[i].getValue();
            Label value = new Label(v == null || v.isBlank() ? "—" : v);
            value.setWrapText(true);
            grid.addRow(i, key, value);
        }
        return grid;
    }

    private static Label sectionHeader(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("section-header");
        label.setMaxWidth(Double.MAX_VALUE);
        return label;
    }

    // ── Create / edit ───────────────────────────────────────────────────────

    @FXML
    private void handleNew() {
        entityTable.getSelectionModel().clearSelection();
        startEdit(null);
    }

    private void startEdit(Entity entity) {
        try {
            EntityFormController.Loaded form = EntityFormController.load();
            if (entity != null) form.controller().setEntity(entity);
            else form.controller().setType(type);
            activeForm = form.controller();

            Label header = new Label(entity == null
                    ? "Novo registro — " + singularLabel(type)
                    : "Editando: " + nullToEmpty(entity.getName()));
            header.getStyleClass().add("detail-title");
            header.setWrapText(true);
            formHolder.getChildren().setAll(header, form.node());

            editing.set(true);
            showOnly(editView);
            form.controller().focusFirstField();
        } catch (java.io.IOException e) {
            logger.error("Failed to load entity form", e);
            showError("Não foi possível abrir o formulário: " + e.getMessage());
        }
    }

    @FXML
    private void handleSave() {
        if (activeForm == null) return;
        Entity saved;
        try {
            saved = activeForm.saveData();
        } catch (ValidationException | RepositoryException e) {
            logger.error("Failed to save entity", e);
            showError(e.getMessage());
            return;
        }
        finishEdit();
        onDataChanged.run();
        if (!select(saved.getId())) showDetail(saved);
    }

    @FXML
    private void handleCancelEdit() {
        finishEdit();
        showDetail(entityTable.getSelectionModel().getSelectedItem());
    }

    private void finishEdit() {
        activeForm = null;
        formHolder.getChildren().clear();
        editing.set(false);
    }

    // ── Remove ──────────────────────────────────────────────────────────────

    @FXML
    private void handleRemove() {
        Entity selected = entityTable.getSelectionModel().getSelectedItem();
        if (selected == null) return;

        int docs = references.documentCount(selected.getId());
        Alert confirm = new Alert(docs > 0 ? Alert.AlertType.WARNING : Alert.AlertType.CONFIRMATION,
                null, ButtonType.OK, ButtonType.CANCEL);
        confirm.initOwner(entityTable.getScene().getWindow());
        confirm.setTitle("Remover registro");
        confirm.setHeaderText("Remover \"" + nullToEmpty(selected.getName()) + "\" permanentemente?");
        if (docs > 0) {
            confirm.setContentText("Este registro é usado em " + docs
                    + (docs == 1 ? " documento" : " documentos")
                    + ". Esses documentos ficarão com uma referência a um registro inexistente.");
        }
        Optional<ButtonType> result = confirm.showAndWait();
        if (result.isEmpty() || result.get() != ButtonType.OK) return;

        try {
            EntityManager.removeEntry(selected.getId());
        } catch (RepositoryException e) {
            logger.error("Failed to remove entity: " + selected.getId(), e);
            showError("Não foi possível remover: " + selected.getName());
        }
        onDataChanged.run();
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message);
        if (entityTable.getScene() != null) alert.initOwner(entityTable.getScene().getWindow());
        alert.setHeaderText("Não foi possível concluir a operação");
        alert.showAndWait();
    }

    static String pluralLabel(EntityType type) {
        return switch (type) {
            case PESSOA -> "Pessoas";
            case INSTITUICAO -> "Instituições";
            case LOCAL -> "Locais";
        };
    }

    static String singularLabel(EntityType type) {
        return switch (type) {
            case PESSOA -> "Pessoa";
            case INSTITUICAO -> "Instituição";
            case LOCAL -> "Local";
        };
    }

    private static String lifespan(Entity entity) {
        if (!(entity instanceof Pessoa p)) return "";
        if (p.getDataNascimento() == null && p.getDataObito() == null) return "";
        Function<LocalDate, String> year = d -> d == null ? "?" : String.valueOf(d.getYear());
        return " · " + year.apply(p.getDataNascimento()) + " – " + year.apply(p.getDataObito());
    }

    private static String formatDate(LocalDate date) {
        return date == null ? "" : EntityFormController.DATE_FORMAT.format(date);
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    /** Lowercase without accents, so "joao" finds "João". */
    static String normalize(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .trim();
    }
}
