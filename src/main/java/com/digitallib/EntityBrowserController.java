package com.digitallib;

import com.digitallib.exception.RepositoryException;
import com.digitallib.exception.ValidationException;
import com.digitallib.manager.EntityManager;
import com.digitallib.manager.EntityMerge;
import com.digitallib.manager.index.EntityReferences;
import com.digitallib.manager.index.EntityReferences.Reference;
import com.digitallib.manager.index.EntityReferences.Role;
import com.digitallib.model.Documento;
import com.digitallib.model.entity.Entity;
import com.digitallib.model.entity.EntityType;
import com.digitallib.model.entity.Pessoa;
import com.digitallib.search.PessoaFilter;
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
import javafx.scene.layout.FlowPane;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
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
    static final Collator COLLATOR = Collator.getInstance(new Locale("pt", "BR"));

    static {
        COLLATOR.setStrength(Collator.SECONDARY);
    }

    @FXML private Label titleLabel;
    @FXML private Button newButton;
    @FXML private TextField searchField;
    @FXML private ToggleButton filtersToggle;
    @FXML private ScrollPane filterScroll;
    @FXML private FlowPane activeFilters;
    @FXML private Button showDocumentsButton;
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
    private BiConsumer<String, Set<String>> onShowDocuments = (label, ids) -> { };
    private final PessoaFilterPanel filterPanel = new PessoaFilterPanel();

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

        filterScroll.setContent(filterPanel);
        filterPanel.setOnChange(this::applyFilter);
        filterPanel.disableProperty().bind(editing);
        filtersToggle.disableProperty().bind(editing);
        filtersToggle.selectedProperty().addListener((obs, o, n) -> updateFilterPanelVisibility());

        // While a form is open, the rest of the view is locked so edits can't be lost by accident
        entityTable.disableProperty().bind(editing);
        searchField.disableProperty().bind(editing);
        newButton.disableProperty().bind(editing);
        entityTable.setOnKeyPressed(ev -> {
            if (ev.getCode() == javafx.scene.input.KeyCode.DELETE) {
                handleRemove(entityTable.getSelectionModel().getSelectedItem());
            }
        });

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

    /** Called with a label and the ids of the people now listed, to show their documents. */
    public void setOnShowDocuments(BiConsumer<String, Set<String>> onShowDocuments) {
        this.onShowDocuments = onShowDocuments;
    }

    /** True while a record is being created or edited. */
    public ReadOnlyBooleanProperty editingProperty() {
        return editing.getReadOnlyProperty();
    }

    /** Replaces the data shown; the current selection is kept when the record still exists. */
    public void setData(List<Documento> documentos, List<Entity> entities) {
        this.allEntities = List.copyOf(entities);
        this.references = EntityReferences.build(documentos);
        filterPanel.setData(allEntities.stream()
                .filter(e -> e instanceof Pessoa).map(e -> (Pessoa) e).toList(), references);
        String selectedId = Optional.ofNullable(entityTable.getSelectionModel().getSelectedItem())
                .map(Entity::getId).orElse(null);
        reloadItems();
        applyFilter(); // the Pessoas filters read the new references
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
        applyFilter();
        entityTable.getSelectionModel().clearSelection();
        showDetail(null);
    }

    /** Shows and selects the record with this id, switching type if needed. Returns false if not found. */
    public boolean select(String entityId) {
        Entity entity = findEntity(entityId);
        if (entity == null) return false;
        showType(entity.getType());
        if (!selectByIdInTable(entityId)) {
            searchField.clear(); // it was hidden by the search filter…
            if (!selectByIdInTable(entityId)) {
                filterPanel.clearAll(); // …or by the Pessoas filters
                selectByIdInTable(entityId);
            }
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
        filtersToggle.setVisible(pessoa);
        filtersToggle.setManaged(pessoa);
        updateFilterPanelVisibility();
    }

    private void updateFilterPanelVisibility() {
        boolean show = type == EntityType.PESSOA && filtersToggle.isSelected();
        filterScroll.setVisible(show);
        filterScroll.setManaged(show);
    }

    private void reloadItems() {
        items.setAll(allEntities.stream().filter(e -> e.getType() == type).toList());
        updateCount();
    }

    private void applyFilter() {
        String q = normalize(searchField.getText());
        // The Pessoas filters apply only while Pessoas is shown
        PessoaFilter people = type == EntityType.PESSOA ? filterPanel.filter() : PessoaFilter.NONE;
        EntityReferences refs = references;
        filtered.setPredicate(e -> (q.isEmpty()
                || normalize(e.getName()).contains(q)
                || normalize(e.getDescription()).contains(q)
                || (e instanceof Pessoa p && normalize(p.getLocalNascimento()).contains(q)))
                && (people.isEmpty() || (e instanceof Pessoa p && people.test(p, refs))));
        updateCount();
        updateActiveFilters(people);
    }

    /** One tag per active Pessoas filter, and the link to the listed people's documents. */
    private void updateActiveFilters(PessoaFilter people) {
        List<Node> chips = new java.util.ArrayList<>();
        if (!people.isEmpty()) {
            filterPanel.forEachActive((text, onRemove) -> chips.add(filterChip(text, onRemove)));
            Hyperlink clearAll = new Hyperlink("Limpar filtros");
            clearAll.setOnAction(e -> filterPanel.clearAll());
            chips.add(clearAll);
        }
        activeFilters.getChildren().setAll(chips);
        activeFilters.setVisible(!chips.isEmpty());
        activeFilters.setManaged(!chips.isEmpty());

        boolean narrowed = type == EntityType.PESSOA && (!people.isEmpty() || !searchField.getText().isBlank());
        int shown = filtered.size();
        boolean showLink = narrowed && shown > 0;
        showDocumentsButton.setVisible(showLink);
        showDocumentsButton.setManaged(showLink);
        if (showLink) {
            showDocumentsButton.setText(shown == 1
                    ? "Ver documentos desta pessoa →"
                    : "Ver documentos destas " + shown + " pessoas →");
        }
    }

    private Node filterChip(String text, Runnable onRemove) {
        Label name = new Label(text);
        name.getStyleClass().add("chip-name");
        Button remove = new Button("×");
        remove.getStyleClass().add("chip-remove");
        remove.setAccessibleText("Remover filtro " + text);
        remove.setOnAction(e -> onRemove.run());
        HBox chip = new HBox(2, name, remove);
        chip.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        chip.getStyleClass().add("chip");
        return chip;
    }

    @FXML
    private void handleShowDocuments() {
        Set<String> ids = new LinkedHashSet<>();
        for (Entity e : filtered) ids.add(e.getId());
        if (ids.isEmpty()) return;
        String label = ids.size() == 1
                ? "Pessoa: " + filtered.get(0).getName()
                : "Pessoas filtradas (" + ids.size() + ")";
        onShowDocuments.accept(label, ids);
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
        Button merge = new Button("Mesclar em…");
        merge.setTooltip(new Tooltip("Juntar este registro a outro (ex.: duplicados)"));
        merge.setOnAction(e -> startMerge(entity));
        Button remove = new Button("Remover");
        remove.setTooltip(new Tooltip("Excluir este registro (tecla Delete na lista)"));
        remove.setOnAction(e -> handleRemove(entity));
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(8, title, spacer, remove, merge, edit);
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

    private void handleRemove(Entity selected) {
        if (selected == null) return;

        // A record that documents use can't be deleted outright: it has to be merged into another
        // one, so no document is left pointing to a missing record.
        List<Documento> usedBy = documentsReferencing(selected.getId());
        if (!usedBy.isEmpty()) {
            ButtonType mergeButton = new ButtonType("Mesclar em…", ButtonBar.ButtonData.OK_DONE);
            Alert blocked = new Alert(Alert.AlertType.WARNING, null, mergeButton, ButtonType.CANCEL);
            blocked.initOwner(entityTable.getScene().getWindow());
            blocked.setTitle("Registro em uso");
            blocked.setHeaderText("\"" + nullToEmpty(selected.getName()) + "\" é usado em " + usedBy.size()
                    + (usedBy.size() == 1 ? " documento" : " documentos") + " e não pode ser excluído.");
            blocked.setContentText(documentList(usedBy)
                    + "\n\nPara removê-lo, mescle-o em outro registro: os documentos passarão a apontar para ele.");
            if (blocked.showAndWait().filter(mergeButton::equals).isPresent()) startMerge(selected);
            return;
        }

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, null, ButtonType.OK, ButtonType.CANCEL);
        confirm.initOwner(entityTable.getScene().getWindow());
        confirm.setTitle("Remover registro");
        confirm.setHeaderText("Remover \"" + nullToEmpty(selected.getName()) + "\" permanentemente?");
        confirm.setContentText("Nenhum documento usa este registro.");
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

    // ── Merge ───────────────────────────────────────────────────────────────

    private List<Documento> documentsReferencing(String entityId) {
        return references.referencesTo(entityId).stream().map(Reference::documento).distinct().toList();
    }

    private static String documentList(List<Documento> docs) {
        int max = 8;
        StringBuilder sb = new StringBuilder();
        docs.stream().limit(max).forEach(d -> sb.append("• ").append(nullToEmpty(d.getCodigo()))
                .append(d.getTitulo() == null || d.getTitulo().isBlank() ? "" : " — " + d.getTitulo())
                .append('\n'));
        if (docs.size() > max) sb.append("… e mais ").append(docs.size() - max).append('\n');
        return sb.toString().stripTrailing();
    }

    /** Picks a target, confirms, re-points every document from source to target and deletes source. */
    private void startMerge(Entity source) {
        Optional<Entity> target = chooseMergeTarget(source);
        if (target.isEmpty()) return;

        List<Documento> usedBy = documentsReferencing(source.getId());
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, null, ButtonType.OK, ButtonType.CANCEL);
        confirm.initOwner(entityTable.getScene().getWindow());
        confirm.setTitle("Mesclar registros");
        confirm.setHeaderText("Mesclar \"" + nullToEmpty(source.getName()) + "\" em \""
                + nullToEmpty(target.get().getName()) + "\"?");
        confirm.setContentText((usedBy.isEmpty()
                ? "Nenhum documento usa \"" + nullToEmpty(source.getName()) + "\"."
                : usedBy.size() + (usedBy.size() == 1 ? " documento passará" : " documentos passarão")
                        + " a apontar para \"" + nullToEmpty(target.get().getName()) + "\".")
                + "\n\"" + nullToEmpty(source.getName()) + "\" será excluído; seus dados (datas, descrição) "
                + "não são copiados. Copie antes o que quiser manter.");
        if (confirm.showAndWait().filter(ButtonType.OK::equals).isEmpty()) return;

        try {
            EntityMerge.merge(source.getId(), target.get().getId(), usedBy);
        } catch (RepositoryException e) {
            logger.error("Failed to merge entity " + source.getId() + " into " + target.get().getId(), e);
            showError("A mesclagem não foi concluída: " + e.getMessage()
                    + "\n\"" + source.getName() + "\" não foi excluído.");
        }
        onDataChanged.run();
        select(target.get().getId());
    }

    private Optional<Entity> chooseMergeTarget(Entity source) {
        List<Entity> candidates = allEntities.stream()
                .filter(e -> e.getType() == source.getType() && !e.getId().equals(source.getId()))
                .sorted(Comparator.comparing(e -> nullToEmpty(e.getName()), COLLATOR::compare))
                .toList();
        if (candidates.isEmpty()) {
            showError("Não há outro registro do mesmo tipo para mesclar.");
            return Optional.empty();
        }

        FilteredList<Entity> shown = new FilteredList<>(FXCollections.observableArrayList(candidates));
        ListView<Entity> list = new ListView<>(shown);
        list.setPrefHeight(300);
        list.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Entity item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : nullToEmpty(item.getName()) + lifespan(item));
            }
        });
        TextField search = new TextField();
        search.setPromptText("Pesquisar…");
        search.textProperty().addListener((obs, o, n) -> {
            String q = normalize(n);
            shown.setPredicate(e -> q.isEmpty() || normalize(e.getName()).contains(q));
        });

        Label info = new Label("Escolha o registro que vai permanecer. Os documentos que usam \""
                + nullToEmpty(source.getName()) + "\" passarão a apontar para ele.");
        info.setWrapText(true);

        Dialog<Entity> dialog = new Dialog<>();
        dialog.initOwner(entityTable.getScene().getWindow());
        dialog.setTitle("Mesclar em…");
        dialog.setHeaderText("Mesclar \"" + nullToEmpty(source.getName()) + "\" em:");
        dialog.getDialogPane().setContent(new VBox(8, info, search, list));
        dialog.getDialogPane().setPrefWidth(460);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(ButtonType.OK).disableProperty()
                .bind(list.getSelectionModel().selectedItemProperty().isNull());
        list.setOnMouseClicked(ev -> {
            if (ev.getClickCount() == 2 && list.getSelectionModel().getSelectedItem() != null) {
                ((Button) dialog.getDialogPane().lookupButton(ButtonType.OK)).fire();
            }
        });
        dialog.setResultConverter(b -> b == ButtonType.OK ? list.getSelectionModel().getSelectedItem() : null);
        javafx.application.Platform.runLater(search::requestFocus);
        return dialog.showAndWait();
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

    static String lifespan(Entity entity) {
        if (!(entity instanceof Pessoa p)) return "";
        if (p.getDataNascimento() == null && p.getDataObito() == null) return "";
        Function<LocalDate, String> year = d -> d == null ? "?" : String.valueOf(d.getYear());
        return " · " + year.apply(p.getDataNascimento()) + " – " + year.apply(p.getDataObito());
    }

    static String formatDate(LocalDate date) {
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
