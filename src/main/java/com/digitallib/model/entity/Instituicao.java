package com.digitallib.model.entity;

public class Instituicao extends Entity {

    public Instituicao() {
        super(EntityType.INSTITUICAO);
    }

    public Instituicao(String name, String description, String id) {
        super(EntityType.INSTITUICAO, name, description, id);
    }

    public Instituicao(String name, String description) {
        this(name, description, null);
    }
}

