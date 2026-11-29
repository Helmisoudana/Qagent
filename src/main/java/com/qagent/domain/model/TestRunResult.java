/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

import java.util.List;

/**
 * @param testsRun      nombre de methodes de test executees (0 si la compilation echoue)
 * @param failingTests  noms des methodes en echec
 * @param feedback      erreurs de compilation ou messages d'echec, lisibles par le FIXER
 */
public record TestRunResult(RunOutcome outcome, int testsRun, List<String> failingTests, String feedback,
                            long durationMillis) {

    public TestRunResult {
        failingTests = List.copyOf(failingTests);
        feedback = feedback == null ? "" : feedback;
    }
}
