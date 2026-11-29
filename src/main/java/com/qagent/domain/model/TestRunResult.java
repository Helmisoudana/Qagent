/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

import java.util.List;

/**
 * @param testsRun      nombre de methodes de test executees (0 si la compilation echoue)
 * @param failingTests  noms des methodes en echec
 * @param feedback      erreurs de compilation ou messages d'echec, lisibles par le FIXER
 * @param compileErrors erreurs de compilation du fichier de test, sous forme structuree
 * @param failures      echecs a l'execution, un par cas en echec (un test parametre peut en avoir plusieurs)
 */
public record TestRunResult(RunOutcome outcome, int testsRun, List<String> failingTests, String feedback,
                            long durationMillis, List<CompileError> compileErrors, List<TestFailure> failures) {

    public TestRunResult {
        failingTests = List.copyOf(failingTests);
        feedback = feedback == null ? "" : feedback;
        compileErrors = compileErrors == null ? List.of() : List.copyOf(compileErrors);
        failures = failures == null ? List.of() : List.copyOf(failures);
    }

    public TestRunResult(RunOutcome outcome, int testsRun, List<String> failingTests, String feedback,
                         long durationMillis, List<CompileError> compileErrors) {
        this(outcome, testsRun, failingTests, feedback, durationMillis, compileErrors, List.of());
    }

    public TestRunResult(RunOutcome outcome, int testsRun, List<String> failingTests, String feedback,
                         long durationMillis) {
        this(outcome, testsRun, failingTests, feedback, durationMillis, List.of(), List.of());
    }

    /** Echecs d'une methode donnee (plusieurs pour un test parametre). */
    public List<TestFailure> failuresOf(String method) {
        return failures.stream().filter(f -> f.method().equals(method)).toList();
    }
}
