/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

/**
 * Emplacement probable d'un bug, trouve grace a un mutant survivant : la version mutee de la ligne respecte
 * mieux la specification que la version actuelle (verdict du LOCALISATEUR, citation verifiee).
 *
 * @param original  ligne actuelle du code
 * @param suggested ligne mutee, qui serait conforme a la specification
 * @param quote     phrase de la specification qui justifie la correction (verifiee sans IA)
 * @param confirmed la correction a ete appliquee dans la copie du projet et fait passer des cas en echec des
 *                  tests qui revelent le bug, sans en casser d'autres
 */
public record BugLocation(String method, int line, String original, String suggested, String mutator,
                          String quote, String reason, boolean confirmed) {

    public BugLocation(String method, int line, String original, String suggested, String mutator,
                       String quote, String reason) {
        this(method, line, original, suggested, mutator, quote, reason, false);
    }

    public BugLocation asConfirmed() {
        return new BugLocation(method, line, original, suggested, mutator, quote, reason, true);
    }
}
