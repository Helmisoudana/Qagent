/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.in.web;

import com.qagent.domain.model.GeneratedTest;
import com.qagent.domain.model.GenerationReport;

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

    public record TestSummary(String source, String type, String testClass, String file, List<String> agents) {

        static TestSummary from(GeneratedTest t) {
            return new TestSummary(
                    t.sourcePath(),
                    t.type().name(),
                    t.testClassName(),
                    t.type().folder() + "/src/test/java/" + t.relativePath(),
                    t.agents().stream().map(Enum::name).toList());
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
