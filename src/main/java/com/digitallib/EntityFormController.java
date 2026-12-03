package com.digitallib;
import com.digitallib.exception.RepositoryException;
import com.digitallib.manager.EntityManager;
import com.digitallib.model.entity.Entity;
import com.digitallib.model.entity.EntityType;
import com.digitallib.model.entity.Genero;
import com.digitallib.model.entity.Instituicao;
import com.digitallib.model.entity.Local;
import com.digitallib.model.entity.Pessoa;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
public class EntityFormController {
    private static final Logger logger = LogManager.getLogger(EntityFormController.class);
    @FXML private TextField nameField;
    @FXML private TextArea descField;
    // Seção exibida somente para PESSOA
    @FXML private VBox pessoaBox;
    @FXML private ComboBox<Genero> generoCombo;
    @FXML private DatePicker dataNascimentoPicker;
    @FXML private DatePicker dataObitoPicker;
    @FXML private TextField localNascimentoField;
    private EntityType type;
    private Entity edited;
    @FXML
    private void initialize() {
        generoCombo.getItems().setAll(Genero.values());
        generoCombo.setValue(Genero.NAO_DEFINIDO);
        updatePessoaVisibility();
    }
    private void updatePessoaVisibility() {
        boolean pessoa = type == EntityType.PESSOA;
        pessoaBox.setVisible(pessoa);
        pessoaBox.setManaged(pessoa);
    }
    public void setType(EntityType type) {
        this.type = type;
        updatePessoaVisibility();
    }
    public void setEntity(Entity entity) {
        this.edited = entity;
        if (entity == null) return;
        this.type = entity.getType();
        updatePessoaVisibility();
        nameField.setText(entity.getName());
        descField.setText(entity.getDescription());
        if (entity instanceof Pessoa pessoa) {
            generoCombo.setValue(pessoa.getGenero());
            dataNascimentoPicker.setValue(pessoa.getDataNascimento());
            dataObitoPicker.setValue(pessoa.getDataObito());
            localNascimentoField.setText(pessoa.getLocalNascimento());
        }
    }
    private Entity buildEntity(String id) {
        String name = nameField.getText();
        String desc = descField.getText();
        return switch (type) {
            case PESSOA -> {
                Pessoa p = new Pessoa(name, desc, id);
                p.setGenero(generoCombo.getValue());
                p.setDataNascimento(dataNascimentoPicker.getValue());
                p.setDataObito(dataObitoPicker.getValue());
                String local = localNascimentoField.getText();
                p.setLocalNascimento(local == null || local.isBlank() ? null : local.trim());
                yield p;
            }
            case INSTITUICAO -> new Instituicao(name, desc, id);
            case LOCAL -> new Local(name, desc, id);
        };
    }
    public void saveData() {
        try {
            if (edited != null) {
                EntityManager.updateEntry(buildEntity(edited.getId()));
            } else {
                EntityManager.addEntry(buildEntity(null));
            }
        } catch (RepositoryException e) {
            logger.error("Failed to save entity", e);
        }
    }
}