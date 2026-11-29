/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.in.web;

import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.GenerationReport;
import com.qagent.domain.model.SuspectedBug;

import java.time.Instant;
import java.util.List;

public record GenerateResponse(
        String author,
        String project,
        Instant generatedAt,
        String mode,
        int commitsAnalyzed,
        int sourcesAnalyzed,
        int testsGenerated,
        String outputDirectory,
        List<TestSummary> tests,
        List<String> failures) {

    public record TestSummary(String source, String type, String testClass, String status, int fixAttempts,
                              String file, List<String> agents, List<SuspectedBug> suspectedBugs,
                              List<String> autoRepairs, List<String> removedTests) {

        static TestSummary from(GeneratedTest t) {
            return new TestSummary(
                    t.sourcePath(),
                    t.type().name(),
                    t.testClassName(),
                    t.status().name(),
                    t.fixAttempts(),
                    t.outputFile(),
                    t.agents().stream().map(Enum::name).toList(),
                    t.suspectedBugs(),
                    t.autoRepairs(),
                    t.removedTests());
        }
    }

    public static GenerateResponse from(GenerationReport r) {
        return new GenerateResponse(
                "helmi soudana / QAgent",
                r.projectName(),
                r.generatedAt(),
                r.mode().name(),
                r.commitsAnalyzed(),
                r.sourcesAnalyzed(),
                r.tests().size(),
                r.outputDirectory(),
                r.tests().stream().map(TestSummary::from).toList(),
                r.failures());
    }
}
