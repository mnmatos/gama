package com.digitallib.model.entity;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
/**
 * Base das entidades do repositório. O tipo concreto é decidido pelo campo
 * "type" do JSON, o que mantém compatível o formato dos arquivos já gravados.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXISTING_PROPERTY, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = Pessoa.class, name = "PESSOA"),
        @JsonSubTypes.Type(value = Pessoa.class, name = "AUTOR"), // legado: lido como Pessoa e regravado como PESSOA
        @JsonSubTypes.Type(value = Instituicao.class, name = "INSTITUICAO"),
        @JsonSubTypes.Type(value = Local.class, name = "LOCAL")
})
@JsonIgnoreProperties(ignoreUnknown = true)
public abstract class Entity {
    private final EntityType type;
    private String name;
    private String description;
    private String id;
    protected Entity(EntityType type) {
        this.type = type;
    }
    protected Entity(EntityType type, String name, String description, String id) {
        this.type = type;
        this.name = name;
        this.description = description;
        this.id = id;
    }
    public EntityType getType() {
        return type;
    }
    public String getId() {
        return id;
    }
    public void setId(String id) {
        this.id = id;
    }
    public String getDescription() {
        return description;
    }
    public void setDescription(String description) {
        this.description = description;
    }
    public String getName() {
        return name;
    }
    public void setName(String name) {
        this.name = name;
    }
}