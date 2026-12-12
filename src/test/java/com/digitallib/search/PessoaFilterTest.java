package com.digitallib.search;

import com.digitallib.manager.index.EntityReferences;
import com.digitallib.manager.index.EntityReferences.Role;
import com.digitallib.model.Documento;
import com.digitallib.model.entity.Genero;
import com.digitallib.model.entity.Pessoa;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PessoaFilterTest {

    private static Pessoa pessoa(String id, Genero g, LocalDate born, LocalDate died, String local) {
        Pessoa p = new Pessoa();
        p.setId(id);
        p.setName(id);
        p.setGenero(g);
        p.setDataNascimento(born);
        p.setDataObito(died);
        p.setLocalNascimento(local);
        return p;
    }

    private final Pessoa helena = pessoa("helena", Genero.FEMININO, LocalDate.of(1921, 2, 4), null, "São Paulo");
    private final Pessoa marta = pessoa("marta", Genero.FEMININO, LocalDate.of(1912, 1, 1), LocalDate.of(1964, 5, 1), "Recife");
    private final Pessoa rui = pessoa("rui", Genero.MASCULINO, null, null, null);
    private final EntityReferences refs;

    PessoaFilterTest() {
        Documento d = new Documento();
        d.setAutores(List.of("helena"));
        d.setCitacoes(List.of("marta"));
        refs = EntityReferences.build(List.of(d));
    }

    private static PessoaFilter filter(Set<Genero> g, Integer nascDe, Integer nascAte, Integer vivaEm,
                                       Set<String> locais, Set<Role> papeis) {
        return new PessoaFilter(g, nascDe, nascAte, null, null, vivaEm, locais, papeis);
    }

    @Test
    void noneKeepsEveryone() {
        assertTrue(PessoaFilter.NONE.isEmpty());
        assertTrue(PessoaFilter.NONE.test(rui, refs));
    }

    @Test
    void genderAndBirthYears() {
        PessoaFilter women = filter(Set.of(Genero.FEMININO), null, null, null, Set.of(), Set.of());
        assertTrue(women.test(helena, refs));
        assertFalse(women.test(rui, refs));

        PessoaFilter born1915to1930 = filter(Set.of(), 1915, 1930, null, Set.of(), Set.of());
        assertTrue(born1915to1930.test(helena, refs));
        assertFalse(born1915to1930.test(marta, refs));
        assertFalse(born1915to1930.test(rui, refs), "no birth date can't be placed in the range");
    }

    @Test
    void aliveInAYear() {
        PessoaFilter in1964 = filter(Set.of(), null, null, 1964, Set.of(), Set.of());
        assertTrue(in1964.test(helena, refs));
        assertTrue(in1964.test(marta, refs), "died during 1964");
        assertFalse(filter(Set.of(), null, null, 1965, Set.of(), Set.of()).test(marta, refs));
        assertFalse(filter(Set.of(), null, null, 1915, Set.of(), Set.of()).test(helena, refs), "not born yet");
        assertFalse(in1964.test(rui, refs));
    }

    @Test
    void birthplaceIgnoresAccentsAndCase() {
        PessoaFilter sp = filter(Set.of(), null, null, null, Set.of(TextNormalizer.normalize("sao paulo")), Set.of());
        assertTrue(sp.test(helena, refs));
        assertFalse(sp.test(marta, refs));
    }

    @Test
    void roleInDocuments() {
        PessoaFilter cited = filter(Set.of(), null, null, null, Set.of(), Set.of(Role.CITACAO));
        assertTrue(cited.test(marta, refs));
        assertFalse(cited.test(helena, refs));
        PessoaFilter either = filter(Set.of(), null, null, null, Set.of(), Set.of(Role.CITACAO, Role.AUTOR));
        assertTrue(either.test(helena, refs));
        assertFalse(either.test(rui, refs));
    }

    @Test
    void withoutCopiesDropOneFacet() {
        PessoaFilter f = filter(Set.of(Genero.MASCULINO), null, null, null, Set.of("x"), Set.of(Role.AUTOR));
        assertTrue(f.withoutGeneros().generos().isEmpty());
        assertEquals(Set.of("x"), f.withoutGeneros().locais());
        assertTrue(f.withoutLocais().locais().isEmpty());
        assertTrue(f.withoutPapeis().papeis().isEmpty());
    }
}
