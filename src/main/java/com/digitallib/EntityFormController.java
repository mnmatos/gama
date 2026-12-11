package com.digitallib;

import com.digitallib.exception.RepositoryException;
import com.digitallib.exception.ValidationException;
import com.digitallib.manager.EntityManager;
import com.digitallib.model.entity.Entity;
import com.digitallib.model.entity.EntityType;
import com.digitallib.model.entity.Genero;
import com.digitallib.model.entity.Instituicao;
import com.digitallib.model.entity.Local;
import com.digitallib.model.entity.Pessoa;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.StringConverter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Optional;

/**
 * Fields of an entity (Pessoa, Instituição, Local). The form has no buttons of its own:
 * the entity browser embeds it in its detail pane, and {@link #showDialog} wraps it in a dialog.
 */
public class EntityFormController {
    private static final Logger logger = LogManager.getLogger(EntityFormController.class);
    // STRICT rejects impossible dates such as 31/02 instead of adjusting them; it needs "uuuu", not "yyyy"
    static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);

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

    /** Loads the form. Use {@link Loaded#node()} to place it and {@link Loaded#controller()} to drive it. */
    public static Loaded load() throws IOException {
        FXMLLoader loader = new FXMLLoader(EntityFormController.class.getResource("/com/digitallib/EntityForm.fxml"));
        Node node = loader.load();
        return new Loaded(node, loader.getController());
    }

    public record Loaded(Node node, EntityFormController controller) {
    }

    /**
     * Opens the form in a modal dialog. Returns the saved entity, or empty if the user cancelled.
     * The dialog stays open when validation or saving fails.
     */
    public static Optional<Entity> showDialog(Entity entity, EntityType type, Window owner) throws IOException {
        return showDialog(entity, type, owner, null);
    }

    /** Same as {@link #showDialog(Entity, EntityType, Window)}, with the name pre-filled for a new record. */
    public static Optional<Entity> showDialog(Entity entity, EntityType type, Window owner, String initialName) throws IOException {
        Loaded form = load();
        if (entity != null) form.controller().setEntity(entity);
        else {
            form.controller().setType(type);
            if (initialName != null) form.controller().nameField.setText(initialName.trim());
        }

        DialogPane pane = new DialogPane();
        pane.setContent(form.node());
        pane.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        pane.setPrefWidth(480);
        pane.getStylesheets().add(EntityFormController.class.getResource("/com/digitallib/app.css").toExternalForm());

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setDialogPane(pane);
        dialog.setResizable(true);
        dialog.setTitle(entity == null ? "Novo registro" : "Editar registro");
        if (owner != null) dialog.initOwner(owner);

        Entity[] saved = new Entity[1];
        Button ok = (Button) pane.lookupButton(ButtonType.OK);
        ok.addEventFilter(ActionEvent.ACTION, ev -> {
            try {
                saved[0] = form.controller().saveData();
            } catch (ValidationException | RepositoryException e) {
                logger.error("Failed to save entity", e);
                Alert alert = new Alert(Alert.AlertType.ERROR, e.getMessage());
                alert.initOwner(dialog.getDialogPane().getScene().getWindow());
                alert.setHeaderText("Não foi possível salvar");
                alert.showAndWait();
                ev.consume(); // keep the dialog open
            }
        });

        Optional<ButtonType> result = dialog.showAndWait();
        return result.isPresent() && result.get() == ButtonType.OK ? Optional.ofNullable(saved[0]) : Optional.empty();
    }

    @FXML
    private void initialize() {
        generoCombo.getItems().setAll(Genero.values());
        generoCombo.setValue(Genero.NAO_DEFINIDO);
        StringConverter<LocalDate> converter = new StringConverter<>() {
            @Override
            public String toString(LocalDate date) {
                return date == null ? "" : DATE_FORMAT.format(date);
            }

            @Override
            public LocalDate fromString(String text) {
                return text == null || text.isBlank() ? null : LocalDate.parse(text.trim(), DATE_FORMAT);
            }
        };
        dataNascimentoPicker.setConverter(converter);
        dataObitoPicker.setConverter(converter);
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

    public void focusFirstField() {
        nameField.requestFocus();
    }

    /**
     * Validates the fields. A DatePicker only commits typed text on Enter or focus loss,
     * so typed dates are committed here, before saving.
     */
    void validate() throws ValidationException {
        if (nameField.getText() == null || nameField.getText().isBlank()) {
            throw new ValidationException("O nome é obrigatório.");
        }
        if (type == EntityType.PESSOA) {
            commitDate(dataNascimentoPicker, "Data de nascimento");
            commitDate(dataObitoPicker, "Data de óbito");
            LocalDate nasc = dataNascimentoPicker.getValue();
            LocalDate obito = dataObitoPicker.getValue();
            if (nasc != null && obito != null && obito.isBefore(nasc)) {
                throw new ValidationException("A data de óbito é anterior à data de nascimento.");
            }
        }
    }

    private static void commitDate(DatePicker picker, String label) throws ValidationException {
        String text = picker.getEditor().getText();
        try {
            picker.setValue(picker.getConverter().fromString(text));
        } catch (DateTimeParseException e) {
            throw new ValidationException(label + " inválida: \"" + text + "\". Use dd/mm/aaaa.");
        }
    }

    private Entity buildEntity(String id) {
        String name = nameField.getText().trim();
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

    /** Validates and saves; returns the saved entity (with its id set when new). */
    public Entity saveData() throws ValidationException, RepositoryException {
        validate();
        Entity entity;
        if (edited != null) {
            entity = buildEntity(edited.getId());
            EntityManager.updateEntry(entity);
        } else {
            entity = buildEntity(null);
            EntityManager.addEntry(entity);
        }
        edited = entity;
        return entity;
    }
}
