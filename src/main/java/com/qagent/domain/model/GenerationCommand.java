/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.domain.model;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * @param includePatterns motifs glob limitant les fichiers traites (vide = tous les fichiers modifies)
 * @param execute         compiler, executer et corriger les tests generes
 */
public record GenerationCommand(
        Path repositoryPath,
        String ref,
        int maxCommits,
        Instant since,
        AgentMode mode,
        Set<TestType> testTypes,
        List<String> includePatterns,
        boolean execute) {

    public GenerationCommand {
        includePatterns = includePatterns == null ? List.of() : List.copyOf(includePatterns);
    }
}
