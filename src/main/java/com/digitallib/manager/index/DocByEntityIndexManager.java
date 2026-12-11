package com.digitallib.manager.index;

import com.digitallib.exception.RepositoryException;
import com.digitallib.manager.EntityManager;
import com.digitallib.model.Documento;
import com.digitallib.model.IndexElement;
import com.digitallib.model.entity.Entity;
import com.digitallib.model.indexes.Index;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.digitallib.JsonGenerator.GenerateJsonFromDoc;

public class DocByEntityIndexManager extends IndexManager<Entity> {

    public final String SUB_REPO = "/docByEntity";
    Map<String, Entity> entityMap = new HashMap<>();

    public void updateIndex(List<Documento> documentos) throws RepositoryException {
        updateIndex(documentos, EntityManager.getEntries());
    }

    public void updateIndex(List<Documento> documentos, List<Entity> entities) throws RepositoryException {
        try {
            Map<String, List<IndexElement>> docByIndex = getResumeIndexTypeList(documentos, entities);
            for (Map.Entry<String, List<IndexElement>> entry : docByIndex.entrySet()) {
                String jsonText = GenerateJsonFromDoc(new Index(entry.getValue()));
                Files.createDirectories(getRepoPath(REPO));
                saveFiles(getIndexName(entityMap.get(entry.getKey())), jsonText);
            }
        } catch (IOException e) {
            throw new RepositoryException("Failed to update DocByEntity index", e);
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
                Entity entity = entityMap.get(id);
                if (id == null || entity == null) {
                    throw new RepositoryException("Entity not found while building index: " + id);
                }
                resumes.computeIfAbsent(id, key -> new ArrayList<>())
                        .add(new IndexElement(documento.getTitulo(), documento.getCodigo()));
            }
        }
        return resumes;
    }
}
