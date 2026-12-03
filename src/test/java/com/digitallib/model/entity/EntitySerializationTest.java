package com.digitallib.model.entity;
import com.digitallib.JsonGenerator;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;
class EntitySerializationTest {
    @Test
    void readsLegacyPessoaWithoutNewFields() throws Exception {
        Entity e = JsonGenerator.GenerateEntityFromJson("{\"type\":\"PESSOA\",\"name\":\"Ana\",\"description\":\"d\",\"id\":\"0\"}");
        Pessoa p = assertInstanceOf(Pessoa.class, e);
        assertEquals(EntityType.PESSOA, p.getType());
        assertEquals(Genero.NAO_DEFINIDO, p.getGenero());
    }
    @Test
    void readsLegacyTextGenero() throws Exception {
        Pessoa p = (Pessoa) JsonGenerator.GenerateEntityFromJson("{\"type\":\"PESSOA\",\"name\":\"Ana\",\"genero\":\"Masculino\",\"id\":\"1\"}");
        assertEquals(Genero.MASCULINO, p.getGenero());
        p = (Pessoa) JsonGenerator.GenerateEntityFromJson("{\"type\":\"PESSOA\",\"name\":\"Ana\",\"genero\":\"Não definido\",\"id\":\"1\"}");
        assertEquals(Genero.NAO_DEFINIDO, p.getGenero());
        p = (Pessoa) JsonGenerator.GenerateEntityFromJson("{\"type\":\"PESSOA\",\"name\":\"Ana\",\"genero\":null,\"id\":\"1\"}");
        assertEquals(Genero.NAO_DEFINIDO, p.getGenero());
    }
    @Test
    void readsLegacyAutorAsPessoa() throws Exception {
        Entity e = JsonGenerator.GenerateEntityFromJson("{\"type\":\"AUTOR\",\"name\":\"Ana\",\"description\":\"d\",\"id\":\"0\"}");
        Pessoa p = assertInstanceOf(Pessoa.class, e);
        assertEquals(EntityType.PESSOA, p.getType());
        assertTrue(JsonGenerator.GenerateJsonFromDoc(p).contains("\"type\":\"PESSOA\""));
    }

    @Test
    void readsOtherTypes() throws Exception {
        assertInstanceOf(Local.class, JsonGenerator.GenerateEntityFromJson("{\"type\":\"LOCAL\",\"name\":\"X\",\"id\":\"2\"}"));
        assertInstanceOf(Instituicao.class, JsonGenerator.GenerateEntityFromJson("{\"type\":\"INSTITUICAO\",\"name\":\"X\",\"id\":\"3\"}"));
    }
    @Test
    void roundTripPessoa() throws Exception {
        Pessoa p = new Pessoa("Ana", "d", "5");
        p.setGenero(Genero.FEMININO);
        p.setDataNascimento(LocalDate.of(1900, 5, 3));
        p.setLocalNascimento("Feira");
        String json = JsonGenerator.GenerateJsonFromDoc(p);
        assertTrue(json.contains("\"type\":\"PESSOA\""));
        Pessoa back = (Pessoa) JsonGenerator.GenerateEntityFromJson(json);
        assertEquals(Genero.FEMININO, back.getGenero());
        assertEquals(LocalDate.of(1900, 5, 3), back.getDataNascimento());
        assertEquals("Feira", back.getLocalNascimento());
    }
}