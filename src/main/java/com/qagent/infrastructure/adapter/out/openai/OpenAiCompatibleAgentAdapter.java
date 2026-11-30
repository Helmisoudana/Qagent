/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.openai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.qagent.application.port.out.LlmAgentPort;
import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.AgentRole;
import com.qagent.infrastructure.config.QAgentProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Appelle une API compatible OpenAI ({@code POST {base-url}/chat/completions}) : Groq, Mistral, OpenRouter,
 * OpenAI... Active avec {@code qagent.provider=openai}.
 *
 * <p>Les API gratuites limitent le debit : une reponse HTTP 429 est retentee apres le delai {@code Retry-After}
 * (ou une attente croissante). Le raisonnement {@code <think>...</think>} de certains modeles est retire, car
 * le JUGE et le LOCALISATEUR doivent commencer leur reponse par leur verdict.
 */
@Component
@ConditionalOnProperty(prefix = "qagent", name = "provider", havingValue = QAgentProperties.OPENAI)
public class OpenAiCompatibleAgentAdapter implements LlmAgentPort {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleAgentAdapter.class);
    private static final Pattern THINK = Pattern.compile("(?s)<think>.*?</think>\\s*");
    private static final long MAX_WAIT_MILLIS = 120_000;

    private final QAgentProperties properties;
    private final QAgentProperties.OpenAi settings;
    private final RestClient client;

    public OpenAiCompatibleAgentAdapter(QAgentProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        this.settings = properties.openai();
        if (settings.baseUrl() == null || settings.baseUrl().isBlank()) {
            throw new QAgentException("qagent.openai.base-url is required when qagent.provider=openai");
        }
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(settings.timeoutSeconds()));
        this.client = builder
                .baseUrl(settings.baseUrl().replaceAll("/+$", ""))
                .requestFactory(factory)
                .build();
    }

    @Override
    public String chat(AgentRole role, String systemPrompt, String userPrompt) {
        if (settings.apiKey() == null || settings.apiKey().isBlank()) {
            throw new QAgentException("No API key: set qagent.openai.api-key (environment variable QAGENT_OPENAI_APIKEY "
                    + "or the local file qagent-secrets.properties, ignored by git)");
        }
        QAgentProperties.Agent agent = properties.agentFor(role);
        if (agent.model() == null || agent.model().isBlank()) {
            throw new QAgentException("No model for role " + role + ": set qagent.openai.default-model");
        }
        String system = agent.systemPrompt() == null || agent.systemPrompt().isBlank()
                ? systemPrompt : agent.systemPrompt();
        ChatRequest request = new ChatRequest(agent.model(),
                List.of(new Message("system", system), new Message("user", userPrompt)),
                agent.temperature(), agent.maxTokens(), false,
                settings.reasoningEffort() == null || settings.reasoningEffort().isBlank() ? null : settings.reasoningEffort());

        int maxRetries = Math.max(0, settings.maxRetries());
        String lastError = "";
        Exception lastCause = null;
        long wait = 0;
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            if (attempt > 0) {
                sleep(wait > 0 ? wait : settings.retryBackoffMillis() * attempt);
            }
            wait = 0;
            try {
                log.debug("LLM call role={} model={} attempt={}", role, agent.model(), attempt + 1);
                ChatResponse response = client.post()
                        .uri("/chat/completions")
                        .header("Authorization", "Bearer " + settings.apiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(request)
                        .retrieve()
                        .body(ChatResponse.class);
                String content = contentOf(response);
                if (!content.isBlank()) {
                    if ("length".equals(response.choices().get(0).finishReason())) {
                        log.warn("Response of role {} truncated at max-tokens={} (model {}): the code may be incomplete",
                                role, agent.maxTokens(), agent.model());
                    }
                    return content;
                }
                lastError = "empty response";
                lastCause = null;
            } catch (HttpClientErrorException e) {
                if (e.getStatusCode().value() != HttpStatus.TOO_MANY_REQUESTS.value()) {
                    throw rejected(role, agent.model(), e);
                }
                wait = retryAfterMillis(e);
                lastError = "rate limited (HTTP 429)";
                lastCause = e;
            } catch (RestClientException e) {
                lastError = e.getMessage();
                lastCause = e;
            }
            log.warn("LLM call failed (role={}, attempt={}/{}): {}", role, attempt + 1, maxRetries + 1, lastError);
        }
        throw new QAgentException("LLM API unreachable or failing for role " + role + " (model " + agent.model()
                + ") after " + (maxRetries + 1) + " attempts: " + lastError, lastCause);
    }

    private static String contentOf(ChatResponse response) {
        if (response == null || response.choices() == null || response.choices().isEmpty()
                || response.choices().get(0).message() == null || response.choices().get(0).message().content() == null) {
            return "";
        }
        return THINK.matcher(response.choices().get(0).message().content()).replaceAll("").strip();
    }

    /** Erreur 4xx autre que 429 (cle refusee, modele inconnu, requete trop grosse) : reessayer ne changera rien. */
    private static QAgentException rejected(AgentRole role, String model, RestClientResponseException e) {
        HttpStatusCode status = e.getStatusCode();
        String hint = status.value() == 401 || status.value() == 403
                ? " - check the API key (qagent.openai.api-key)"
                : status.value() == 404 ? " - check the model name and qagent.openai.base-url"
                : status.value() == 413 ? " - prompt too large for this model or plan" : "";
        String body = e.getResponseBodyAsString();
        return new QAgentException("LLM API rejected the request for role " + role + " (model " + model + "): HTTP "
                + status.value() + " " + (body.length() > 300 ? body.substring(0, 300) : body) + hint, e);
    }

    private static long retryAfterMillis(RestClientResponseException e) {
        String header = e.getResponseHeaders() == null ? null : e.getResponseHeaders().getFirst("Retry-After");
        if (header == null) {
            return 0;
        }
        try {
            return Math.min(MAX_WAIT_MILLIS, (long) Math.ceil(Double.parseDouble(header.strip()) * 1000));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record ChatRequest(String model, List<Message> messages, double temperature,
                       @JsonProperty("max_tokens") Integer maxTokens, boolean stream,
                       @JsonProperty("reasoning_effort") String reasoningEffort) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Message(String role, String content) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Choice(Message message, @JsonProperty("finish_reason") String finishReason) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChatResponse(List<Choice> choices) {
    }
}
