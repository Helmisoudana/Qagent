/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.infrastructure.adapter.out.openai;

import com.qagent.domain.exception.QAgentException;
import com.qagent.domain.model.AgentMode;
import com.qagent.domain.model.AgentRole;
import com.qagent.infrastructure.config.QAgentProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Adaptateur compatible OpenAI (Groq...) contre un faux serveur HTTP local qui rejoue des reponses programmees. */
class OpenAiCompatibleAgentAdapterIT {

    private static final String TEST_KEY = "test-key-not-a-real-one";

    private HttpServer server;
    private final Deque<Integer> statuses = new ArrayDeque<>();
    private final Deque<String> bodies = new ArrayDeque<>();
    private final AtomicInteger calls = new AtomicInteger();
    private volatile String lastRequest = "";
    private volatile String lastAuthorization = "";
    private String url;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            calls.incrementAndGet();
            lastAuthorization = exchange.getRequestHeaders().getFirst("Authorization");
            lastRequest = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            int status = statuses.isEmpty() ? 500 : statuses.poll();
            byte[] body = (bodies.isEmpty() ? "{}" : bodies.poll()).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            if (status == 429) {
                exchange.getResponseHeaders().add("Retry-After", "0.01");
            }
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        url = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/";
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private OpenAiCompatibleAgentAdapter adapter(String apiKey) {
        QAgentProperties properties = new QAgentProperties(AgentMode.SINGLE,
                new QAgentProperties.Ollama("http://unused", "ollama-model", 5, 0, 1, 100),
                new QAgentProperties.Output("./qagent-output"),
                new QAgentProperties.Execution(false, 0, 60, null, null),
                new QAgentProperties.Quality(false, false, 0, 0, 600, "0.8.12", "1.17.0", "1.2.1"), Map.of(),
                "openai", new QAgentProperties.OpenAi(url, apiKey, "groq-model", 5, 2, 1, 2048, "low"));
        return new OpenAiCompatibleAgentAdapter(properties, RestClient.builder());
    }

    private static String answer(String content, String finishReason) {
        return "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"" + content
                + "\"},\"finish_reason\":\"" + finishReason + "\"}]}";
    }

    @Test
    void should_send_the_key_the_model_and_both_prompts_and_return_the_answer() {
        statuses.add(200);
        bodies.add(answer("```java\\nclass FeesTest {}\\n```", "stop"));

        String result = adapter(TEST_KEY).chat(AgentRole.GENERALIST, "system rules", "the class");

        assertThat(result).contains("class FeesTest");
        assertThat(lastAuthorization).isEqualTo("Bearer " + TEST_KEY);
        assertThat(lastRequest).contains("\"model\":\"groq-model\"").contains("\"max_tokens\":2048")
                .contains("system rules").contains("the class").contains("\"stream\":false")
                .contains("\"reasoning_effort\":\"low\"");
        assertThat(lastRequest).doesNotContain("ollama-model");
    }

    @Test
    void should_remove_the_reasoning_so_that_the_verdict_comes_first() {
        statuses.add(200);
        bodies.add(answer("<think>the spec says 15 is valid</think>\\nCODE\\nQUOTE: \\\"x\\\"\\nbecause", "stop"));

        String result = adapter(TEST_KEY).chat(AgentRole.JUDGE, "s", "u");

        assertThat(result).startsWith("CODE");
    }

    @Test
    void should_wait_and_retry_when_rate_limited() {
        statuses.add(429);
        bodies.add("{\"error\":{\"message\":\"Rate limit reached\"}}");
        statuses.add(200);
        bodies.add(answer("OK", "stop"));

        String result = adapter(TEST_KEY).chat(AgentRole.FIXER, "s", "u");

        assertThat(result).isEqualTo("OK");
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    void should_stop_at_once_when_the_key_is_refused() {
        statuses.add(401);
        bodies.add("{\"error\":{\"message\":\"Invalid API Key\"}}");

        assertThatThrownBy(() -> adapter(TEST_KEY).chat(AgentRole.FIXER, "s", "u"))
                .isInstanceOf(QAgentException.class)
                .hasMessageContaining("HTTP 401")
                .hasMessageContaining("check the API key")
                .hasMessageNotContaining(TEST_KEY);
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void should_refuse_to_call_without_a_key() {
        assertThatThrownBy(() -> adapter("").chat(AgentRole.FIXER, "s", "u"))
                .isInstanceOf(QAgentException.class)
                .hasMessageContaining("No API key");
        assertThat(calls.get()).isZero();
    }

    @Test
    void should_never_print_the_key() {
        assertThat(adapter(TEST_KEY)).isNotNull();
        assertThat(new QAgentProperties.OpenAi(url, TEST_KEY, "m", 5, 0, 1, 10, null).toString())
                .doesNotContain(TEST_KEY).contains("apiKey=<set>");
    }
}
