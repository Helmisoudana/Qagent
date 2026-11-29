/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

public enum AgentRole {
    ANALYZER,
    UNIT_TEST_WRITER,
    INTEGRATION_TEST_WRITER,
    REVIEWER,
    GENERALIST,
    /** Corrige un test a partir des erreurs de compilation ou d'execution. */
    FIXER,
    /** Decide, pour un test en echec, si c'est le code (bug) ou le test qui a tort, d'apres la specification seule. */
    JUDGE,
    /** Compare une ligne de code et sa version mutee a la specification pour localiser un bug. */
    LOCALIZER
}
