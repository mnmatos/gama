package com.digitallib;

import com.digitallib.manager.CategoryManager;
import com.digitallib.manager.EntityManager;
import com.digitallib.manager.MultiSourcedDocumentManager;
import com.digitallib.manager.RepositoryManager;
import com.digitallib.manager.index.DocByEntityIndexManager;
import com.digitallib.manager.index.EntityIndexManager;
import com.digitallib.manager.index.SubClassIndexManager;
import com.digitallib.model.Classe;
import com.digitallib.model.DataDocumento;
import com.digitallib.model.Documento;
import com.digitallib.model.entity.Entity;
import com.digitallib.model.entity.Genero;
import com.digitallib.model.entity.Pessoa;
import com.digitallib.search.DocumentSearch;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.FlowPane;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(ApplicationExtension.class)
class SearchFiltersUITest {
    private MockedStatic<RepositoryManager> repository;
    private MockedStatic<MultiSourcedDocumentManager> groups;
    private MockedStatic<EntityManager> entities;
    private MockedConstruction<SubClassIndexManager> subclasses;
    private MockedConstruction<DocByEntityIndexManager> documentsByEntity;
    private MockedConstruction<EntityIndexManager> entityIndexes;
    private final List<Documento> documents = new ArrayList<>();
    private Parent root;

    private Documento doc(String code, String ano, Integer mes, boolean incerta, String autor) {
        Documento d = new Documento();
        d.setCodigo(code);
        d.setTitulo("Título " + code);
        d.setClasseProducao(new CategoryManager().getClasseForIndex(0));
        if (ano != null) {
            DataDocumento data = new DataDocumento(null, mes, ano);
            data.setDataIncerta(incerta);
            d.setDataDocumento(data);
        }
        if (autor != null) d.setAutores(List.of(autor));
        documents.add(d);
        return d;
    }

    private static Pessoa pessoa(String id, String name, LocalDate born) {
        Pessoa p = new Pessoa();
        p.setId(id);
        p.setName(name);
        p.setGenero(Genero.FEMININO);
        p.setDataNascimento(born);
        return p;
    }

    @Start
    void start(Stage stage) throws Exception {
        doc("A", "1955", null, false, "p1");
        doc("B", "1964", 5, false, "p1").setTranscricao("A cena abre num palco vazio.");
        doc("C", "1968", null, true, "p2");
        doc("D", null, null, false, null);
        List<Entity> people = List.of(
                pessoa("p1", "Helena Duarte", LocalDate.of(1921, 2, 4)),
                pessoa("p2", "Marta Seixas", LocalDate.of(1890, 1, 1)));

        repository = mockStatic(RepositoryManager.class);
        groups = mockStatic(MultiSourcedDocumentManager.class);
        entities = mockStatic(EntityManager.class);
        subclasses = mockConstruction(SubClassIndexManager.class);
        documentsByEntity = mockConstruction(DocByEntityIndexManager.class);
        entityIndexes = mockConstruction(EntityIndexManager.class);
        repository.when(RepositoryManager::getEntries).thenAnswer(i -> new ArrayList<>(documents));
        repository.when(RepositoryManager::getEntriesWithFailures).thenAnswer(i -> new ArrayList<>(documents));
        repository.when(RepositoryManager::getFailedDocuments).thenReturn(List.of());
        groups.when(MultiSourcedDocumentManager::getEntries).thenReturn(List.of());
        entities.when(EntityManager::getEntries).thenReturn(people);

        root = FXMLLoader.load(getClass().getResource("/com/digitallib/DocumentList.fxml"));
        stage.setScene(new Scene(root));
        stage.show();
    }

    @AfterEach
    void closeMocks() throws Exception {
        WaitForAsyncUtils.asyncFx(() -> {
            Window.getWindows().stream().filter(w -> w instanceof Popup).toList().forEach(Window::hide);
            entityIndexes.close();
            documentsByEntity.close();
            subclasses.close();
            entities.close();
            groups.close();
            repository.close();
        }).get(10, TimeUnit.SECONDS);
    }

    @SuppressWarnings("unchecked")
    private TableView<Documento> table() {
        return (TableView<Documento>) root.lookup("#tabelaPoemas");
    }

    private List<String> codes() {
        return table().getItems().stream().map(Documento::getCodigo).collect(Collectors.toList());
    }

    /** Tag texts in the filter bar of the documents view or of the entity browser. */
    private List<String> chipTexts(String view) {
        return ((FlowPane) root.lookup(view).lookup("#activeFilters")).getChildren().stream()
                .flatMap(n -> n.lookupAll(".chip-name").stream())
                .map(n -> ((Label) n).getText()).toList();
    }

    private Parent popupRoot() {
        return Window.getWindows().stream().filter(w -> w instanceof Popup && w.isShowing())
                .map(w -> w.getScene().getRoot()).findFirst().orElseThrow();
    }

    private static Button button(Parent parent, String text) {
        return parent.lookupAll(".button").stream()
                .filter(n -> n instanceof Button b && b.getText().equals(text))
                .map(n -> (Button) n).findFirst().orElseThrow();
    }

    @Test
    void dateRangeSearchScopeAndTags() throws Exception {
        WaitForAsyncUtils.asyncFx(() -> {
            TableColumn<Documento, ?> dateColumn = table().getColumns().stream()
                    .filter(c -> c.getText().equals("Data")).findFirst().orElseThrow();
            Object span = dateColumn.getCellObservableValue(documents.get(1)).getValue();
            assertEquals("05/1964", ((com.digitallib.search.DateSpan) span).format());
            assertEquals(List.of("A", "B", "C", "D"), codes());

            Button dateButton = (Button) root.lookup("#dateButton");
            dateButton.fire();
            Parent popup = popupRoot();
            ((TextField) popup.lookup("#dateFrom")).setText("1960");
            ((TextField) popup.lookup("#dateTo")).setText("1969");
            assertTrue(popup.lookupAll(".label").stream()
                    .anyMatch(n -> ((Label) n).getText().equals("2 documentos")), "live count in the popup");
            button(popup, "Aplicar").fire();

            assertEquals(List.of("B", "C"), codes());
            assertEquals("Data: 1960–1969 ▾", dateButton.getText());
            assertEquals(List.of("Data 1960–1969"), chipTexts("#documentsView"));

            // Leaving out uncertain dates
            dateButton.fire();
            popup = popupRoot();
            popup.lookupAll(".check-box").stream().map(n -> (CheckBox) n)
                    .filter(c -> c.getText().startsWith("Incluir datas aproximadas")).findFirst().orElseThrow()
                    .setSelected(false);
            button(popup, "Aplicar").fire();
            assertEquals(List.of("B"), codes());

            // Search in the transcription
            @SuppressWarnings("unchecked")
            ComboBox<DocumentSearch.Scope> scope = (ComboBox<DocumentSearch.Scope>) root.lookup("#searchScope");
            TextField search = (TextField) root.lookup("#filtroCodigo");
            search.setText("palco");
            assertEquals(List.of(), codes(), "code and title only by default");
            scope.setValue(DocumentSearch.Scope.TITLE_TRANSCRIPTION);
            assertEquals(List.of("B"), codes());
            assertEquals(2, chipTexts("#documentsView").size());

            // Removing the date tag keeps the search
            Button removeDate = (Button) ((FlowPane) root.lookup("#documentsView").lookup("#activeFilters")).getChildren().stream()
                    .filter(n -> n.lookup(".chip-name") instanceof Label l && l.getText().startsWith("Data"))
                    .findFirst().orElseThrow().lookup(".chip-remove");
            removeDate.fire();
            assertEquals("Data ▾", dateButton.getText());
            assertEquals(List.of("B"), codes());
            search.clear();
            assertEquals(4, codes().size());
            assertFalse(root.lookup("#documentsView").lookup("#activeFilters").isVisible());
            return null;
        }).get(20, TimeUnit.SECONDS);
    }

    @Test
    void peopleFiltersLeadToTheirDocuments() throws Exception {
        WaitForAsyncUtils.asyncFx(() -> {
            ((ToggleButton) root.lookup("#navPessoas")).fire();
            @SuppressWarnings("unchecked")
            TableView<Entity> people = (TableView<Entity>) root.lookup("#entityTable");
            assertEquals(2, people.getItems().size());

            ToggleButton filters = (ToggleButton) root.lookup("#filtersToggle");
            filters.fire();
            assertTrue(root.lookup("#filterScroll").isVisible());
            ((TextField) root.lookup("#vivaEm")).setText("1930");
            assertEquals(List.of("Helena Duarte", "Marta Seixas"),
                    people.getItems().stream().map(Entity::getName).sorted().toList());
            ((TextField) root.lookup("#nascDe")).setText("1900");
            assertEquals(List.of("Helena Duarte"), people.getItems().stream().map(Entity::getName).toList());
            assertEquals(List.of("Nascimento desde 1900", "Viva em 1930"), chipTexts("#entityBrowser"));

            Button showDocs = (Button) root.lookup("#showDocumentsButton");
            assertTrue(showDocs.isVisible());
            assertEquals("Ver documentos desta pessoa →", showDocs.getText());
            showDocs.fire();

            assertTrue(((ToggleButton) root.lookup("#navDocumentos")).isSelected());
            assertEquals(List.of("A", "B"), codes());
            Node documentChips = root.lookup("#documentsView").lookup("#activeFilters");
            assertTrue(((FlowPane) documentChips).getChildren().stream()
                    .anyMatch(n -> n.lookup(".chip-name") instanceof Label l && l.getText().equals("Pessoa: Helena Duarte")));
            return null;
        }).get(20, TimeUnit.SECONDS);
    }
}
