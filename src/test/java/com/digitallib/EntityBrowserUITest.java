package com.digitallib;

import com.digitallib.model.Documento;
import com.digitallib.model.entity.Entity;
import com.digitallib.model.entity.EntityType;
import com.digitallib.model.entity.Local;
import com.digitallib.model.entity.Pessoa;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(ApplicationExtension.class)
class EntityBrowserUITest {

    private Parent root;
    private EntityBrowserController controller;
    private Documento doc1;
    private final List<Documento> opened = new ArrayList<>();

    @Start
    void start(Stage stage) throws Exception {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/digitallib/EntityBrowser.fxml"));
        root = loader.load();
        controller = loader.getController();
        controller.setOnOpenDocument(opened::add);

        Pessoa joao = new Pessoa("João da Silva", "Poeta baiano", "1");
        joao.setDataNascimento(LocalDate.of(1850, 3, 2));
        joao.setDataObito(LocalDate.of(1920, 1, 1));
        Pessoa ana = new Pessoa("Ana Souza", null, "2");
        Local feira = new Local("Feira de Santana", null, "3");

        doc1 = new Documento();
        doc1.setCodigo("DOC-1");
        doc1.setTitulo("Poema");
        doc1.setAutores(List.of("1"));
        Documento doc2 = new Documento();
        doc2.setCodigo("DOC-2");
        doc2.setCitacoes(List.of("1"));
        doc2.setLugarPublicacao("3");

        List<Entity> entities = List.of(joao, ana, feira);
        controller.setData(List.of(doc1, doc2), entities);

        stage.setScene(new Scene(root, 900, 600));
        stage.show();
    }

    @SuppressWarnings("unchecked")
    private TableView<Entity> table() {
        return (TableView<Entity>) root.lookup("#entityTable");
    }

    private List<String> texts(Class<? extends Node> type, String selector) {
        return root.lookupAll(selector).stream()
                .filter(type::isInstance)
                .filter(Node::isVisible)
                .map(n -> n instanceof Hyperlink h ? h.getText() : ((Label) n).getText())
                .toList();
    }

    @Test
    void listsPeopleSearchesWithoutAccentsAndShowsRelatedDocuments() throws Exception {
        WaitForAsyncUtils.asyncFx(() -> {
            TableView<Entity> table = table();
            assertEquals(2, table.getItems().size()); // only Pessoas, not the Local
            assertEquals("Ana Souza", table.getItems().get(0).getName()); // sorted by name

            ((TextField) root.lookup("#searchField")).setText("joao");
            assertEquals(1, table.getItems().size());

            table.getSelectionModel().select(0);
            root.applyCss();
            root.layout();

            List<String> labels = texts(Label.class, ".label");
            assertTrue(labels.contains("Pessoa · 1850 – 1920"), labels.toString());
            assertTrue(labels.contains("02/03/1850"), labels.toString());
            assertTrue(labels.contains("Documentos relacionados (2)"), labels.toString());
            assertTrue(labels.contains("Autor(a) (1)"), labels.toString());
            assertTrue(labels.contains("Citado(a) em (1)"), labels.toString());

            Hyperlink link = root.lookupAll(".hyperlink").stream()
                    .map(Hyperlink.class::cast)
                    .filter(h -> h.getText().equals("DOC-1 — Poema"))
                    .findFirst().orElseThrow();
            link.fire();
            assertEquals(List.of(doc1), opened);
            return null;
        }).get(10, TimeUnit.SECONDS);
    }

    @Test
    void selectSwitchesTypeAndHidesPersonColumns() throws Exception {
        WaitForAsyncUtils.asyncFx(() -> {
            assertTrue(controller.select("3"));
            assertEquals(EntityType.LOCAL, controller.getType());
            assertEquals("Feira de Santana", table().getSelectionModel().getSelectedItem().getName());
            assertFalse(table().getColumns().get(1).isVisible()); // Nascimento

            assertFalse(controller.select("missing"));
            return null;
        }).get(10, TimeUnit.SECONDS);
    }

    @Test
    void keepsSelectionWhenDataIsReloaded() throws Exception {
        WaitForAsyncUtils.asyncFx(() -> {
            controller.select("1");
            Pessoa renamed = new Pessoa("João S.", null, "1");
            controller.setData(List.of(), List.of(renamed));
            Entity selected = table().getSelectionModel().getSelectedItem();
            assertNotNull(selected);
            assertEquals("João S.", selected.getName());
            return null;
        }).get(10, TimeUnit.SECONDS);
    }
}
