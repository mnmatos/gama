package com.digitallib.manager;

import com.digitallib.exception.RepositoryException;
import com.digitallib.model.Documento;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * Merges one entity into another: every document that points to the source is re-pointed to the
 * target, then the source is deleted. Used to clean up duplicates and to remove records that
 * documents still use.
 */
public final class EntityMerge {

    private EntityMerge() {
    }

    /**
     * Replaces {@code sourceId} by {@code targetId} in every entity reference of the document
     * (authors, publication authors, citations, place of publication), keeping order and
     * without creating duplicates. Returns true if the document changed.
     */
    public static boolean replaceReferences(Documento doc, String sourceId, String targetId) {
        boolean changed = false;

        List<String> autores = replaceIn(doc.getAutores(), sourceId, targetId);
        if (autores != null) { doc.setAutores(autores); changed = true; }

        List<String> autoresPubli = replaceIn(doc.getAutoresPubli(), sourceId, targetId);
        if (autoresPubli != null) { doc.setAutoresPubli(autoresPubli); changed = true; }

        List<String> citacoes = replaceIn(doc.getCitacoes(), sourceId, targetId);
        if (citacoes != null) { doc.setCitacoes(citacoes); changed = true; }

        if (Objects.equals(doc.getLugarPublicacao(), sourceId)) {
            doc.setLugarPublicacao(targetId);
            changed = true;
        }
        return changed;
    }

    /** Returns the new list, or null when the source is not in it. */
    private static List<String> replaceIn(List<String> ids, String sourceId, String targetId) {
        if (ids == null || !ids.contains(sourceId)) return null;
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String id : ids) {
            result.add(sourceId.equals(id) ? targetId : id);
        }
        return new ArrayList<>(result);
    }

    /**
     * Re-points every document referencing {@code sourceId} to {@code targetId}, saves them, and
     * deletes the source. If saving a document fails, the source is NOT deleted, so no document is
     * left pointing to a missing record; documents already saved simply point to the target.
     *
     * @return the number of documents updated
     */
    public static int merge(String sourceId, String targetId, Collection<Documento> documentos) throws RepositoryException {
        if (sourceId == null || targetId == null || sourceId.equals(targetId)) {
            throw new IllegalArgumentException("Source and target must be two different entities");
        }
        int updated = 0;
        for (Documento doc : documentos) {
            if (replaceReferences(doc, sourceId, targetId)) {
                RepositoryManager.updateEntry(doc);
                updated++;
            }
        }
        EntityManager.removeEntry(sourceId);
        return updated;
    }
}
