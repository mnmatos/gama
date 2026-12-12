package com.digitallib.search;

import com.digitallib.model.Documento;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.digitallib.search.DocumentSearch.Scope.*;
import static org.junit.jupiter.api.Assertions.*;

class DocumentSearchTest {

    private final Documento doc = new Documento();
    private final DocumentSearch search = new DocumentSearch(Map.of("p1", "Helena Duarte", "l1", "Salvador")::get);

    DocumentSearchTest() {
        doc.setCodigo("01d.0007");
        doc.setTitulo("Notas para um Teatro");
        doc.setTranscricao("Primeira linha.\nA cena abre num palco vazio, à noite, com a luz acesa.");
        doc.setEncontradoEm("Biblioteca Central");
        doc.setAutores(List.of("p1", "missing"));
    }

    private boolean finds(String query, DocumentSearch.Scope scope) {
        return search.matches(doc, TextNormalizer.normalize(query), scope);
    }

    @Test
    void eachScopeLooksInItsFields() {
        assertTrue(finds("", CODE_TITLE));
        assertTrue(finds("teatro", CODE_TITLE));
        assertTrue(finds("01D.00", CODE_TITLE));
        assertFalse(finds("palco", CODE_TITLE));

        assertTrue(finds("PALCO", TITLE_TRANSCRIPTION));
        assertFalse(finds("01d", TITLE_TRANSCRIPTION));

        assertTrue(finds("biblioteca", ALL));
        assertTrue(finds("duarte", ALL));
        assertTrue(finds("01d", ALL));
        assertFalse(finds("biblioteca", TITLE_TRANSCRIPTION));
    }

    @Test
    void ignoresAccentsAndCase() {
        assertTrue(finds("a NOITE", TITLE_TRANSCRIPTION));
        assertTrue(finds("à noite", TITLE_TRANSCRIPTION));
    }

    @Test
    void matchDoesNotSpanTwoFields() {
        assertFalse(finds("central duarte", ALL));
    }

    @Test
    void excerptShowsTheMatchInItsOriginalSpelling() {
        TextNormalizer.Excerpt e = search.transcriptionExcerpt(doc, TextNormalizer.normalize("a noite"), TITLE_TRANSCRIPTION);
        assertNotNull(e);
        assertEquals("à noite", e.match());
        assertTrue(e.before().endsWith("vazio, "), e.before());
        assertFalse(e.before().contains("\n"));
        assertNull(search.transcriptionExcerpt(doc, "teatro", TITLE_TRANSCRIPTION), "title already explains the match");
        assertNull(search.transcriptionExcerpt(doc, "palco", CODE_TITLE));
    }

    @Test
    void handlesEmptyDocuments() {
        Documento empty = new Documento();
        assertFalse(search.matches(empty, "x", ALL));
        assertNull(search.transcriptionExcerpt(empty, "x", ALL));
    }

    @Test
    void allFieldsCoversPublicationDetailsKeywordsAndPlace() {
        doc.setTestemunho("Datiloscrito");
        doc.setSubtituloPublicacao("Suplemento cultural");
        doc.setEditora("Edições Macunaíma");
        doc.setPalavrasChave(List.of("encenação"));
        doc.setLugarPublicacao("l1");
        for (String q : List.of("datiloscrito", "suplemento", "macunaima", "encenacao", "salvador")) {
            assertTrue(finds(q, ALL), q);
            assertFalse(finds(q, CODE_TITLE), q);
        }
    }
}
