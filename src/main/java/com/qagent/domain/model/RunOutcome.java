/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

/** Resultat brut d'une execution d'un fichier de test. */
public enum RunOutcome {
    PASSED,
    TESTS_FAILED,
    COMPILE_ERROR,
    /** Probleme d'outillage (timeout, Maven absent...) : ni le test ni le code ne sont en cause. */
    ERROR
}
