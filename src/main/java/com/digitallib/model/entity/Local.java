package com.digitallib.model.entity;
public class Local extends Entity {
    public Local() {
        super(EntityType.LOCAL);
    }
    public Local(String name, String description, String id) {
        super(EntityType.LOCAL, name, description, id);
    }
    public Local(String name, String description) {
        this(name, description, null);
    }
}