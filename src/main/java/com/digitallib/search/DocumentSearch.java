package com.digitallib.search;

import com.digitallib.model.Documento;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Text search over a fixed set of documents. Each field is folded ({@link TextNormalizer}) once,
 * the first time a search needs it, so typing does not re-fold every transcription per key.
 * Build a new instance when the documents change.
 */
public final class DocumentSearch {

    public enum Scope {
        CODE_TITLE("Código e título"),
        TITLE_TRANSCRIPTION("Título e transcrição"),
        ALL("Todos os campos");

        private final String label;

        Scope(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final Function<String, String> entityName;
    private final Map<Documento, Folded> folded = new IdentityHashMap<>();

    /** @param entityName name of the person/place with this id, or null; used to search authors */
    public DocumentSearch(Function<String, String> entityName) {
        this.entityName = entityName;
    }

    /** True when the folded query occurs in one of the scope's fields. An empty query matches everything. */
    public boolean matches(Documento d, String normalizedQuery, Scope scope) {
        if (normalizedQuery.isEmpty()) return true;
        Folded f = folded.computeIfAbsent(d, k -> new Folded());
        if (f.title(d).contains(normalizedQuery)) return true;
        if (scope == Scope.CODE_TITLE || scope == Scope.ALL) {
            if (f.code(d).contains(normalizedQuery)) return true;
        }
        if (scope == Scope.TITLE_TRANSCRIPTION || scope == Scope.ALL) {
            if (f.transcription(d).contains(normalizedQuery)) return true;
        }
        return scope == Scope.ALL && f.other(d).contains(normalizedQuery);
    }

    /**
     * A bit of the transcription around the match, when the transcription is searched and the
     * title alone would not explain why the document matched. Null otherwise.
     */
    public TextNormalizer.Excerpt transcriptionExcerpt(Documento d, String normalizedQuery, Scope scope) {
        if (normalizedQuery.isEmpty() || scope == Scope.CODE_TITLE) return null;
        Folded f = folded.computeIfAbsent(d, k -> new Folded());
        if (f.title(d).contains(normalizedQuery) || !f.transcription(d).contains(normalizedQuery)) return null;
        return TextNormalizer.excerpt(d.getTranscricao(), normalizedQuery, 40);
    }

    /** Folded copies of one document's fields, each made on first use. */
    private final class Folded {
        private String code;
        private String title;
        private String transcription;
        private String other;

        String code(Documento d) {
            if (code == null) code = TextNormalizer.normalize(d.getCodigo());
            return code;
        }

        String title(Documento d) {
            if (title == null) title = TextNormalizer.normalize(join(List.of(nvl(d.getTitulo()), nvl(d.getSubtitulo()))));
            return title;
        }

        String transcription(Documento d) {
            if (transcription == null) transcription = TextNormalizer.normalize(d.getTranscricao());
            return transcription;
        }

        String other(Documento d) {
            if (other == null) {
                List<String> parts = new ArrayList<>(List.of(
                        nvl(d.getDescricao()),
                        nvl(d.getTestemunho()),
                        nvl(d.getEncontradoEm()),
                        nvl(d.getInstituicaoCustodia()),
                        nvl(d.getDataAproximada()),
                        nvl(d.getTituloPublicacao()),
                        nvl(d.getSubtituloPublicacao()),
                        nvl(d.getEditora()),
                        nvl(d.getVolume()),
                        nvl(d.getSecao()),
                        nvl(d.getTema()),
                        nvl(d.getGrupo())));
                parts.addAll(nvlList(d.getPalavrasChave()));
                // people and the place of publication are stored as ids: search their names
                List<String> ids = new ArrayList<>();
                ids.addAll(nvlList(d.getAutores()));
                ids.addAll(nvlList(d.getAutoresPubli()));
                ids.addAll(nvlList(d.getCitacoes()));
                if (d.getLugarPublicacao() != null) ids.add(d.getLugarPublicacao());
                for (String id : ids) parts.add(nvl(entityName.apply(id)));
                other = TextNormalizer.normalize(join(parts));
            }
            return other;
        }
    }

    // A separator no query can contain, so a match never spans two fields
    private static String join(List<String> parts) {
        return String.join("\u0000", parts);
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }

    private static List<String> nvlList(List<String> l) {
        return l == null ? List.of() : l;
    }
}
