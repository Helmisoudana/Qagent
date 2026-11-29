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
        @DefaultValue Execution execution,
        @DefaultValue Quality quality,
        Map<AgentRole, Agent> agents) {

    public record Ollama(
            @DefaultValue("http://localhost:11434") String baseUrl,
            @DefaultValue("qwen2.5-coder:7b") String defaultModel,
            @DefaultValue("600") int timeoutSeconds,
            @DefaultValue("2") int maxRetries,
            @DefaultValue("2000") long retryBackoffMillis,
            // Longueur maximale d'une reponse (num_predict) : evite qu'un modele qui boucle tourne jusqu'au timeout.
            @DefaultValue("4096") int maxTokens) {
    }

    public record Output(@DefaultValue("./qagent-output") String directory) {
    }

    /**
     * Boucle executer -> corriger.
     *
     * @param mavenCommand       commande Maven a utiliser (par defaut : mvnw du projet, sinon mvn du PATH)
     * @param workspaceDirectory dossier des copies isolees (par defaut : dossier temporaire du systeme)
     */
    public record Execution(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("3") int maxFixAttempts,
            @DefaultValue("300") int timeoutSeconds,
            String mavenCommand,
            String workspaceDirectory) {
    }

    /**
     * Mesure de la qualite des tests valides : couverture (JaCoCo) et analyse de mutation (PIT), puis tours
     * d'amelioration sur les mutants survivants. Les plugins sont lances dans la copie isolee du projet.
     */
    public record Quality(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("true") boolean mutationEnabled,
            @DefaultValue("1") int maxMutationRounds,
            // Mutants survivants soumis au LOCALISATEUR pour localiser les bugs (0 = desactive)
            @DefaultValue("5") int maxLocalizedMutants,
            @DefaultValue("600") int timeoutSeconds,
            @DefaultValue("0.8.12") String jacocoVersion,
            @DefaultValue("1.17.0") String pitestVersion,
            @DefaultValue("1.2.1") String pitestJunit5Version) {
    }

    public record Agent(
            String model,
            @DefaultValue("0.2") double temperature,
            @DefaultValue("8192") int numCtx,
            Integer maxTokens,
            String systemPrompt) {
    }

    /** Configuration de l'agent pour un role, avec repli sur le modele par defaut. */
    public Agent agentFor(AgentRole role) {
        Agent configured = agents == null ? null : agents.get(role);
        if (configured == null) {
            return new Agent(ollama.defaultModel(), 0.2, 8192, ollama.maxTokens(), null);
        }
        String model = configured.model() == null || configured.model().isBlank()
                ? ollama.defaultModel() : configured.model();
        int maxTokens = configured.maxTokens() == null ? ollama.maxTokens() : configured.maxTokens();
        return new Agent(model, configured.temperature(), configured.numCtx(), maxTokens, configured.systemPrompt());
    }
}
