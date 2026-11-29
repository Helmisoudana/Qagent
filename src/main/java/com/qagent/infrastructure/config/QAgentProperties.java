/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.config;

import com.qagent.domain.model.AgentMode;
import com.qagent.domain.model.AgentRole;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.Map;

@ConfigurationProperties(prefix = "qagent")
public record QAgentProperties(
        @DefaultValue("MULTI") AgentMode defaultMode,
        @DefaultValue Ollama ollama,
        @DefaultValue Output output,
        Map<AgentRole, Agent> agents) {

    public record Ollama(
            @DefaultValue("http://localhost:11434") String baseUrl,
            @DefaultValue("qwen2.5-coder:7b") String defaultModel,
            @DefaultValue("600") int timeoutSeconds,
            @DefaultValue("2") int maxRetries,
            @DefaultValue("2000") long retryBackoffMillis) {
    }

    public record Output(@DefaultValue("./qagent-output") String directory) {
    }

    public record Agent(
            String model,
            @DefaultValue("0.2") double temperature,
            @DefaultValue("8192") int numCtx,
            String systemPrompt) {
    }

    /** Configuration de l'agent pour un role, avec repli sur le modele par defaut. */
    public Agent agentFor(AgentRole role) {
        Agent configured = agents == null ? null : agents.get(role);
        if (configured == null) {
            return new Agent(ollama.defaultModel(), 0.2, 8192, null);
        }
        String model = configured.model() == null || configured.model().isBlank()
                ? ollama.defaultModel() : configured.model();
        return new Agent(model, configured.temperature(), configured.numCtx(), configured.systemPrompt());
    }
}
