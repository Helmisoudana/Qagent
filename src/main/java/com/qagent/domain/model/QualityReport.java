/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

/**
 * Qualite d'un test livre : couverture et score de mutation de la classe testee.
 *
 * @param initialMutation mutation mesuree avant les tours d'amelioration (egale a mutation si aucun tour)
 * @param rounds          tours d'amelioration sur les mutants survivants qui ont ete gardes
 * @param note            information sur la mesure (ex. raison pour laquelle elle n'a pas pu etre faite)
 */
public record QualityReport(boolean measured, CoverageResult coverage, MutationResult mutation,
                            MutationResult initialMutation, int rounds, String note) {

    public static final QualityReport NOT_MEASURED =
            new QualityReport(false, CoverageResult.NONE, MutationResult.NONE, MutationResult.NONE, 0, "");

    public QualityReport {
        coverage = coverage == null ? CoverageResult.NONE : coverage;
        mutation = mutation == null ? MutationResult.NONE : mutation;
        initialMutation = initialMutation == null ? mutation : initialMutation;
        note = note == null ? "" : note;
    }

    public static QualityReport notMeasured(String why) {
        return new QualityReport(false, CoverageResult.NONE, MutationResult.NONE, MutationResult.NONE, 0, why);
    }
}
