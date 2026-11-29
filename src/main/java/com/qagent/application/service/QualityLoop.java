/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.service;

import com.qagent.application.port.out.LlmAgentPort;
import com.qagent.application.port.out.QualityAnalyzerPort;
import com.qagent.application.prompt.PromptCatalog;
import com.qagent.application.support.TestCodeSanitizer;
import com.qagent.domain.model.AgentRole;
import com.qagent.domain.model.CoverageResult;
import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.MutationResult;
import com.qagent.domain.model.QualityReport;
import com.qagent.domain.model.SourceUnit;
import com.qagent.domain.model.TestStatus;
import com.qagent.domain.model.TestType;
import com.qagent.domain.model.TestWorkspace;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mesure la qualite d'un test valide et l'ameliore avec l'analyse de mutation.
 *
 * <ol>
 *   <li>Couverture de la classe testee (lignes, branches).</li>
 *   <li>Analyse de mutation : de petits bugs sont injectes dans la classe ; un mutant "survit" si aucun test
 *       n'echoue.</li>
 *   <li>Pour chaque tour : l'ecrivain recoit les mutants survivants et ajoute des tests ; le nouveau test repasse
 *       par la boucle executer -> juger -> corriger ; il n'est garde que s'il passe et tue plus de mutants.</li>
 * </ol>
 * Seuls les tests PASSED sont analyses : l'analyse de mutation exige une suite de tests verte.
 */
public class QualityLoop {

    private static final Logger log = LoggerFactory.getLogger(QualityLoop.class);

    private final LlmAgentPort llm;
    private final QualityAnalyzerPort analyzer;
    private final TestExecutionLoop executionLoop;
    private final boolean enabled;
    private final boolean mutationEnabled;
    private final int maxRounds;

    public QualityLoop(LlmAgentPort llm, QualityAnalyzerPort analyzer, TestExecutionLoop executionLoop,
                       boolean enabled, boolean mutationEnabled, int maxRounds) {
        this.llm = llm;
        this.analyzer = analyzer;
        this.executionLoop = executionLoop;
        this.enabled = enabled;
        this.mutationEnabled = mutationEnabled;
        this.maxRounds = Math.max(0, maxRounds);
    }

    public GeneratedTest measureAndImprove(TestWorkspace workspace, SourceUnit source, GeneratedTest test) {
        if (!enabled) {
            return test;
        }
        if (test.status() != TestStatus.PASSED) {
            return test.withQuality(QualityReport.notMeasured("only PASSED tests are measured (status " + test.status() + ")"));
        }
        CoverageResult coverage;
        try {
            coverage = analyzer.coverage(workspace, test, source);
        } catch (RuntimeException e) {
            log.warn("{}: coverage not measured: {}", test.testClassName(), e.getMessage());
            return test.withQuality(QualityReport.notMeasured("coverage failed: " + e.getMessage()));
        }
        if (!mutationEnabled) {
            return test.withQuality(new QualityReport(true, coverage, MutationResult.NONE, MutationResult.NONE, 0, ""));
        }

        MutationResult initial;
        try {
            initial = analyzer.mutation(workspace, test, source);
        } catch (RuntimeException e) {
            log.warn("{}: mutation analysis failed: {}", test.testClassName(), e.getMessage());
            return test.withQuality(new QualityReport(true, coverage, MutationResult.NONE, MutationResult.NONE, 0,
                    "mutation analysis failed: " + e.getMessage()));
        }

        GeneratedTest best = test;
        MutationResult bestMutation = initial;
        CoverageResult bestCoverage = coverage;
        int rounds = 0;
        for (int round = 1; round <= maxRounds && !bestMutation.survivors().isEmpty(); round++) {
            AgentRole writer = test.type() == TestType.UNIT ? AgentRole.UNIT_TEST_WRITER : AgentRole.INTEGRATION_TEST_WRITER;
            GeneratedTest candidate;
            try {
                String response = llm.chat(writer, PromptCatalog.systemPrompt(writer),
                        PromptCatalog.mutantPrompt(source, best, bestMutation.survivors()));
                String code = TestCodeSanitizer.clean(response);
                if (!code.contains("class ")) {
                    break;
                }
                candidate = executionLoop.validate(workspace, source, best.withContent(code));
            } catch (RuntimeException e) {
                log.warn("{}: mutation round {} failed: {}", test.testClassName(), round, e.getMessage());
                break;
            }
            if (candidate.status() != TestStatus.PASSED) {
                log.info("{}: mutation round {} rejected ({})", test.testClassName(), round, candidate.status());
                break;
            }
            MutationResult mutation;
            try {
                mutation = analyzer.mutation(workspace, candidate, source);
            } catch (RuntimeException e) {
                log.warn("{}: mutation analysis failed in round {}: {}", test.testClassName(), round, e.getMessage());
                break;
            }
            if (mutation.killed() <= bestMutation.killed()) {
                log.info("{}: mutation round {} kills no more mutants ({} -> {}), not kept", test.testClassName(),
                        round, bestMutation.killed(), mutation.killed());
                break;
            }
            log.info("{}: mutation round {} kept, killed {} -> {}", test.testClassName(), round,
                    bestMutation.killed(), mutation.killed());
            best = candidate;
            bestMutation = mutation;
            rounds++;
            try {
                bestCoverage = analyzer.coverage(workspace, best, source);
            } catch (RuntimeException e) {
                log.warn("{}: coverage not re-measured: {}", test.testClassName(), e.getMessage());
            }
        }
        return best.withQuality(new QualityReport(true, bestCoverage, bestMutation, initial, rounds, ""));
    }
}
