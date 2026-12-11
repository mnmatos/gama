package com.digitallib.manager.index;

import com.digitallib.manager.index.EntityReferences.Reference;
import com.digitallib.manager.index.EntityReferences.Role;
import com.digitallib.model.Documento;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EntityReferencesTest {

    private static Documento doc(String codigo) {
        Documento d = new Documento();
        d.setCodigo(codigo);
        return d;
    }

    @Test
    void indexesEveryRoleAndCountsDistinctDocuments() {
        Documento a = doc("A");
        a.setAutores(List.of("1"));
        a.setCitacoes(List.of("1", "2"));
        Documento b = doc("B");
        b.setAutoresPubli(List.of("1"));
        b.setLugarPublicacao("3");

        EntityReferences refs = EntityReferences.build(List.of(a, b));

        assertEquals(List.of(new Reference(a, Role.AUTOR), new Reference(a, Role.CITACAO),
                new Reference(b, Role.AUTOR_PUBLICACAO)), refs.referencesTo("1"));
        assertEquals(2, refs.documentCount("1")); // A counted once despite two roles
        assertEquals(List.of(new Reference(a, Role.CITACAO)), refs.referencesTo("2"));
        assertEquals(List.of(new Reference(b, Role.LUGAR_PUBLICACAO)), refs.referencesTo("3"));
    }

    @Test
    void groupsByRoleInDeclarationOrder() {
        Documento a = doc("A");
        a.setCitacoes(List.of("1"));
        Documento b = doc("B");
        b.setAutores(List.of("1"));

        Map<Role, List<Reference>> byRole = EntityReferences.build(List.of(a, b)).referencesByRole("1");

        assertEquals(List.of(Role.AUTOR, Role.CITACAO), new ArrayList<>(byRole.keySet()));
        assertEquals(List.of(new Reference(b, Role.AUTOR)), byRole.get(Role.AUTOR));
    }

    @Test
    void ignoresDuplicatesNullsAndBlanks() {
        Documento a = doc("A");
        List<String> autores = new ArrayList<>();
        autores.add("1");
        autores.add("1");
        autores.add(null);
        autores.add(" ");
        a.setAutores(autores);
        Documento empty = doc("B"); // every list null

        EntityReferences refs = EntityReferences.build(List.of(a, empty));

        assertEquals(1, refs.referencesTo("1").size());
        assertTrue(refs.referencesTo("missing").isEmpty());
        assertTrue(refs.referencesTo(null).isEmpty());
        assertEquals(0, refs.documentCount("missing"));
    }
}
