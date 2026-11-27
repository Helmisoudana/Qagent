/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Set;

public record GenerationCommand(
        Path repositoryPath,
        String ref,
        int maxCommits,
        Instant since,
        AgentMode mode,
        Set<TestType> testTypes) {
}
