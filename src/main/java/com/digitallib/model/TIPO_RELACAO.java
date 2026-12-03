package com.digitallib.model;

public enum TIPO_RELACAO {
    ESTUDADO_EM ("Estudado em"),
    REFERENCIADO_EM ("Referenciado em"),
    TRADUZIDO_EM ("Traduzido em"),
    PUBLICADO_EM ("Publicado em"),
    VERSAO_DE ("Versão de"),
    RASCUNHO_DE ("Rascunho de"),
    OUTRA ("Outra");

    String name;

    TIPO_RELACAO(String name) {
        this.name = name;
    }

    @Override
    public String toString() {
        return name;
    }
}
