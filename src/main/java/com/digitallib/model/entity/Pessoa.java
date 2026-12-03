package com.digitallib.model.entity;
import java.time.LocalDate;
public class Pessoa extends Entity {
    private Genero genero = Genero.NAO_DEFINIDO;
    private LocalDate dataNascimento;
    private LocalDate dataObito;
    private String localNascimento;
    public Pessoa() {
        super(EntityType.PESSOA);
    }
    public Pessoa(String name, String description, String id) {
        super(EntityType.PESSOA, name, description, id);
    }
    public Pessoa(String name, String description) {
        this(name, description, null);
    }
    public Genero getGenero() {
        return genero;
    }
    public void setGenero(Genero genero) {
        this.genero = genero == null ? Genero.NAO_DEFINIDO : genero;
    }
    public LocalDate getDataNascimento() {
        return dataNascimento;
    }
    public void setDataNascimento(LocalDate dataNascimento) {
        this.dataNascimento = dataNascimento;
    }
    public LocalDate getDataObito() {
        return dataObito;
    }
    public void setDataObito(LocalDate dataObito) {
        this.dataObito = dataObito;
    }
    public String getLocalNascimento() {
        return localNascimento;
    }
    public void setLocalNascimento(String localNascimento) {
        this.localNascimento = localNascimento;
    }
}