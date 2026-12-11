package com.digitallib.manager;

import com.digitallib.exception.RepositoryException;
import com.digitallib.model.Documento;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EntityMergeTest {

    private static Documento doc(String codigo) {
        Documento d = new Documento();
        d.setCodigo(codigo);
        return d;
    }

    @Test
    void replacesEveryRoleKeepingOrderWithoutDuplicates() {
        Documento d = doc("A");
        d.setAutores(new ArrayList<>(List.of("3", "1", "2")));
        d.setAutoresPubli(new ArrayList<>(List.of("1")));
        d.setCitacoes(new ArrayList<>(List.of("2", "1"))); // target already cited
        d.setLugarPublicacao("1");

        assertTrue(EntityMerge.replaceReferences(d, "1", "2"));

        assertEquals(List.of("3", "2"), d.getAutores());
        assertEquals(List.of("2"), d.getAutoresPubli());
        assertEquals(List.of("2"), d.getCitacoes());
        assertEquals("2", d.getLugarPublicacao());
    }

    @Test
    void leavesDocumentsWithoutTheSourceUntouched() {
        Documento d = doc("A");
        List<String> autores = new ArrayList<>(List.of("5"));
        d.setAutores(autores);

        assertFalse(EntityMerge.replaceReferences(d, "1", "2"));
        assertSame(autores, d.getAutores());
        assertNull(d.getCitacoes());
        assertNull(d.getLugarPublicacao());
    }

    @Test
    void savesChangedDocumentsThenDeletesSource() throws Exception {
        Documento uses = doc("A");
        uses.setCitacoes(new ArrayList<>(List.of("1")));
        Documento other = doc("B");
        other.setCitacoes(new ArrayList<>(List.of("9")));

        try (MockedStatic<RepositoryManager> repo = mockStatic(RepositoryManager.class);
             MockedStatic<EntityManager> entities = mockStatic(EntityManager.class)) {
            assertEquals(1, EntityMerge.merge("1", "2", List.of(uses, other)));

            repo.verify(() -> RepositoryManager.updateEntry(uses));
            repo.verify(() -> RepositoryManager.updateEntry(other), never());
            entities.verify(() -> EntityManager.removeEntry("1"));
        }
    }

    @Test
    void keepsSourceWhenADocumentCannotBeSaved() {
        Documento uses = doc("A");
        uses.setAutores(new ArrayList<>(List.of("1")));

        try (MockedStatic<RepositoryManager> repo = mockStatic(RepositoryManager.class);
             MockedStatic<EntityManager> entities = mockStatic(EntityManager.class)) {
            repo.when(() -> RepositoryManager.updateEntry(any())).thenThrow(new RepositoryException("disk full"));

            assertThrows(RepositoryException.class, () -> EntityMerge.merge("1", "2", List.of(uses)));
            entities.verify(() -> EntityManager.removeEntry(any()), never());
        }
    }

    @Test
    void rejectsMergingIntoItself() {
        assertThrows(IllegalArgumentException.class, () -> EntityMerge.merge("1", "1", List.of()));
    }
}
