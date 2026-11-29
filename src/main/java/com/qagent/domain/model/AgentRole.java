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
    FIXER
}
