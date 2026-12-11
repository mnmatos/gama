package com.digitallib.manager.index;

import com.digitallib.model.Documento;
import com.digitallib.model.entity.Pessoa;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class IndexLocationTest {

    @TempDir
    Path project;
    private String previousProject;

    @BeforeEach
    void selectProject() {
        previousProject = System.getProperty("selected.project.path");
        System.setProperty("selected.project.path", project.toString());
    }

    @AfterEach
    void restoreProject() {
        if (previousProject == null) System.clearProperty("selected.project.path");
        else System.setProperty("selected.project.path", previousProject);
    }

    @Test
    void writesIndexesInsideTheSelectedProject() throws Exception {
        Pessoa pessoa = new Pessoa("A", "", "1");
        new EntityIndexManager().updateIndex(List.of(pessoa));

        assertTrue(Files.exists(project.resolve("repo/index/entity/PESSOA.json")));
    }

    @Test
    void removesCitationIndexesOfEntitiesNoLongerCited() throws Exception {
        Documento doc = new Documento();
        doc.setCodigo("ONE");
        doc.setCitacoes(List.of("1"));
        List<com.digitallib.model.entity.Entity> entities = List.of(new Pessoa("A", "", "1"), new Pessoa("B", "", "2"));
        DocByEntityIndexManager manager = new DocByEntityIndexManager();

        manager.updateIndex(List.of(doc), entities);
        Path cited = project.resolve("repo/index/docByEntity/1.json");
        assertTrue(Files.exists(cited));

        doc.setCitacoes(List.of("2"));
        manager.updateIndex(List.of(doc), entities);
        assertFalse(Files.exists(cited));
        assertTrue(Files.exists(project.resolve("repo/index/docByEntity/2.json")));
    }
}
