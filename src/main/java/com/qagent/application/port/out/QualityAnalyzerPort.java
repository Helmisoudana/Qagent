/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.port.out;

import com.qagent.domain.model.CoverageResult;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.MutationResult;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.TestWorkspace;

/** Mesure la qualite d'un test sur la classe testee, dans la copie isolee du projet. */
public interface QualityAnalyzerPort {

    /**
     * Couverture des lignes et branches de la classe testee par ce seul test.
     *
     * @throws com.qagent.domain.exception.QAgentException si la mesure echoue
     */
    CoverageResult coverage(TestWorkspace workspace, GeneratedTest test, SourceUnit source);

    /**
     * Analyse de mutation de la classe testee avec ce seul test (le test doit passer).
     *
     * @throws com.qagent.domain.exception.QAgentException si l'analyse echoue
     */
    MutationResult mutation(TestWorkspace workspace, GeneratedTest test, SourceUnit source);
}
