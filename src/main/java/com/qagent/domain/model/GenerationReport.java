/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

import java.time.Instant;
import java.util.List;

public record GenerationReport(
        String projectName,
        Instant generatedAt,
        AgentMode mode,
        int commitsAnalyzed,
        int sourcesAnalyzed,
        List<GeneratedTest> tests,
        List<String> failures,
        String outputDirectory) {
}
