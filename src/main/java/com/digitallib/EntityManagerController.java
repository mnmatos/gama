package com.digitallib;

import com.digitallib.exception.RepositoryException;
import com.digitallib.manager.EntityManager;
import com.digitallib.model.entity.Entity;
import com.digitallib.model.entity.EntityType;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.*;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Standalone window to list, create, edit and remove entities of any type.
 */
public class EntityManagerController {

    private static final Logger logger = LogManager.getLogger(EntityManagerController.class);

    @FXML private ComboBox<EntityType> typeCombo;
    @FXML private TextField searchField;
    @FXML private ListView<Entity> entityListView;
    @FXML private Button editButton;
    @FXML private Button removeButton;

    private final ObservableList<Entity> entities = FXCollections.observableArrayList();
    private FilteredList<Entity> filtered;

    @FXML
    private void initialize() {
        typeCombo.getItems().setAll(EntityType.values());
        typeCombo.getSelectionModel().selectFirst();

        filtered = new FilteredList<>(entities, e -> true);
        entityListView.setItems(filtered);
        entityListView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        entityListView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Entity item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getName());
            }
        });
        entityListView.setOnMouseClicked(ev -> {
            if (ev.getClickCount() == 2) handleEdit();
        });

        editButton.disableProperty().bind(
                entityListView.getSelectionModel().selectedItemProperty().isNull());
        removeButton.disableProperty().bind(
                entityListView.getSelectionModel().selectedItemProperty().isNull());

        typeCombo.valueProperty().addListener((obs, o, n) -> loadEntities());
        searchField.textProperty().addListener((obs, o, n) -> applyFilter());

        loadEntities();
    }

    private void loadEntities() {
        EntityType type = typeCombo.getValue();
        if (type == null) {
            entities.clear();
            return;
        }
        List<Entity> list = new ArrayList<>(EntityManager.getEntriesByType(type));
        list.sort(Comparator.comparing(e -> e.getName() == null ? "" : e.getName(),
                String.CASE_INSENSITIVE_ORDER));
        entities.setAll(list);
        applyFilter();
    }

    private void applyFilter() {
        String q = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        filtered.setPredicate(e -> q.isEmpty()
                || (e.getName() != null && e.getName().toLowerCase(Locale.ROOT).contains(q)));
    }

    @FXML
    private void handleCreate() {
        openForm(null);
    }

    @FXML
    private void handleEdit() {
        Entity selected = entityListView.getSelectionModel().getSelectedItem();
        if (selected != null) openForm(selected);
    }

    private void openForm(Entity entity) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/digitallib/EntityForm.fxml"));
            DialogPane pane = loader.load();
            EntityFormController controller = loader.getController();
            if (entity != null) controller.setEntity(entity);
            else controller.setType(typeCombo.getValue());

            Dialog<ButtonType> dialog = new Dialog<>();
            dialog.setDialogPane(pane);
            dialog.setTitle(entity == null ? "Nova Entidade" : "Editar Entidade");
            Optional<ButtonType> result = dialog.showAndWait();
            if (result.isPresent() && result.get() == ButtonType.OK) {
                controller.saveData();
                loadEntities();
            }
        } catch (Exception e) {
            logger.error("Failed to open entity form", e);
            showError("Erro ao abrir formulário: " + e.getMessage());
        }
    }

    @FXML
    private void handleRemove() {
        List<Entity> selected = new ArrayList<>(entityListView.getSelectionModel().getSelectedItems());
        if (selected.isEmpty()) return;

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Remover e excluir permanentemente as entidades selecionadas (" + selected.size() + ")?");
        Optional<ButtonType> result = confirm.showAndWait();
        if (result.isEmpty() || result.get() != ButtonType.OK) return;

        for (Entity e : selected) {
            try {
                EntityManager.removeEntry(e.getId());
            } catch (RepositoryException ex) {
                logger.error("Failed to remove entity: " + e.getId(), ex);
                showError("Não foi possível remover: " + e.getName());
            }
        }
        loadEntities();
    }

    @FXML
    private void handleClose() {
        entityListView.getScene().getWindow().hide();
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setContentText(message);
        alert.showAndWait();
    }
}

