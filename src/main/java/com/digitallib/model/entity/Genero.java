package com.digitallib.model.entity;

import com.fasterxml.jackson.annotation.JsonCreator;

import java.text.Normalizer;

public enum Genero {
    MASCULINO("Masculino"),
    FEMININO("Feminino"),
    NAO_DEFINIDO("Não definido");

    private final String label;

    Genero(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }

    /**
     * Leitura tolerante: aceita o nome do enum ("MASCULINO"), o rótulo ("Masculino")
     * ou valores vazios/desconhecidos (retorna NAO_DEFINIDO).
     */
    @JsonCreator
    public static Genero fromValue(String value) {
        if (value == null || value.isBlank()) return NAO_DEFINIDO;
        String normalized = Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replace(' ', '_')
                .toUpperCase();
        for (Genero g : values()) {
            if (g.name().equals(normalized)) return g;
        }
        return NAO_DEFINIDO;
    }
}

