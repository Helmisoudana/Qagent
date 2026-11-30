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
 * @param unpushedOnly    seulement les commits pas encore pousses (absents de la branche distante suivie)
 */
public record GenerationCommand(
        Path repositoryPath,
        String ref,
        int maxCommits,
        Instant since,
        AgentMode mode,
        Set<TestType> testTypes,
        List<String> includePatterns,
        boolean execute,
        boolean unpushedOnly) {

    public GenerationCommand {
        includePatterns = includePatterns == null ? List.of() : List.copyOf(includePatterns);
    }

    public GenerationCommand(Path repositoryPath, String ref, int maxCommits, Instant since, AgentMode mode,
                             Set<TestType> testTypes, List<String> includePatterns, boolean execute) {
        this(repositoryPath, ref, maxCommits, since, mode, testTypes, includePatterns, execute, false);
    }
}
