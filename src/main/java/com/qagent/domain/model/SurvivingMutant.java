/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

/**
 * Mutant que les tests n'ont pas detecte : une petite modification du code (un "faux bug") qui ne fait
 * echouer aucun test.
 *
 * @param status      SURVIVED (code execute mais modification non detectee) ou NO_COVERAGE (code jamais execute)
 * @param description modification faite par PIT, ex. "changed conditional boundary"
 */
public record SurvivingMutant(String method, int line, String mutator, String description, String status) {

    /** Nom court du mutateur, ex. "ConditionalsBoundaryMutator". */
    public String mutatorName() {
        return mutator == null ? "" : mutator.substring(mutator.lastIndexOf('.') + 1);
    }
}
