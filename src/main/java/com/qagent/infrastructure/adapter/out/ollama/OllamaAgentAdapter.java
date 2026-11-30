/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.ollama;

import com.qagent.application.port.out.LlmAgentPort;
import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.AgentRole;
import com.qagent.infrastructure.adapter.out.ollama.OllamaDtos.ChatRequest;
import com.qagent.infrastructure.adapter.out.ollama.OllamaDtos.ChatResponse;
import com.qagent.infrastructure.adapter.out.ollama.OllamaDtos.Message;
import com.qagent.infrastructure.config.QAgentProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Appelle l'API locale Ollama (/api/chat). Un modele different peut etre configure par role. */
@Component
@ConditionalOnProperty(prefix = "qagent", name = "provider", havingValue = "ollama", matchIfMissing = true)
public class OllamaAgentAdapter implements LlmAgentPort {

    private static final Logger log = LoggerFactory.getLogger(OllamaAgentAdapter.class);

    private final QAgentProperties properties;
    private final RestClient client;

    public OllamaAgentAdapter(QAgentProperties properties, RestClient.Builder builder) {
        this.properties = properties;

        HttpClient httpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(10)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(properties.ollama().timeoutSeconds()));

        this.client = builder
                .baseUrl(properties.ollama().baseUrl())
                .requestFactory(factory)
                .build();
    }

    @Override
    public String chat(AgentRole role, String systemPrompt, String userPrompt) {
        QAgentProperties.Agent agent = properties.agentFor(role);
        String system = agent.systemPrompt() == null || agent.systemPrompt().isBlank()
                ? systemPrompt : agent.systemPrompt();

        ChatRequest request = new ChatRequest(
                agent.model(),
                List.of(new Message("system", system), new Message("user", userPrompt)),
                false,
                Map.of("temperature", agent.temperature(), "num_ctx", agent.numCtx(), "num_predict", agent.maxTokens()));

        int maxRetries = Math.max(0, properties.ollama().maxRetries());
        String lastError = "";
        Exception lastCause = null;

        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            if (attempt > 0) {
                sleep(properties.ollama().retryBackoffMillis() * attempt);
            }
            try {
                log.debug("Ollama call role={} model={} attempt={}", role, agent.model(), attempt + 1);
                ChatResponse response = client.post()
                        .uri("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(request)
                        .retrieve()
                        .body(ChatResponse.class);

                if (response != null && response.message() != null
                        && response.message().content() != null && !response.message().content().isBlank()) {
                    if ("length".equals(response.doneReason())) {
                        log.warn("Response of role {} truncated at max-tokens={} (model {}): the code may be incomplete",
                                role, agent.maxTokens(), agent.model());
                    }
                    return response.message().content();
                }
                lastError = "empty response";
                lastCause = null;
            } catch (HttpClientErrorException e) {
                // Erreur 4xx (modele absent, requete invalide) : reessayer ne changera rien.
                String hint = e.getStatusCode() == HttpStatus.NOT_FOUND
                        ? " - is the model installed? run: ollama pull " + agent.model()
                        : e.getStatusCode() == HttpStatus.UNAUTHORIZED || e.getStatusCode() == HttpStatus.PAYMENT_REQUIRED
                        ? " - cloud model: run 'ollama signin' and check the credits of the Ollama account" : "";
                throw new QAgentException("Ollama rejected the request for role " + role
                        + " (model " + agent.model() + "): " + e.getMessage() + hint, e);
            } catch (RestClientException e) {
                lastError = e.getMessage();
                lastCause = e;
            }
            log.warn("Ollama call failed (role={}, attempt={}/{}): {}", role, attempt + 1, maxRetries + 1, lastError);
        }
        throw new QAgentException("Ollama unreachable or failing for role " + role
                + " (model " + agent.model() + ") after " + (maxRetries + 1) + " attempts: " + lastError, lastCause);
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
