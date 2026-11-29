/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

/**
 * Erreur de compilation d'un fichier de test.
 *
 * @param line    ligne dans le fichier de test
 * @param message message du compilateur, ex. "cannot find symbol"
 * @param symbol  symbole en cause tel que javac l'affiche, ex. "class BigDecimal", "variable FRAIS_MAX",
 *                "method assertThat(java.math.BigDecimal)" ; vide si non fourni
 */
public record CompileError(int line, String message, String symbol) {

    public CompileError {
        message = message == null ? "" : message.trim();
        symbol = symbol == null ? "" : symbol.trim();
    }

    public boolean isMissingSymbol() {
        return message.startsWith("cannot find symbol");
    }

    /** Genre du symbole manquant : "class", "variable", "method"... */
    public String symbolKind() {
        int space = symbol.indexOf(' ');
        return space < 0 ? "" : symbol.substring(0, space);
    }

    /** Nom du symbole manquant sans parametres : "assertThat" pour "method assertThat(java.math.BigDecimal)". */
    public String symbolName() {
        int space = symbol.indexOf(' ');
        String name = space < 0 ? symbol : symbol.substring(space + 1);
        int paren = name.indexOf('(');
        return (paren < 0 ? name : name.substring(0, paren)).trim();
    }
}
