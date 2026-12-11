package com.digitallib;

import com.digitallib.model.entity.Entity;
import com.digitallib.model.entity.EntityType;
import com.digitallib.model.entity.Instituicao;
import com.digitallib.model.entity.Local;
import com.digitallib.model.entity.Pessoa;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(ApplicationExtension.class)
class EntityPickerUITest {

    private EntityPicker authors;
    private EntityPicker citations;
    private EntityPicker place;
    private final AtomicInteger loads = new AtomicInteger();

    @Start
    void start(Stage stage) {
        List<Entity> all = List.of(
                new Pessoa("João da Silva", null, "1"),
                new Pessoa("Maria João", null, "2"),
                new Pessoa("Ana", null, "3"),
                new Instituicao("Folha do Norte", null, "4"),
                new Local("Feira de Santana", null, "5"),
                new Local("Salvador", null, "6"));
        EntityPicker.Catalog catalog = new EntityPicker.Catalog(() -> {
            loads.incrementAndGet();
            return all;
        });

        authors = new EntityPicker();
        authors.configure(EnumSet.of(EntityType.PESSOA), false, catalog);
        citations = new EntityPicker();
        citations.configure(EnumSet.allOf(EntityType.class), false, catalog);
        place = new EntityPicker();
        place.configure(EnumSet.of(EntityType.LOCAL), true, catalog);

        stage.setScene(new Scene(new VBox(10, authors, citations, place), 500, 400));
        stage.show();
    }

    private static List<String> chipTexts(EntityPicker picker) {
        // each chip is an HBox: [name link or missing label, × button]
        return picker.lookupAll(".chip").stream()
                .map(chip -> ((javafx.scene.layout.HBox) chip).getChildren().get(0))
                .map(n -> n instanceof Hyperlink h ? h.getText() : ((Label) n).getText())
                .toList();
    }

    @Test
    void keepsOrderSkipsDuplicatesAndShowsMissingIds() throws Exception {
        WaitForAsyncUtils.asyncFx(() -> {
            authors.setSelectedIds(List.of("3", "1", "3", "99"));
            assertEquals(List.of("3", "1", "99"), authors.getSelectedIds());
            assertEquals(List.of("Ana", "João da Silva", "⚠ Registro inexistente (#99)"), chipTexts(authors));
            return null;
        }).get(10, TimeUnit.SECONDS);
    }

    @Test
    void suggestsByTypeIgnoringAccentsWithPrefixMatchesFirst() throws Exception {
        WaitForAsyncUtils.asyncFx(() -> {
            assertEquals(List.of("João da Silva", "Maria João"),
                    authors.matches("joao").stream().map(Entity::getName).toList());
            assertTrue(authors.matches("folha").isEmpty()); // institution: not an author
            assertEquals(List.of("Folha do Norte"),
                    citations.matches("folha").stream().map(Entity::getName).toList());

            authors.setSelectedIds(List.of("1"));
            assertEquals(List.of("Maria João"), authors.matches("joao").stream().map(Entity::getName).toList());
            return null;
        }).get(10, TimeUnit.SECONDS);
        assertEquals(1, loads.get()); // catalog shared and loaded once
    }

    @Test
    void typingAndEnterAddsTheFirstMatch() throws Exception {
        WaitForAsyncUtils.asyncFx(() -> {
            TextField input = (TextField) authors.lookup(".entity-picker-input");
            input.requestFocus();
            input.setText("ana");
            return null;
        }).get(10, TimeUnit.SECONDS);
        WaitForAsyncUtils.waitForFxEvents();
        WaitForAsyncUtils.asyncFx(() -> {
            TextField input = (TextField) authors.lookup(".entity-picker-input");
            input.fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED,
                    "", "", javafx.scene.input.KeyCode.ENTER, false, false, false, false));
            assertEquals(List.of("3"), authors.getSelectedIds());
            assertEquals("", input.getText());
            return null;
        }).get(10, TimeUnit.SECONDS);
    }

    @Test
    void singleValueReplacesAndHidesTheInputUntilRemoved() throws Exception {
        WaitForAsyncUtils.asyncFx(() -> {
            Node input = place.lookup(".entity-picker-input");
            assertTrue(input.isVisible());
            place.add(place.matches("feira").get(0));
            assertEquals("5", place.getSelectedId());
            assertFalse(input.isVisible());

            place.add(place.matches("salvador").get(0));
            assertEquals(List.of("6"), place.getSelectedIds());

            ((javafx.scene.control.Button) place.lookup(".chip-remove")).fire();
            assertNull(place.getSelectedId());
            assertTrue(input.isVisible());
            return null;
        }).get(10, TimeUnit.SECONDS);
    }
}
