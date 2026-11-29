/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

/** Couverture de la classe testee par un test (mesuree par JaCoCo). */
public record CoverageResult(int linesCovered, int linesTotal, int branchesCovered, int branchesTotal) {

    public static final CoverageResult NONE = new CoverageResult(0, 0, 0, 0);

    /** Pourcentage de lignes couvertes (0 a 100), ou -1 si inconnu. */
    public double linePercent() {
        return linesTotal == 0 ? -1 : 100.0 * linesCovered / linesTotal;
    }

    /** Pourcentage de branches couvertes (0 a 100), ou -1 s'il n'y a pas de branche. */
    public double branchPercent() {
        return branchesTotal == 0 ? -1 : 100.0 * branchesCovered / branchesTotal;
    }
}
