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
 */
public record BugLocation(String method, int line, String original, String suggested, String mutator,
                          String quote, String reason) {
}
