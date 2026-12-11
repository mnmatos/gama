package com.digitallib.manager.index;

import com.digitallib.exception.RepositoryException;
import com.digitallib.manager.EntityManager;
import com.digitallib.model.Documento;
import com.digitallib.model.IndexElement;
import com.digitallib.model.entity.Entity;
import com.digitallib.model.indexes.Index;

import com.digitallib.utils.RobustFileDeleter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static com.digitallib.JsonGenerator.GenerateJsonFromDoc;

public class DocByEntityIndexManager extends IndexManager<Entity> {

    private static final Logger logger = LogManager.getLogger(DocByEntityIndexManager.class);

    public final String SUB_REPO = "/docByEntity";
    Map<String, Entity> entityMap = new HashMap<>();

    public void updateIndex(List<Documento> documentos) throws RepositoryException {
        updateIndex(documentos, EntityManager.getEntries());
    }

    public void updateIndex(List<Documento> documentos, List<Entity> entities) throws RepositoryException {
        try {
            Map<String, List<IndexElement>> docByIndex = getResumeIndexTypeList(documentos, entities);
            Files.createDirectories(getRepoPath(REPO));
            for (Map.Entry<String, List<IndexElement>> entry : docByIndex.entrySet()) {
                String jsonText = GenerateJsonFromDoc(new Index(entry.getValue()));
                saveFiles(getIndexName(entityMap.get(entry.getKey())), jsonText);
            }
            removeStaleIndexes(docByIndex.keySet());
        } catch (IOException e) {
            throw new RepositoryException("Failed to update DocByEntity index", e);
        }
    }

    /** Deletes index files of entities no longer cited by any document (or deleted). */
    void removeStaleIndexes(Set<String> currentIds) throws IOException {
        List<Path> stale;
        try (Stream<Path> files = Files.list(getRepoPath(REPO))) {
            stale = files.filter(p -> p.getFileName().toString().endsWith(".json"))
                    .filter(p -> !currentIds.contains(p.getFileName().toString().replaceFirst("\\.json$", "")))
                    .toList();
        }
        for (Path path : stale) {
            RobustFileDeleter.delete(path);
        }
    }

    @Override
    protected String getSubRepoFolder() {
        return SUB_REPO;
    }

    @Override
    protected String getIndexName(Entity indexObj) {
        return indexObj.getId();
    }

    Map<String, List<IndexElement>> getResumeIndexTypeList(List<Documento> documentos, List<Entity> entities) throws RepositoryException {
        entityMap.clear();
        for (Entity entity : entities) {
            entityMap.putIfAbsent(entity.getId(), entity);
        }
        Map<String, List<IndexElement>> resumes = new HashMap<>();
        for (Documento documento : documentos) {
            if (documento.getCitacoes() == null) continue;
            for (String id : documento.getCitacoes()) {
                if (id == null || !entityMap.containsKey(id)) {
                    // Dangling reference, e.g. the entity was deleted while still cited: skip it
                    // rather than failing the whole rebuild.
                    logger.warn("Documento {} cita entidade inexistente: {}", documento.getCodigo(), id);
                    continue;
                }
                resumes.computeIfAbsent(id, key -> new ArrayList<>())
                        .add(new IndexElement(documento.getTitulo(), documento.getCodigo()));
            }
        }
        return resumes;
    }
}
