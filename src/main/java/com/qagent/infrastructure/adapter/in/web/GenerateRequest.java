/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.in.web;

import com.qagent.domain.model.AgentMode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;
import java.util.List;

public record GenerateRequest(
        @NotBlank String repositoryPath,
        String ref,
        @Min(1) @Max(1000) Integer maxCommits,
        Instant since,
        AgentMode mode,
        Boolean generateUnit,
        Boolean generateIntegration,
        List<String> include,
        Boolean execute,
        // Seulement les commits pas encore pousses (git log origin/<branche>..HEAD)
        Boolean unpushedOnly) {
}
