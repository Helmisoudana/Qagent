/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

import java.util.List;

/**
 * Resultat de l'analyse de mutation (PIT) de la classe testee.
 *
 * @param killed    mutants detectes par au moins un test (y compris timeouts et erreurs memoire)
 * @param total     mutants generes
 * @param survivors mutants non detectes (survivants et non couverts)
 */
public record MutationResult(int killed, int total, List<SurvivingMutant> survivors) {

    public static final MutationResult NONE = new MutationResult(0, 0, List.of());

    public MutationResult {
        survivors = survivors == null ? List.of() : List.copyOf(survivors);
    }

    /** Score de mutation (0 a 100), ou -1 si aucun mutant. */
    public double score() {
        return total == 0 ? -1 : 100.0 * killed / total;
    }
}
