package com.digitallib.manager.index;

import com.digitallib.model.Documento;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * In-memory reverse index: for each entity id, which documents point to it and in which role.
 * Built from documents already loaded in memory, so it costs no extra disk reads.
 */
public final class EntityReferences {

    public enum Role {
        AUTOR("Autor(a)"),
        AUTOR_PUBLICACAO("Autor(a) da publicação"),
        CITACAO("Citado(a) em"),
        LUGAR_PUBLICACAO("Lugar de publicação");

        private final String label;

        Role(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public record Reference(Documento documento, Role role) {
    }

    private static final EntityReferences EMPTY = new EntityReferences(Map.of());

    private final Map<String, List<Reference>> byEntity;

    private EntityReferences(Map<String, List<Reference>> byEntity) {
        this.byEntity = byEntity;
    }

    public static EntityReferences empty() {
        return EMPTY;
    }

    public static EntityReferences build(Collection<Documento> documentos) {
        // LinkedHashSet keeps document order and drops repeated (document, role) pairs
        Map<String, Set<Reference>> refs = new HashMap<>();
        for (Documento doc : documentos) {
            addAll(refs, doc, doc.getAutores(), Role.AUTOR);
            addAll(refs, doc, doc.getAutoresPubli(), Role.AUTOR_PUBLICACAO);
            addAll(refs, doc, doc.getCitacoes(), Role.CITACAO);
            add(refs, doc, doc.getLugarPublicacao(), Role.LUGAR_PUBLICACAO);
        }
        Map<String, List<Reference>> result = new HashMap<>();
        refs.forEach((id, set) -> result.put(id, List.copyOf(set)));
        return new EntityReferences(result);
    }

    private static void addAll(Map<String, Set<Reference>> refs, Documento doc, List<String> ids, Role role) {
        if (ids == null) return;
        for (String id : ids) add(refs, doc, id, role);
    }

    private static void add(Map<String, Set<Reference>> refs, Documento doc, String id, Role role) {
        if (id == null || id.isBlank()) return;
        refs.computeIfAbsent(id, k -> new LinkedHashSet<>()).add(new Reference(doc, role));
    }

    /** All references to the entity, in document order. */
    public List<Reference> referencesTo(String entityId) {
        if (entityId == null) return List.of();
        return byEntity.getOrDefault(entityId, List.of());
    }

    /** References to the entity grouped by role, in {@link Role} declaration order. */
    public Map<Role, List<Reference>> referencesByRole(String entityId) {
        Map<Role, List<Reference>> grouped = new java.util.EnumMap<>(Role.class);
        for (Reference ref : referencesTo(entityId)) {
            grouped.computeIfAbsent(ref.role(), r -> new ArrayList<>()).add(ref);
        }
        grouped.replaceAll((role, list) -> Collections.unmodifiableList(list));
        return grouped;
    }

    /** Number of distinct documents that point to the entity in any role. */
    public int documentCount(String entityId) {
        return (int) referencesTo(entityId).stream()
                .map(Reference::documento)
                .distinct()
                .count();
    }
}
