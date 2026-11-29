/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

/** Statut final d'un test genere apres la boucle executer -> corriger. */
public enum TestStatus {
    /** Compile et passe : test valide, pret a etre ajoute au projet. */
    PASSED,
    /** Compile, mais certains tests echouent et le FIXER les attribue a un bug du code (et non du test). */
    SUSPECTED_BUG,
    /** Compile, mais des tests echouent encore apres toutes les tentatives de correction. */
    FAILED,
    /** Ne compile toujours pas apres toutes les tentatives de correction. */
    COMPILE_ERROR,
    /** Execution desactivee ou impossible : test genere mais non verifie. */
    NOT_RUN
}
