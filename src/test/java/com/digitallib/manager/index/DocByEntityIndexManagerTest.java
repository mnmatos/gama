package com.digitallib.manager.index;

import com.digitallib.model.Documento;
import com.digitallib.model.IndexElement;
import com.digitallib.model.entity.Pessoa;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DocByEntityIndexManagerTest {
    @Test
    void indexesCitationsFromTheProvidedEntitySnapshot() throws Exception {
        Documento first = new Documento();
        first.setCodigo("ONE");
        first.setTitulo("Primeiro");
        first.setCitacoes(List.of("12", "1", "12"));
        Documento second = new Documento();
        second.setCodigo("TWO");
        second.setCitacoes(List.of("1"));
        Documento withoutCitations = new Documento();
        DocByEntityIndexManager manager = new DocByEntityIndexManager();

        Map<String, List<IndexElement>> index = manager.getResumeIndexTypeList(
                List.of(first, second, withoutCitations),
                List.of(new Pessoa("A", "", "1"), new Pessoa("B", "", "12")));
        assertEquals(List.of("ONE", "TWO"), index.get("1").stream().map(IndexElement::getCodigo).toList());
        assertEquals(List.of("ONE", "ONE"), index.get("12").stream().map(IndexElement::getCodigo).toList());

    }

    @Test
    void skipsCitationsOfMissingEntitiesInsteadOfFailing() throws Exception {
        // e.g. an entity deleted while documents still cite it
        Documento doc = new Documento();
        doc.setCodigo("ONE");
        doc.setCitacoes(Arrays.asList("missing", null, "1"));
        DocByEntityIndexManager manager = new DocByEntityIndexManager();

        Map<String, List<IndexElement>> index = manager.getResumeIndexTypeList(
                List.of(doc), List.of(new Pessoa("A", "", "1")));

        assertEquals(Set.of("1"), index.keySet());
    }
}
