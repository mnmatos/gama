package com.digitallib.search;

import com.digitallib.manager.index.EntityReferences;
import com.digitallib.model.entity.Genero;
import com.digitallib.model.entity.Pessoa;

import java.time.LocalDate;
import java.util.Set;

/**
 * The Pessoas filters. Empty sets and null years mean "no filter" for that facet.
 *
 * @param generos    keep people with one of these genders
 * @param nascDe     born in or after this year
 * @param nascAte    born in or before this year
 * @param obitoDe    died in or after this year
 * @param obitoAte   died in or before this year
 * @param vivaEm     alive at some point in this year: born by its end and not dead before it starts.
 *                   People with no birth date are left out, as it can't be told.
 * @param locais     birthplace is one of these (compared with {@link TextNormalizer#normalize})
 * @param papeis     cited by at least one document in one of these roles
 */
public record PessoaFilter(Set<Genero> generos, Integer nascDe, Integer nascAte, Integer obitoDe, Integer obitoAte,
                           Integer vivaEm, Set<String> locais, Set<EntityReferences.Role> papeis) {

    public static final PessoaFilter NONE = new PessoaFilter(Set.of(), null, null, null, null, null, Set.of(), Set.of());

    public PessoaFilter {
        generos = Set.copyOf(generos);
        locais = Set.copyOf(locais);
        papeis = Set.copyOf(papeis);
    }

    public boolean isEmpty() {
        return equals(NONE);
    }

    public boolean test(Pessoa p, EntityReferences refs) {
        Genero genero = p.getGenero() == null ? Genero.NAO_DEFINIDO : p.getGenero();
        if (!generos.isEmpty() && !generos.contains(genero)) return false;
        if (!inYears(p.getDataNascimento(), nascDe, nascAte)) return false;
        if (!inYears(p.getDataObito(), obitoDe, obitoAte)) return false;
        if (vivaEm != null) {
            LocalDate born = p.getDataNascimento();
            LocalDate died = p.getDataObito();
            if (born == null || born.getYear() > vivaEm) return false;
            if (died != null && died.getYear() < vivaEm) return false;
        }
        if (!locais.isEmpty() && !locais.contains(TextNormalizer.normalize(p.getLocalNascimento()))) return false;
        if (!papeis.isEmpty() && refs.referencesTo(p.getId()).stream().noneMatch(r -> papeis.contains(r.role()))) {
            return false;
        }
        return true;
    }

    /** A date outside the years, or missing while a bound is set, fails. */
    private static boolean inYears(LocalDate date, Integer from, Integer to) {
        if (from == null && to == null) return true;
        if (date == null) return false;
        int y = date.getYear();
        return (from == null || y >= from) && (to == null || y <= to);
    }

    // Copies without one facet, for counting what each of its options would give

    public PessoaFilter withoutGeneros() {
        return new PessoaFilter(Set.of(), nascDe, nascAte, obitoDe, obitoAte, vivaEm, locais, papeis);
    }

    public PessoaFilter withoutLocais() {
        return new PessoaFilter(generos, nascDe, nascAte, obitoDe, obitoAte, vivaEm, Set.of(), papeis);
    }

    public PessoaFilter withoutPapeis() {
        return new PessoaFilter(generos, nascDe, nascAte, obitoDe, obitoAte, vivaEm, locais, Set.of());
    }
}
