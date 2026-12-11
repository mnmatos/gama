package com.digitallib.code;

import com.digitallib.exception.ValidationException;
import com.digitallib.model.Classe;
import com.digitallib.model.DataDocumento;
import com.digitallib.model.Documento;
import com.digitallib.model.SubClasse;
import com.digitallib.manager.ProjectManager;
import com.digitallib.model.Project;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

class ConfigurableCodeGeneratorTest {

    // The prefix comes from the ProjectManager singleton; set it here instead of relying on
    // another test having run first (the test order differs between machines).
    @BeforeEach
    void selectProject() {
        ProjectManager.getInstance().setCurrentProject(new Project("Test Project", "/tmp/test", "AAD"));
    }

    @AfterEach
    void clearProject() {
        ProjectManager.getInstance().setCurrentProject(null);
        System.clearProperty("selected.project.path");
        System.clearProperty("acervo");
    }

    private static Documento getBasicDocumento() {
        Documento documento = new Documento();
        SubClasse testSubClass = new SubClasse("01a", "poesia", "Test sub", new ArrayList<>());
        documento.setClasseProducao(new Classe("01", "producao_intelectual", "Test Class", Collections.singletonList(testSubClass)));
        documento.setSubClasseProducao(testSubClass);
        documento.setTitulo("Test Tittle");
        documento.setEncontradoEm("Test Encontrado Em");
        documento.setEncontradoEm("Test Instituicao");
        documento.setDataDocumento(new DataDocumento(5, 5, "2015"));
        return documento;
    }

    @Test
    void generateCodeWithoutAppendix() throws ValidationException {
        Documento documento = getBasicDocumento();
        documento.getClasseProducao().setFormat("titulo.data.encontrado_em.instituicao");

        ConfigurableCodeGenerator codeGenerator = new ConfigurableCodeGenerator();
        String codigo = codeGenerator.generateCodeWithoutAppendix(documento);
        assertEquals("AAD.01a.TT.15.TI.SL", codigo);

        documento.getClasseProducao().setFormat("titulo.data.instituicao");
        codigo = codeGenerator.generateCodeWithoutAppendix(documento);
        assertEquals("AAD.01a.TT.15.SL", codigo);

        documento.getClasseProducao().setFormat("titulo");
        codigo = codeGenerator.generateCodeWithoutAppendix(documento);
        assertEquals("AAD.01a.TT", codigo);

        documento.getClasseProducao().setFormat("titulo.data.encontrado_em");
        codigo = codeGenerator.generateCodeWithoutAppendix(documento);
        assertEquals("AAD.01a.TT.15.TI", codigo);
    }
}