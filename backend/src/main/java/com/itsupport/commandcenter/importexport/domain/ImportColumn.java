package com.itsupport.commandcenter.importexport.domain;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The 13 columns of the EasyVista list, recognised by title whatever the case, accents, spaces and
 * punctuation. Columns with any other title are ignored.
 */
public enum ImportColumn {

    REFERENCE("Nº do Incidente / Pedido", true, "N° do Incidente / Pedido", "Número do Incidente / Pedido",
            "Nº do Incidente", "Nº do Pedido", "Referência"),
    RECEIVED_AT("Data de Criação", true),
    STATUS("Estado", false),
    REQUESTER("Requerente", false),
    SUBJECT("Assunto", true),
    CATEGORY("Categoria", false),
    PRIORITY("Prioridade", true),
    ENTITY("Entidade", false),
    REQUESTER_EMAIL("Email do Requerente", false, "E-mail do Requerente"),
    SUPPORT_TECHNICIAN("Técnico de Suporte", false),
    DELAY_STATE("Estado do atraso", false, "Estado em atraso"),
    RELEASE_NUMBER("Número Release", false, "Nº Release", "Número da Release"),
    ADDITIONAL_INFO("Informação Adicional", false);

    private final String title;
    private final boolean required;
    private final List<String> keys;

    ImportColumn(String title, boolean required, String... otherTitles) {
        this.title = title;
        this.required = required;
        this.keys = java.util.stream.Stream.concat(java.util.stream.Stream.of(title),
                java.util.stream.Stream.of(otherTitles)).map(ImportColumn::key).toList();
    }

    /** The column a title names, if it is one of the 13. */
    public static Optional<ImportColumn> of(String title) {
        String key = key(title);
        for (ImportColumn column : values()) {
            if (column.keys.contains(key)) {
                return Optional.of(column);
            }
        }
        return Optional.empty();
    }

    /** Letters and digits only, without accents and in lower case. */
    static String key(String text) {
        return text == null ? "" : fold(text).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    /** Lower case, no accents, single spaces: how titles and status names are compared. */
    public static String fold(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKD).replaceAll("\\p{M}", "")
                .replaceAll("\\s+", " ").strip().toLowerCase(Locale.ROOT);
    }

    /** The title in the EasyVista list. */
    public String title() {
        return title;
    }

    /** Without it no ticket can be registered (the four quick-registration fields). */
    public boolean required() {
        return required;
    }
}
