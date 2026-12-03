package com.digitallib;

import com.digitallib.exception.RepositoryException;
import com.digitallib.manager.EntityManager;
import com.digitallib.model.entity.Entity;
import com.digitallib.model.entity.EntityType;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class EntityFormController {

    private static final Logger logger = LogManager.getLogger(EntityFormController.class);

    @FXML private TextField nameField;
    @FXML private TextArea descField;

    @FXML private VBox generoBox;
    @FXML private ComboBox<String> generoCombo;
    private static final String GENERO_NAO_DEFINIDO = "Não definido";
    @FXML
    private void initialize() {
        generoCombo.getItems().setAll("Masculino", "Feminino", GENERO_NAO_DEFINIDO);
        generoCombo.setValue(GENERO_NAO_DEFINIDO);
        updateGeneroVisibility();
    }
    private void updateGeneroVisibility() {
        boolean pessoa = type == EntityType.PESSOA;
        generoBox.setVisible(pessoa);
        generoBox.setManaged(pessoa);
    }
    private String selectedGenero() {
        if (type != EntityType.PESSOA) return null;
        String g = generoCombo.getValue();
        return g == null ? GENERO_NAO_DEFINIDO : g;
    }
    private EntityType type;
    private Entity edited;

    public void setType(EntityType type) {
        this.type = type;
    }

    public void setEntity(Entity entity) {
        this.edited = entity;
        if (entity != null) {
            this.type = entity.getType();
            updateGeneroVisibility();
            generoCombo.setValue(entity.getGenero() == null || entity.getGenero().isBlank() ? GENERO_NAO_DEFINIDO : entity.getGenero());
            nameField.setText(entity.getName());
            descField.setText(entity.getDescription());
        }
    }

    public void saveData() {
        try {
            if (edited != null) {
                Entity updated = new Entity(edited.getType(), nameField.getText(), descField.getText(), edited.getId());
                updated.setGenero(selectedGenero());
                updated.setDataNascimento(edited.getDataNascimento());
                updated.setDataObito(edited.getDataObito());
                updated.setLocalNascimento(edited.getLocalNascimento());
                EntityManager.updateEntry(updated);
            } else {
                Entity created = new Entity(type, nameField.getText(), descField.getText());
                created.setGenero(selectedGenero());
                EntityManager.addEntry(created);
            }
        } catch (RepositoryException e) {
            logger.error("Failed to save entity", e);
        }
    }
}

