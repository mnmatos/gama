package com.digitallib;

import com.digitallib.manager.CategoryManager;
import com.digitallib.manager.EntityManager;
import com.digitallib.manager.MultiSourcedDocumentManager;
import com.digitallib.manager.RepositoryManager;
import com.digitallib.manager.index.DocByEntityIndexManager;
import com.digitallib.manager.index.EntityIndexManager;
import com.digitallib.manager.index.SubClassIndexManager;
import com.digitallib.model.Documento;
import com.digitallib.model.entity.Entity;
import com.digitallib.model.entity.Pessoa;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleButton;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(ApplicationExtension.class)
class DocumentListNavigationUITest {
    private MockedStatic<RepositoryManager> repository;
    private MockedStatic<MultiSourcedDocumentManager> groups;
    private MockedStatic<EntityManager> entities;
    private MockedConstruction<SubClassIndexManager> subclasses;
    private MockedConstruction<DocByEntityIndexManager> documentsByEntity;
    private MockedConstruction<EntityIndexManager> entityIndexes;
    private Parent root;

    @Start
    void start(Stage stage) throws Exception {
        Documento doc = new Documento();
        doc.setCodigo("DOC-1");
        doc.setTitulo("Poema");
        doc.setClasseProducao(new CategoryManager().getClasseForIndex(0));
        doc.setAutores(List.of("7"));
        List<Entity> people = List.of(new Pessoa("Alcina Dantas", null, "7"), new Pessoa("Outra", null, "8"));

        repository = mockStatic(RepositoryManager.class);
        groups = mockStatic(MultiSourcedDocumentManager.class);
        entities = mockStatic(EntityManager.class);
        subclasses = mockConstruction(SubClassIndexManager.class);
        documentsByEntity = mockConstruction(DocByEntityIndexManager.class);
        entityIndexes = mockConstruction(EntityIndexManager.class);
        repository.when(RepositoryManager::getEntriesWithFailures).thenReturn(List.of(doc));
        repository.when(RepositoryManager::getEntries).thenReturn(List.of(doc));
        repository.when(RepositoryManager::getFailedDocuments).thenReturn(List.of());
        groups.when(MultiSourcedDocumentManager::getEntries).thenReturn(List.of());
        entities.when(EntityManager::getEntries).thenReturn(people);

        root = FXMLLoader.load(getClass().getResource("/com/digitallib/DocumentList.fxml"));
        stage.setScene(new Scene(root, 1200, 800));
        stage.show();
    }

    @AfterEach
    void closeMocks() throws Exception {
        WaitForAsyncUtils.asyncFx(() -> {
            entityIndexes.close();
            documentsByEntity.close();
            subclasses.close();
            entities.close();
            groups.close();
            repository.close();
        }).get(10, TimeUnit.SECONDS);
    }

    @Test
    void sidebarSwitchesSectionsAndAuthorLinkOpensPerson() throws Exception {
        WaitForAsyncUtils.waitForFxEvents();
        WaitForAsyncUtils.asyncFx(() -> {
            assertTrue(root.lookup("#documentsView").isVisible());
            assertFalse(root.lookup("#entityBrowser").isVisible());

            ToggleButton pessoas = (ToggleButton) root.lookup("#navPessoas");
            pessoas.fire();
            assertFalse(root.lookup("#documentsView").isVisible());
            assertTrue(root.lookup("#entityBrowser").isVisible());
            @SuppressWarnings("unchecked")
            TableView<Entity> entityTable = (TableView<Entity>) root.lookup("#entityTable");
            assertEquals(2, entityTable.getItems().size());

            // Clicking the selected section again must not leave the sidebar without a selection
            pessoas.fire();
            assertTrue(pessoas.isSelected());

            ((ToggleButton) root.lookup("#navDocumentos")).fire();
            assertTrue(root.lookup("#documentsView").isVisible());
            return null;
        }).get(10, TimeUnit.SECONDS);

        WaitForAsyncUtils.waitForFxEvents();
        WaitForAsyncUtils.asyncFx(() -> {
            Hyperlink author = root.lookupAll(".hyperlink").stream()
                    .map(Hyperlink.class::cast)
                    .filter(h -> h.getText().equals("Alcina Dantas"))
                    .findFirst().orElseThrow();
            author.fire();

            assertTrue(((ToggleButton) root.lookup("#navPessoas")).isSelected());
            assertTrue(root.lookup("#entityBrowser").isVisible());
            @SuppressWarnings("unchecked")
            TableView<Entity> entityTable = (TableView<Entity>) root.lookup("#entityTable");
            assertEquals("7", entityTable.getSelectionModel().getSelectedItem().getId());
            return null;
        }).get(10, TimeUnit.SECONDS);
    }
}
